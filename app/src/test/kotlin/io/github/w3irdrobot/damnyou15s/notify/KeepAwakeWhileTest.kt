package io.github.w3irdrobot.damnyou15s.notify

import android.content.Context
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/**
 * The rest alarm's wake lock against Android's own WakeLock: held while the
 * work runs, and let go however the work ends.
 */
@RunWith(RobolectricTestRunner::class)
class KeepAwakeWhileTest {
    private val awake =
        ApplicationProvider
            .getApplicationContext<Context>()
            .getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "test")
            .apply {
                setReferenceCounted(false)
                acquire(1.minutes.inWholeMilliseconds)
            }

    @Test
    fun theLockIsHeldWhileTheWorkRunsAndReleasedAfter() {
        var heldDuringWork = false
        runBlocking { keepAwakeWhile(awake, 1.minutes) { heldDuringWork = awake.isHeld } }
        assertTrue(heldDuringWork)
        assertFalse(awake.isHeld)
    }

    @Test
    fun theLockIsReleasedWhenTheWorkFails() {
        val thrown =
            runCatching {
                runBlocking { keepAwakeWhile(awake, 1.minutes) { error("the work failed") } }
            }.exceptionOrNull()
        // Coroutines may hand back a copy, so match by content.
        assertEquals("the work failed", thrown?.message)
        assertFalse(awake.isHeld)
    }

    @Test
    fun theLockIsReleasedWhenTheWorkRunsOutOfTime() {
        runBlocking { keepAwakeWhile(awake, 50.milliseconds) { awaitCancellation() } }
        assertFalse(awake.isHeld)
    }
}
