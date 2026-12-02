package io.github.w3irdrobot.damnyou15s.notify

import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import io.github.w3irdrobot.damnyou15s.DamnYouApplication
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.ui.ticker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.time.Clock

/**
 * Keeps the running workout visible: owns the ongoing notification and keeps
 * its text current. Updates once a second while the screen is on and when it
 * comes back on (D-024); while the screen is off the notification keeps its
 * last text. Stops itself when no workout is active.
 *
 * Everything that touches the notification — promotion, rendering, per-second
 * rewrites, teardown — goes through [NotificationGate], so a tick racing the
 * end of the workout can never re-post after the notification is removed.
 */
class WorkoutService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private lateinit var clock: Clock
    private lateinit var gate: NotificationGate

    private val screenOn = MutableStateFlow(true)

    private val screenReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context?,
                intent: Intent?,
            ) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_ON -> screenOn.value = true
                    Intent.ACTION_SCREEN_OFF -> screenOn.value = false
                }
            }
        }

    override fun onCreate() {
        super.onCreate()
        val container = (application as DamnYouApplication).container
        clock = container.clock
        WorkoutNotification.ensureChannel(this)
        screenOn.value = getSystemService(PowerManager::class.java).isInteractive
        registerScreenReceiver()
        gate =
            NotificationGate(
                startForeground = { content ->
                    startForeground(WorkoutNotification.NOTIFICATION_ID, WorkoutNotification.build(this, content))
                },
                post = { content ->
                    getSystemService(NotificationManager::class.java)
                        .notify(WorkoutNotification.NOTIFICATION_ID, WorkoutNotification.build(this, content))
                },
                remove = { stopForeground(STOP_FOREGROUND_REMOVE) },
            )
        observeWorkout(container.workoutRepository)
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        // Synchronous promotion, straight from the system's call site, as Android expects.
        // A repeated start promotes again with the same notification id, which is harmless.
        gate.promote(clock.instant())
        return START_STICKY
    }

    override fun onDestroy() {
        gate.end()
        unregisterReceiver(screenReceiver)
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeWorkout(repository: WorkoutRepository) {
        scope.launch {
            repository.activeWorkout
                .flatMapLatest { active ->
                    if (active == null) flowOf(null) else repository.workout(active.id)
                }.collect { detail ->
                    gate.show(detail, clock.instant())
                    if (detail == null) {
                        stopSelf()
                    }
                }
        }
        // The one-second rewrite, only while the screen is on. Coming back on
        // restarts the flow, which refreshes immediately.
        scope.launch {
            screenOn
                .flatMapLatest { on -> if (on) ticker(clock) else emptyFlow() }
                .collect { gate.tick(clock.instant()) }
        }
    }

    private fun registerScreenReceiver() {
        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(screenReceiver, filter)
        }
    }

    companion object {
        /** The one place the service is started: by the app while a workout is open, and after a reboot. */
        fun requestStart(context: Context) {
            try {
                context.applicationContext.startForegroundService(Intent(context, WorkoutService::class.java))
            } catch (failure: RuntimeException) {
                Log.w(TAG, "could not start the workout service", failure)
            }
        }

        private const val TAG = "WorkoutService"
    }
}
