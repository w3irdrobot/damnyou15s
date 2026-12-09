package io.github.w3irdrobot.damnyou15s.notify

import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.os.ResultReceiver
import android.util.Log
import androidx.annotation.VisibleForTesting
import io.github.w3irdrobot.damnyou15s.DamnYouApplication
import io.github.w3irdrobot.damnyou15s.data.RestPhase
import io.github.w3irdrobot.damnyou15s.data.RestTimerMath
import io.github.w3irdrobot.damnyou15s.data.RestTimerState
import io.github.w3irdrobot.damnyou15s.data.RestTimerStore
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.WorkoutWithMovements
import io.github.w3irdrobot.damnyou15s.ui.ticker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock
import java.time.Instant

private const val NO_WORKOUT_ID = -1L
private const val REST_ADJUSTMENT_SECONDS = 30

/**
 * Keeps the running workout visible and owns the rest timer. The notification
 * is rewritten once a second while the screen is on and when it comes back on
 * (D-024); while the screen is off an exact alarm wakes the service at the
 * rest's end, through [RestAlarmReceiver], so it can vibrate and show "Rest
 * over".
 *
 * Everything that touches the notification goes through [NotificationGate].
 * [RestTimerStore] owns the rest state and this service is its only writer;
 * the UI observes the store and sends commands, it never writes.
 *
 * The database alone says whether a workout is live. After every start
 * Android delivers and every change to the active workout, the service checks
 * it and asks Android to stop once no workout is active ([stopIfNoWorkout]).
 *
 * The service's coroutines run on a dispatcher that executes one of them at a
 * time, so [activeWorkoutId], [latestRest], and [scheduledAlarm] need no
 * lock. [onStartCommand] runs on the main thread and shares only
 * [latestStartId] with them.
 */
class WorkoutService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    private val commands = Channel<RestCommand>(Channel.UNLIMITED)

    /** The newest start Android delivered; null until the first one arrives. */
    @Volatile
    private var latestStartId: Int? = null

    private lateinit var clock: Clock
    private lateinit var repository: WorkoutRepository
    private lateinit var unitSettings: UnitSettings
    private lateinit var restStore: RestTimerStore
    private lateinit var restMath: RestTimerMath
    private lateinit var restAlarms: RestAlarmScheduler
    private lateinit var restEnder: RestTimerEnder
    private lateinit var gate: NotificationGate

    private val screenOn = MutableStateFlow(true)

    private var activeWorkoutId: Long? = null
    private var latestRest: RestTimerState? = null
    private var scheduledAlarm: RestAlarm? = null

    /** The rest the notification last showed; null until it has shown anything. */
    private val shownRest = MutableStateFlow<ShownRest?>(null)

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
        repository = container.workoutRepository
        unitSettings = container.unitSettings
        restStore = container.restTimerStore
        restMath = RestTimerMath(clock)
        restAlarms = RestAlarmScheduler(this)
        val vibrator = RestVibrator(this)
        restEnder =
            RestTimerEnder(restStore, clock) { workoutId ->
                vibrator.restOver()
                postRestOverAlert(workoutId)
            }
        WorkoutNotification.ensureChannels(this)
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
        observeWorkout()
        observeRestCommands()
        observeScreenTicks()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        val action = intent?.action
        val workoutId =
            intent
                ?.getLongExtra(EXTRA_WORKOUT_ID, NO_WORKOUT_ID)
                ?.takeIf { it != NO_WORKOUT_ID }
        when (action) {
            ACTION_START_REST -> sendIfAddressed(workoutId) { RestCommand.Start(it) }
            ACTION_REST_MINUS_30 -> sendIfAddressed(workoutId) { RestCommand.Adjust(it, -REST_ADJUSTMENT_SECONDS) }
            ACTION_REST_PLUS_30 -> sendIfAddressed(workoutId) { RestCommand.Adjust(it, REST_ADJUSTMENT_SECONDS) }
            ACTION_REST_SKIP -> sendIfAddressed(workoutId) { RestCommand.Skip(it) }
            ACTION_REST_ALARM -> sendIfAddressed(workoutId) { RestCommand.Alarm(it, intent.alarmHandledReceiver()) }
        }
        // Synchronous promotion, straight from the system's call site, as
        // Android expects of every start, even one that arrives after the
        // workout ended.
        gate.promote(clock.instant())
        // Published only after promotion: a stop with this id before the
        // service reached the foreground would crash the app.
        latestStartId = startId
        // This start may be the one Android was holding when an earlier stop
        // was declined, so check again now that it has arrived.
        scope.launch { stopIfNoWorkout() }
        return START_STICKY
    }

    override fun onDestroy() {
        // Cancel first so no coroutine resumes while the service comes down.
        scope.cancel()
        commands.close()
        gate.end()
        unregisterReceiver(screenReceiver)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun sendIfAddressed(
        workoutId: Long?,
        command: (Long) -> RestCommand,
    ) {
        if (workoutId != null) {
            commands.trySend(command(workoutId))
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeWorkout() {
        val activeWorkout =
            repository.activeWorkout.flatMapLatest { active ->
                if (active == null) flowOf(null) else repository.workout(active.id)
            }
        scope.launch {
            combine(activeWorkout, restStore.state) { workout, rest -> workout to rest }
                .collect { (workout, rest) -> showWorkout(workout, rest) }
        }
    }

    private suspend fun showWorkout(
        workout: WorkoutWithMovements?,
        rest: RestTimerState?,
    ) {
        if (workout == null) {
            // No workout, so no rest on the way to the screen either.
            shownRest.value = ShownRest(null)
            stopIfNoWorkout()
            return
        }

        val now = clock.instant()
        val workoutId = workout.workout.id
        activeWorkoutId = workoutId
        if (rest != null && rest.workoutId != workoutId) {
            // A rest left over from an earlier workout, e.g. after process
            // death: its alarm may have been set by a service long gone.
            latestRest = null
            clearRest(rest.workoutId)
            return
        }

        latestRest = rest
        gate.show(workout, rest, now)
        shownRest.value = ShownRest(rest)
        syncAlarm(workoutId, rest, now)
        if (rest != null && restMath.isDue(rest, now)) {
            restEnder.endIfDue(workoutId)
        }
    }

    /**
     * Stops the service when the database has no active workout.
     *
     * Android stops a service only for the newest start it has accepted,
     * delivered to [onStartCommand] or not, and declines older ids. The start
     * id is read before the database: the app requests a workout's start only
     * after its row exists, so either the read below sees that workout or
     * Android holds a start newer than `stopId` and declines the stop. A
     * declined stop leaves the foreground status and the notification alone;
     * the newer start promotes when it arrives and calls this again.
     */
    @VisibleForTesting
    internal suspend fun stopIfNoWorkout() {
        val stopId = latestStartId ?: return
        // Read before the database: a rest is only ever started for the
        // active workout, so if none is active below, this rest's workout has
        // ended, even if the service that ran it died before clearing it.
        val leftover = restStore.state.first()
        if (repository.activeWorkout.first() != null) return

        activeWorkoutId = null
        latestRest = null
        cancelRestOverAlert()
        leftover?.let { clearRest(it.workoutId) }

        val stopAccepted = stopSelfResult(stopId)
        if (!stopAccepted) return
        gate.end()
        // Nothing else in this service may touch the alarm or the
        // notification once Android is stopping it.
        scope.cancel()
    }

    private fun observeRestCommands() {
        scope.launch {
            for (command in commands) {
                when (command) {
                    is RestCommand.Start -> startRest(command.workoutId)
                    is RestCommand.Adjust -> adjustRest(command.workoutId, command.deltaSeconds)
                    is RestCommand.Skip -> clearRest(command.workoutId)
                    is RestCommand.Alarm -> endRestOnAlarm(command.workoutId, command.onHandled)
                }
            }
        }
    }

    private suspend fun startRest(workoutId: Long) {
        val activeId = repository.activeWorkout.first()?.id ?: return
        if (activeId != workoutId) {
            return
        }
        // A rest left from an earlier workout gives up its alarm before the
        // new rest replaces it, as in [showWorkout].
        restStore.state
            .first()
            ?.takeIf { it.workoutId != workoutId }
            ?.let { leftover -> clearRest(leftover.workoutId) }
        cancelRestOverAlert()
        val duration = unitSettings.defaultRestSeconds.first()
        restStore.replace(restMath.start(workoutId, duration))
    }

    /**
     * Ends [workoutId]'s rest if it is due, then waits, briefly, until the
     * notification no longer shows it running, and only then tells
     * [onHandled]. The alarm's wake lock is held until then, so a phone with
     * the screen off cannot sleep between the alarm and "Rest over". Whether
     * this call or [showWorkout] ends the rest, the vibration comes before the
     * notification moves on, so this covers it too. (The ticker can also end
     * it, but only with the screen on, which keeps the phone awake anyway.)
     */
    private suspend fun endRestOnAlarm(
        workoutId: Long,
        onHandled: ResultReceiver?,
    ) {
        try {
            if (repository.activeWorkout.first()?.id != workoutId) return
            restEnder.endIfDue(workoutId)
            withTimeoutOrNull(REST_ALARM_AWAKE_LIMIT) {
                shownRest.first { shown ->
                    shown != null && !(shown.rest?.workoutId == workoutId && restMath.isDue(shown.rest))
                }
            }
        } finally {
            onHandled?.send(0, null)
        }
    }

    private suspend fun adjustRest(
        workoutId: Long,
        deltaSeconds: Int,
    ) {
        val adjusted = restStore.adjust(workoutId, deltaSeconds) ?: return
        if (restMath.isDue(adjusted)) {
            restEnder.endIfDue(workoutId)
        }
    }

    /**
     * The one-second rewrite, only while the screen is on. Coming back on
     * restarts the flow, which refreshes immediately.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeScreenTicks() {
        scope.launch {
            screenOn
                .flatMapLatest { on -> if (on) ticker(clock) else emptyFlow() }
                .collect { now ->
                    gate.tick(now)
                    val workoutId = activeWorkoutId
                    val rest = latestRest
                    if (workoutId != null && rest != null && restMath.isDue(rest, now)) {
                        restEnder.endIfDue(workoutId)
                    }
                }
        }
    }

    /**
     * Arms [workoutId]'s alarm for its running rest's end, replacing the one
     * set for that workout before, or disarms it once the rest is over or
     * gone.
     */
    private fun syncAlarm(
        workoutId: Long,
        rest: RestTimerState?,
        now: Instant,
    ) {
        val isRunning = rest != null && rest.phase == RestPhase.RUNNING && now.isBefore(rest.endsAt)
        val wanted = if (isRunning) RestAlarm(workoutId, rest.endsAt) else null
        if (wanted != null && wanted == scheduledAlarm) return
        if (wanted != null) restAlarms.schedule(wanted) else restAlarms.cancel(workoutId)
        scheduledAlarm = wanted
    }

    /**
     * Disarms [workoutId]'s alarm, then clears its rest. Never the other way
     * round: if the process dies in between, the rest is still stored and the
     * next service clears it, so no alarm outlives the rest it was set for.
     */
    private suspend fun clearRest(workoutId: Long) {
        cancelRestOverAlert()
        restAlarms.cancel(workoutId)
        if (scheduledAlarm?.workoutId == workoutId) scheduledAlarm = null
        restStore.clearWorkout(workoutId)
    }

    private suspend fun postRestOverAlert(workoutId: Long) {
        val workout = repository.workout(workoutId).first()
        if (workout == null || workout.workout.endedAt != null) return
        val notification = WorkoutNotification.buildRestOver(this, restOverContent(workout))
        getSystemService(NotificationManager::class.java)
            .notify(WorkoutNotification.REST_OVER_NOTIFICATION_ID, notification)
    }

    private fun cancelRestOverAlert() {
        getSystemService(NotificationManager::class.java)
            .cancel(WorkoutNotification.REST_OVER_NOTIFICATION_ID)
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

    private data class ShownRest(
        val rest: RestTimerState?,
    )

    private sealed interface RestCommand {
        data class Start(
            val workoutId: Long,
        ) : RestCommand

        data class Adjust(
            val workoutId: Long,
            val deltaSeconds: Int,
        ) : RestCommand

        data class Skip(
            val workoutId: Long,
        ) : RestCommand

        /** [onHandled] hears once the rest is ended and shown, or the service gives up. */
        data class Alarm(
            val workoutId: Long,
            val onHandled: ResultReceiver?,
        ) : RestCommand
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

        /**
         * Wakes the service for a rest alarm that [RestAlarmReceiver] found
         * current, and returns once the service has ended the rest and shown
         * it. Returns at once if Android refuses the start. Never returns if
         * the service goes away first, so the caller bounds the wait.
         */
        suspend fun ringRestAlarm(
            context: Context,
            workoutId: Long,
        ) {
            val handled = CompletableDeferred<Unit>()
            val onHandled =
                object : ResultReceiver(null) {
                    override fun onReceiveResult(
                        resultCode: Int,
                        resultData: Bundle?,
                    ) {
                        handled.complete(Unit)
                    }
                }
            val intent =
                Intent(context, WorkoutService::class.java)
                    .setAction(ACTION_REST_ALARM)
                    .putExtra(EXTRA_WORKOUT_ID, workoutId)
                    .putExtra(EXTRA_ALARM_HANDLED, onHandled)
            try {
                context.applicationContext.startForegroundService(intent)
            } catch (failure: RuntimeException) {
                Log.w(TAG, "could not wake the workout service for the rest alarm", failure)
                return
            }
            handled.await()
        }

        private const val EXTRA_ALARM_HANDLED = "io.github.w3irdrobot.damnyou15s.ALARM_HANDLED"

        // The typed lookup is broken on Android 13 and fixed in 14.
        private fun Intent.alarmHandledReceiver(): ResultReceiver? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                getParcelableExtra(EXTRA_ALARM_HANDLED, ResultReceiver::class.java)
            } else {
                @Suppress("DEPRECATION")
                getParcelableExtra(EXTRA_ALARM_HANDLED)
            }

        private const val TAG = "WorkoutService"
    }
}
