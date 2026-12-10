package com.example

import androidx.media3.common.MimeTypes
import androidx.media3.common.ParserException
import com.example.data.remote.InvidiousClient
import com.example.data.remote.evaluateStreamProbeResponse
import com.example.data.remote.isHlsStream
import com.example.data.remote.mergeVerifiedMimeType
import com.example.data.remote.normalizeHttpsStreamUrl
import com.example.data.remote.raceFirstNonNull
import com.example.data.remote.toExoPlayerMimeType
import com.example.model.ArtworkUrlHelper
import com.example.model.UserProfile
import com.example.player.PendingTransitionGuard
import com.example.player.formatHttpStatusDetail
import com.example.player.formatThrowableChainDetail
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicBoolean

class SonaraUpgradeUnitTest {

    @Test
    fun raceFirstNonNull_returnsFastestNonNullAndCancelsSlowTasks() = runBlocking {
        val slowFinished = AtomicBoolean(false)
        val result = raceFirstNonNull(
            listOf(
                {
                    delay(10)
                    null
                },
                {
                    delay(40)
                    "fast-winner"
                },
                {
                    delay(5_000)
                    slowFinished.set(true)
                    "slow-loser"
                }
            )
        )

        assertEquals("fast-winner", result)
        assertFalse(slowFinished.get())
    }

    @Test
    fun artworkUrlHelper_normalizesHttpAndBuildsFallbackCandidates() {
        val normalized = ArtworkUrlHelper.normalizeArtworkUrl(
            "http://lh3.googleusercontent.com/abc123=w60-h60-l90-rj"
        )
        assertEquals("https://lh3.googleusercontent.com/abc123=w544-h544-l90-rj", normalized)

        val ytCandidates = ArtworkUrlHelper.candidateUrls("//i.ytimg.com/vi/dQw4w9WgXcQ/default.jpg")
        assertEquals(
            listOf(
                "https://i.ytimg.com/vi/dQw4w9WgXcQ/sddefault.jpg",
                "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
                "https://i.ytimg.com/vi/dQw4w9WgXcQ/mqdefault.jpg",
                "https://i.ytimg.com/vi/dQw4w9WgXcQ/default.jpg"
            ),
            ytCandidates
        )
    }

    @Test
    fun streamUrlNormalization_enforcesHttpsAndDetectsHls() {
        assertEquals(
            "https://rr1---sn.googlevideo.com/videoplayback?mime=audio/mp4",
            normalizeHttpsStreamUrl("http://rr1---sn.googlevideo.com/videoplayback?mime=audio/mp4")
        )
        assertEquals(
            "https://discoveryprovider.audius.co/v1/tracks/123/stream",
            normalizeHttpsStreamUrl("//discoveryprovider.audius.co/v1/tracks/123/stream")
        )

        assertTrue(isHlsStream("https://manifest.googlevideo.com/api/manifest/hls_playlist/foo.m3u8?s=1", null))
        assertTrue(isHlsStream("https://cdn.example.com/stream", "application/x-mpegURL"))
        assertTrue(isHlsStream("https://cdn.example.com/stream", "application/vnd.apple.mpegurl"))
        assertFalse(isHlsStream("https://rr2.googlevideo.com/videoplayback?itag=140", "audio/mp4"))
        assertFalse(isHlsStream("https://rr2.googlevideo.com/videoplayback?itag=251", "audio/webm"))
    }

    @Test
    fun localUserProfile_defaultsToInstantLocalAccount() {
        val profile = UserProfile()
        assertEquals("SONARA Listener", profile.displayName)
        assertEquals("local@sonara.audio", profile.email)
        assertFalse(profile.isGuest)
    }

    @Test
    fun pendingTransitionGuard_clearsOnMatchErrorOrTimeout() = runBlocking {
        var timeoutFired = false
        val guard = PendingTransitionGuard(
            scope = this,
            timeoutMs = 120L,
            onTimeoutExpired = { timeoutFired = true }
        )

        guard.begin("track_new")
        assertEquals("track_new", guard.pendingMediaId)
        assertTrue(guard.shouldSuppressStaleSync("track_old"))
        assertFalse(guard.shouldSuppressStaleSync("track_new"))

        guard.onTransition("track_new")
        assertNull(guard.pendingMediaId)
        assertFalse(guard.shouldSuppressStaleSync("track_old"))

        // Error clears immediately
        guard.begin("track_err")
        guard.clear()
        assertNull(guard.pendingMediaId)

        // Timeout clears automatically so UI never stays locked
        guard.begin("track_timeout")
        delay(220L)
        assertNull(guard.pendingMediaId)
        assertTrue(timeoutFired)
    }

    @Test
    fun exoPlayerMimeMapping_mapsProgressiveAndHlsFormatsExplicitly() {
        assertEquals(MimeTypes.AUDIO_MP4, toExoPlayerMimeType("audio/mp4; codecs=\"mp4a.40.2\"", "https://cdn.example/a"))
        assertEquals(MimeTypes.AUDIO_WEBM, toExoPlayerMimeType("audio/webm; codecs=\"opus\"", "https://cdn.example/b"))
        assertEquals(MimeTypes.AUDIO_MPEG, toExoPlayerMimeType("audio/mpeg", "https://audius.co/stream"))
        assertEquals(MimeTypes.APPLICATION_M3U8, toExoPlayerMimeType(null, "https://cdn.example/master.m3u8"))
        assertEquals(
            MimeTypes.AUDIO_MP4,
            toExoPlayerMimeType("application/octet-stream", "https://inv.nadeko.net/latest_version?id=abc&itag=140&local=true")
        )
        assertEquals(
            MimeTypes.AUDIO_WEBM,
            toExoPlayerMimeType(null, "https://inv.nadeko.net/latest_version?id=abc&itag=251&local=true")
        )
        assertEquals("audio/mp4", mergeVerifiedMimeType("application/octet-stream", "audio/mp4; charset=utf-8"))
    }

    @Test
    fun streamProbeEvaluation_rejects403HtmlAndJsonAndAcceptsAudio() {
        val blocked403 = evaluateStreamProbeResponse(
            httpCode = 403,
            rawContentType = "text/plain",
            bodyPreviewBytes = "Forbidden".toByteArray()
        )
        assertFalse(blocked403.isPlayable)
        assertTrue(blocked403.failureReason?.contains("403") == true)

        val htmlChallenge = evaluateStreamProbeResponse(
            httpCode = 200,
            rawContentType = "text/html; charset=utf-8",
            bodyPreviewBytes = "<html><body>Sign in</body></html>".toByteArray()
        )
        assertFalse(htmlChallenge.isPlayable)

        val disguisedHtml = evaluateStreamProbeResponse(
            httpCode = 200,
            rawContentType = "application/octet-stream",
            bodyPreviewBytes = "<!DOCTYPE html><html></html>".toByteArray()
        )
        assertFalse(disguisedHtml.isPlayable)

        val validAudio = evaluateStreamProbeResponse(
            httpCode = 206,
            rawContentType = "audio/mp4",
            bodyPreviewBytes = byteArrayOf(0, 0, 0, 24, 102, 116, 121, 112)
        )
        assertTrue(validAudio.isPlayable)
        assertEquals("audio/mp4", validAudio.contentType)

        val validHls = evaluateStreamProbeResponse(
            httpCode = 200,
            rawContentType = "text/plain",
            bodyPreviewBytes = "#EXTM3U\n#EXT-X-VERSION:3".toByteArray(),
            isHlsCandidate = true
        )
        assertTrue(validHls.isPlayable)
    }

    @Test
    fun invidiousProxiedCandidates_prioritizesLocalTrueProxyBeforeDirectGooglevideo() {
        val candidates = InvidiousClient.buildInvidiousProxiedCandidates(
            baseUrl = "https://inv.nadeko.net/",
            videoId = "dQw4w9WgXcQ",
            orderedRawCandidates = listOf(
                InvidiousClient.StreamCandidate(
                    url = "https://rr1---sn-4g5e6nsz.googlevideo.com/videoplayback?expire=999&itag=140",
                    mimeType = "audio/mp4",
                    bitrateBps = 128_000
                )
            ),
            hlsUrl = null
        )

        assertTrue(candidates.first().url.startsWith("https://inv.nadeko.net/videoplayback?"))
        assertTrue(candidates.first().url.contains("local=true"))
        assertTrue(
            candidates.any {
                it.url == "https://inv.nadeko.net/latest_version?id=dQw4w9WgXcQ&itag=140&local=true"
            }
        )
        assertFalse(candidates.last().url.contains("local=true"))
        assertTrue(candidates.last().url.contains("googlevideo.com"))
    }

    @Test
    fun playbackErrorFormatter_unwrapsCausesInsteadOfGenericSourceError() {
        assertEquals("HTTP 403 from rr1---sn.googlevideo.com", formatHttpStatusDetail(403, "rr1---sn.googlevideo.com"))
        assertEquals("HTTP 404 from stream", formatHttpStatusDetail(404, null))

        val dnsError = RuntimeException("Source error", UnknownHostException("pipedapi.kavin.rocks"))
        assertEquals("DNS error (pipedapi.kavin.rocks)", formatThrowableChainDetail(dnsError))

        val timeoutError = RuntimeException("Source error", SocketTimeoutException("Read timed out"))
        assertEquals("Stream connection timeout", formatThrowableChainDetail(timeoutError))

        val parseError = RuntimeException(
            "Source error",
            ParserException.createForMalformedContainer("Invalid moov atom", null)
        )
        assertTrue(formatThrowableChainDetail(parseError).contains("Invalid moov atom"))
    }
}
