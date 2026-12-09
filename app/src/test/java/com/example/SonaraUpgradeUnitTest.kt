package com.example

import com.example.data.remote.raceFirstNonNull
import com.example.model.ArtworkUrlHelper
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
