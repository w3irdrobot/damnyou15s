package io.github.w3irdrobot.damnyou15s.notify

import android.app.Notification
import android.app.Service
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowService
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/**
 * Answers stopSelfResult the way Android 15's ActiveServices does: the stop
 * takes effect only for the newest start Android has accepted, whether or not
 * that start has reached onStartCommand yet. Robolectric's own shadow accepts
 * every stop, which hides exactly the orderings the service has to survive.
 *
 * A test calls [acceptStart] where Android would accept a start request and
 * later delivers the returned id with the service controller.
 *
 * It also records whether Android accepted a stop before the service's first
 * startForeground, which on a real device crashes the app with
 * ForegroundServiceDidNotStartInTimeException.
 */
@Implements(Service::class)
class ShadowStartIdService : ShadowService() {
    private val newestAcceptedStart = AtomicInteger(0)
    private val foregroundStarts = AtomicInteger(0)
    private val foregroundRemovals = AtomicInteger(0)

    /** Every id the service asked to stop with, accepted or not. */
    val stopRequests: MutableList<Int> = CopyOnWriteArrayList()

    /** The start id whose stop Android accepted, or null while the service is still running. */
    @Volatile
    var acceptedStop: Int? = null
        private set

    /** Whether the service asked to stop at all, with an id or without one. */
    val askedToStop: Boolean
        get() = stopRequests.isNotEmpty() || acceptedStop != null

    /** Whether Android accepted a stop while the service had never been in the foreground. */
    @Volatile
    var stoppedBeforeForeground = false
        private set

    /** Runs on the main thread as the first startForeground begins, before it takes effect. */
    @Volatile
    var beforeFirstForeground: (() -> Unit)? = null

    /** Runs on the stopping thread once Android has accepted a stop, before stopSelfResult returns. */
    @Volatile
    var afterStopAccepted: (() -> Unit)? = null

    /** How many times the service gave up its foreground status. */
    val foregroundRemovalCount: Int
        get() = foregroundRemovals.get()

    /** Android accepting a start request; the returned id reaches onStartCommand when the test delivers it. */
    fun acceptStart(): Int = newestAcceptedStart.incrementAndGet()

    @Implementation
    override fun stopSelfResult(startId: Int): Boolean {
        stopRequests += startId
        val isNewestStart = startId == newestAcceptedStart.get()
        if (isNewestStart) {
            accept(startId)
            afterStopAccepted?.invoke()
        }
        return isNewestStart
    }

    /** A stop without an id always takes effect. */
    @Implementation
    override fun stopSelf() {
        accept(newestAcceptedStart.get())
    }

    private fun accept(stopId: Int) {
        if (foregroundStarts.get() == 0) {
            stoppedBeforeForeground = true
        }
        acceptedStop = stopId
    }

    @Implementation
    override fun startForeground(
        id: Int,
        notification: Notification,
    ) {
        if (foregroundStarts.get() == 0) {
            beforeFirstForeground?.invoke()
        }
        super.startForeground(id, notification)
        foregroundStarts.incrementAndGet()
    }

    @Implementation
    override fun stopForeground(flags: Int) {
        foregroundRemovals.incrementAndGet()
        super.stopForeground(flags)
    }
}
