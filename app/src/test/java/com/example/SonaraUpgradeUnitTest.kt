package com.example

import com.example.data.remote.isHlsStream
import com.example.data.remote.normalizeHttpsStreamUrl
import com.example.data.remote.raceFirstNonNull
import com.example.model.ArtworkUrlHelper
import com.example.model.UserProfile
import com.example.player.PendingTransitionGuard
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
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
}
