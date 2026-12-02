package io.github.w3irdrobot.damnyou15s.notify

import io.github.w3irdrobot.damnyou15s.data.Workout
import io.github.w3irdrobot.damnyou15s.data.WorkoutWithMovements
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

private val NOW: Instant = Instant.parse("2026-12-01T17:32:00Z")
private const val WAIT_SECONDS = 2L
private const val JOIN_MILLIS = 2_000L

private fun workout() =
    WorkoutWithMovements(
        workout = Workout(id = 1, startedAt = NOW),
        unorderedMovements = emptyList(),
    )

private class Recorder(
    val events: MutableList<String> = CopyOnWriteArrayList(),
) {
    var postHook: (() -> Unit)? = null

    fun gate(): NotificationGate =
        NotificationGate(
            startForeground = { events += "promote(${it.title})" },
            post = {
                postHook?.invoke()
                events += "post"
            },
            remove = { events += "remove" },
        )
}

/** Waits until [thread] is parked on a monitor or has already run to the end. */
private fun awaitBlockedOrDone(thread: Thread) {
    val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS)
    while (System.nanoTime() < deadline) {
        val state = thread.state
        val isSettled = state == Thread.State.BLOCKED || state == Thread.State.TERMINATED
        if (isSettled) return
        Thread.onSpinWait()
    }
    error("thread neither blocked nor finished: ${thread.state}")
}

class NotificationGateTest {
    @Test
    fun `promote uses the placeholder until content exists, then the latest content`() {
        val recorder = Recorder()
        val gate = recorder.gate()

        gate.promote(NOW)
        gate.show(workout(), NOW)
        gate.promote(NOW)
        gate.tick(NOW)

        assertEquals(listOf("promote(Workout)", "post", "promote(Workout 0:00)", "post"), recorder.events)
    }

    @Test
    fun `promoting twice re-posts the same notification`() {
        val recorder = Recorder()
        val gate = recorder.gate()

        gate.show(workout(), NOW)
        gate.promote(NOW)
        gate.promote(NOW)

        assertEquals(listOf("post", "promote(Workout 0:00)", "promote(Workout 0:00)"), recorder.events)
    }

    @Test
    fun `once the session ends, ticks post nothing`() {
        val recorder = Recorder()
        val gate = recorder.gate()

        gate.show(workout(), NOW)
        gate.show(null, NOW)
        val afterEnd = recorder.events.toList()
        gate.tick(NOW)

        assertEquals(listOf("post", "remove"), afterEnd)
        assertEquals(afterEnd, recorder.events)
    }

    @Test
    fun `a tick in flight finishes before the stop, and nothing posts after it`() {
        val enteredPost = CountDownLatch(1)
        val releasePost = CountDownLatch(1)
        val postCalls = AtomicInteger(0)
        val recorder = Recorder()
        recorder.postHook = {
            // Only the re-posted tick blocks inside post(), holding the monitor.
            if (postCalls.getAndIncrement() >= 1) {
                enteredPost.countDown()
                releasePost.await(WAIT_SECONDS, TimeUnit.SECONDS)
            }
        }
        val gate = recorder.gate()
        gate.show(workout(), NOW) // post #0, does not block
        recorder.events.clear()

        // The tick takes the monitor and parks inside post.
        val tickThread = Thread { gate.tick(NOW) }.apply { start() }
        enteredPost.await(WAIT_SECONDS, TimeUnit.SECONDS)

        // The stop must wait for the in-flight tick, not interleave with it.
        val stopThread = Thread { gate.show(null, NOW) }.apply { start() }
        awaitBlockedOrDone(stopThread)
        releasePost.countDown()
        tickThread.join(JOIN_MILLIS)
        stopThread.join(JOIN_MILLIS)

        assertEquals(listOf("post", "remove"), recorder.events)

        gate.tick(NOW)
        assertEquals(listOf("post", "remove"), recorder.events)
    }

    @Test
    fun `after the session ends, a fresh workout re-arms the gate`() {
        val recorder = Recorder()
        val gate = recorder.gate()

        gate.show(workout(), NOW)
        gate.show(null, NOW)
        recorder.events.clear()

        gate.promote(NOW)
        gate.show(workout(), NOW)

        assertEquals(listOf("promote(Workout)", "post"), recorder.events)
    }

    @Test
    fun `end removes the notification once`() {
        val recorder = Recorder()
        val gate = recorder.gate()

        gate.show(workout(), NOW)
        recorder.events.clear()
        gate.end()
        gate.end()

        assertEquals(listOf("remove"), recorder.events)
    }
}
