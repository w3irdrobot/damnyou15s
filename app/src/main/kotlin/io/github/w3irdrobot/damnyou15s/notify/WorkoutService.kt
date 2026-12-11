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
import io.github.w3irdrobot.damnyou15s.data.HoldPhase
import io.github.w3irdrobot.damnyou15s.data.HoldTimerMath
import io.github.w3irdrobot.damnyou15s.data.HoldTimerState
import io.github.w3irdrobot.damnyou15s.data.HoldTimerStore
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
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
 * It owns a timed set's countdown the same way (D-036): its own exact alarm
 * at zero, through [HoldAlarmReceiver], and at zero [HoldRinger] rings until
 * the hold is silenced, logged, or has rung for [HOLD_RING_LIMIT].
 *
 * Everything that touches the notification goes through [NotificationGate].
 * [RestTimerStore] and [HoldTimerStore] own the timers' state and this
 * service is their only writer; the UI observes the stores and sends
 * commands, it never writes.
 *
 * The database alone says whether a workout is live. After every start
 * Android delivers and every change to the active workout, the service checks
 * it and asks Android to stop once no workout is active ([stopIfNoWorkout]).
 *
 * The service's coroutines run on a dispatcher that executes one of them at a
 * time, so [activeWorkoutId], [latestRest], [scheduledAlarm], and the hold's
 * fields need no lock. [onStartCommand] runs on the main thread and shares only
 * [latestStartId] with them.
 */
class WorkoutService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    private val commands = Channel<TimerCommand>(Channel.UNLIMITED)

    /** The newest start Android delivered; null until the first one arrives. */
    @Volatile
    private var latestStartId: Int? = null

    private lateinit var clock: Clock
    private lateinit var repository: WorkoutRepository
    private lateinit var unitSettings: UnitSettings
    private lateinit var restStore: RestTimerStore
    private lateinit var restMath: RestTimerMath
    private lateinit var restAlarms: TimerAlarmScheduler
    private lateinit var restEnder: RestTimerEnder
    private lateinit var holdStore: HoldTimerStore
    private lateinit var holdMath: HoldTimerMath
    private lateinit var holdAlarms: TimerAlarmScheduler
    private lateinit var ringer: HoldRinger
    private lateinit var gate: NotificationGate

    private val screenOn = MutableStateFlow(true)

    private var activeWorkoutId: Long? = null
    private var latestRest: RestTimerState? = null
    private var scheduledAlarm: TimerAlarm? = null
    private var latestHold: HoldTimerState? = null
    private var scheduledHoldAlarm: TimerAlarm? = null

    /** The hold this service is ringing for, and the cutoff that silences it. */
    private var ringingHold: HoldTimerState? = null
    private var ringLimit: Job? = null

    /**
     * True while [ringIfDue] waits on the store to mark a hold ringing. The
     * store's update can reach [showWorkout] before that call resumes, and
     * must not be mistaken for a ring a dead service left behind.
     */
    private var claimingRing = false

    /** The rest the notification last showed; null until it has shown anything. */
    private val shownRest = MutableStateFlow<ShownRest?>(null)

    /** The hold the notification last showed; null until it has shown anything. */
    private val shownHold = MutableStateFlow<ShownHold?>(null)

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
        restAlarms = TimerAlarmScheduler.forRests(this)
        holdStore = container.holdTimerStore
        holdMath = HoldTimerMath(clock)
        holdAlarms = TimerAlarmScheduler.forHolds(this)
        ringer = HoldRinger(this)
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
        val onHandled = intent?.alarmHandledReceiver()
        when (action) {
            ACTION_START_REST -> sendIfAddressed(workoutId) { TimerCommand.StartRest(it) }
            ACTION_REST_MINUS_30 -> sendIfAddressed(workoutId) { TimerCommand.AdjustRest(it, -REST_ADJUSTMENT_SECONDS) }
            ACTION_REST_PLUS_30 -> sendIfAddressed(workoutId) { TimerCommand.AdjustRest(it, REST_ADJUSTMENT_SECONDS) }
            ACTION_REST_SKIP -> sendIfAddressed(workoutId) { TimerCommand.SkipRest(it) }
            ACTION_REST_ALARM -> sendIfAddressed(workoutId) { TimerCommand.RestAlarm(it, onHandled) }
            ACTION_START_HOLD -> sendIfAddressed(workoutId) { intent.startHoldCommand(it) }
            ACTION_HOLD_PAUSE -> sendIfAddressed(workoutId) { TimerCommand.PauseHold(it) }
            ACTION_HOLD_RESUME -> sendIfAddressed(workoutId) { TimerCommand.ResumeHold(it) }
            ACTION_HOLD_STOP -> sendIfAddressed(workoutId) { TimerCommand.StopHold(it) }
            ACTION_HOLD_CLEAR -> sendIfAddressed(workoutId) { TimerCommand.ClearHold(it) }
            ACTION_HOLD_ALARM -> sendIfAddressed(workoutId) { TimerCommand.HoldAlarm(it, onHandled) }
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
        ringer.stop()
        gate.end()
        unregisterReceiver(screenReceiver)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun sendIfAddressed(
        workoutId: Long?,
        command: (Long) -> TimerCommand?,
    ) {
        if (workoutId != null) {
            command(workoutId)?.let(commands::trySend)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeWorkout() {
        val activeWorkout =
            repository.activeWorkout.flatMapLatest { active ->
                if (active == null) flowOf(null) else repository.workout(active.id)
            }
        scope.launch {
            combine(activeWorkout, restStore.state, holdStore.state, ::Shown)
                .collect { (workout, rest, hold) -> showWorkout(workout, rest, hold) }
        }
    }

    private suspend fun showWorkout(
        workout: WorkoutWithMovements?,
        rest: RestTimerState?,
        hold: HoldTimerState?,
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
        // Likewise a hold from an earlier workout, or one stored as ringing
        // that this service is not ringing for: a service that died mid-ring
        // left it, and nothing will ever silence it.
        if (hold != null && isStale(hold, workoutId)) {
            latestHold = null
            clearHold(hold.workoutId)
            return
        }

        latestRest = rest
        latestHold = hold
        gate.show(workout, rest, hold, now)
        shownRest.value = ShownRest(rest)
        shownHold.value = ShownHold(hold)
        syncAlarm(workoutId, rest, now)
        syncHoldAlarm(workoutId, hold, now)
        if (rest != null && restMath.isDue(rest, now)) {
            restEnder.endIfDue(workoutId)
        }
        if (hold != null && holdMath.isDue(hold, now)) {
            ringIfDue(workoutId)
        }
    }

    private fun isStale(
        hold: HoldTimerState,
        activeWorkoutId: Long,
    ): Boolean {
        val isUnclaimedRing = hold.phase == HoldPhase.RINGING && hold != ringingHold && !claimingRing
        return hold.workoutId != activeWorkoutId || isUnclaimedRing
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
        // Read before the database: a rest or hold is only ever started for
        // the active workout, so if none is active below, its workout has
        // ended, even if the service that ran it died before clearing it.
        val leftover = restStore.state.first()
        val leftoverHold = holdStore.state.first()
        if (repository.activeWorkout.first() != null) return

        activeWorkoutId = null
        latestRest = null
        latestHold = null
        cancelRestOverAlert()
        leftover?.let { clearRest(it.workoutId) }
        leftoverHold?.let { clearHold(it.workoutId) }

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
                    is TimerCommand.StartRest -> startRest(command.workoutId)
                    is TimerCommand.AdjustRest -> adjustRest(command.workoutId, command.deltaSeconds)
                    is TimerCommand.SkipRest -> clearRest(command.workoutId)
                    is TimerCommand.RestAlarm -> endRestOnAlarm(command.workoutId, command.onHandled)
                    is TimerCommand.StartHold -> startHold(command)
                    is TimerCommand.PauseHold -> holdStore.pause(command.workoutId, clock.instant())
                    is TimerCommand.ResumeHold -> holdStore.resume(command.workoutId, clock.instant())
                    is TimerCommand.StopHold -> stopHold(command.workoutId)
                    is TimerCommand.ClearHold -> clearHold(command.workoutId)
                    is TimerCommand.HoldAlarm -> ringOnAlarm(command.workoutId, command.onHandled)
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
        // Logging the set ends its countdown, ringing or not.
        clearHold(workoutId)
        val duration = unitSettings.defaultRestSeconds.first()
        restStore.replace(restMath.start(workoutId, duration))
    }

    /** Starts a timed set's countdown (D-036). Holding a plank ends the rest before it. */
    private suspend fun startHold(command: TimerCommand.StartHold) {
        val workoutId = command.workoutId
        if (repository.activeWorkout.first()?.id != workoutId) return
        holdStore.state
            .first()
            ?.takeIf { it.workoutId != workoutId }
            ?.let { leftover -> clearHold(leftover.workoutId) }
        stopRinging()
        clearRest(workoutId)
        holdStore.replace(holdMath.start(workoutId, command.workoutMovementId, command.seconds))
    }

    /** Done before zero. A hold already past zero rings instead, so Done never cuts its end short. */
    private suspend fun stopHold(workoutId: Long) {
        val hold = holdStore.state.first() ?: return
        if (holdMath.isDue(hold)) {
            ringIfDue(workoutId)
            return
        }
        holdStore.stop(workoutId, clock.instant())
    }

    /**
     * Rings for [workoutId]'s hold if it is due. The store lets only one
     * caller make the change, so the alarm and the ticker racing at zero ring
     * once. It rings until silenced or [HOLD_RING_LIMIT], whichever is first.
     */
    private suspend fun ringIfDue(workoutId: Long) {
        claimingRing = true
        val ringing =
            try {
                holdStore.markRingingIfDue(workoutId, clock.instant())
            } finally {
                claimingRing = false
            } ?: return
        // Set before anything suspends again, so every later read of the
        // store on this thread finds the hold being rung.
        ringingHold = ringing
        ringer.start()
        postHoldOverAlert(ringing)
        ringLimit?.cancel()
        ringLimit =
            scope.launch {
                delay(HOLD_RING_LIMIT)
                if (ringingHold == ringing) {
                    stopRinging()
                    holdStore.clearIfStill(ringing)
                }
            }
    }

    /** The hold alarm's counterpart of [endRestOnAlarm]. */
    private suspend fun ringOnAlarm(
        workoutId: Long,
        onHandled: ResultReceiver?,
    ) {
        try {
            if (repository.activeWorkout.first()?.id != workoutId) return
            ringIfDue(workoutId)
            withTimeoutOrNull(REST_ALARM_AWAKE_LIMIT) {
                shownHold.first { shown ->
                    shown != null && !(shown.hold?.workoutId == workoutId && holdMath.isDue(shown.hold))
                }
            }
        } finally {
            onHandled?.send(0, null)
        }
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
                    val hold = latestHold
                    if (workoutId != null && rest != null && restMath.isDue(rest, now)) {
                        restEnder.endIfDue(workoutId)
                    }
                    if (workoutId != null && hold != null && holdMath.isDue(hold, now)) {
                        ringIfDue(workoutId)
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
        val wanted = if (isRunning) TimerAlarm(workoutId, rest.endsAt) else null
        if (wanted != null && wanted == scheduledAlarm) return
        if (wanted != null) restAlarms.schedule(wanted) else restAlarms.cancel(workoutId)
        scheduledAlarm = wanted
    }

    /** [syncAlarm] for the hold: armed for a running hold's end, disarmed otherwise. */
    private fun syncHoldAlarm(
        workoutId: Long,
        hold: HoldTimerState?,
        now: Instant,
    ) {
        val isRunning = hold != null && hold.phase == HoldPhase.RUNNING && now.isBefore(hold.endsAt)
        val wanted = if (isRunning) TimerAlarm(workoutId, hold.endsAt) else null
        if (wanted != null && wanted == scheduledHoldAlarm) return
        if (wanted != null) holdAlarms.schedule(wanted) else holdAlarms.cancel(workoutId)
        scheduledHoldAlarm = wanted
    }

    /** Silences [workoutId]'s hold, disarms its alarm, then clears it, in [clearRest]'s order. */
    private suspend fun clearHold(workoutId: Long) {
        if (ringingHold?.workoutId == workoutId) stopRinging()
        holdAlarms.cancel(workoutId)
        if (scheduledHoldAlarm?.workoutId == workoutId) scheduledHoldAlarm = null
        holdStore.clearWorkout(workoutId)
    }

    private fun stopRinging() {
        ringLimit?.cancel()
        ringLimit = null
        ringingHold = null
        ringer.stop()
        getSystemService(NotificationManager::class.java).cancel(WorkoutNotification.HOLD_OVER_NOTIFICATION_ID)
    }

    private suspend fun postHoldOverAlert(hold: HoldTimerState) {
        val workout = repository.workout(hold.workoutId).first()
        if (workout == null || workout.workout.endedAt != null) return
        val notification = WorkoutNotification.buildHoldOver(this, holdOverContent(workout, hold))
        getSystemService(NotificationManager::class.java)
            .notify(WorkoutNotification.HOLD_OVER_NOTIFICATION_ID, notification)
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

    private data class ShownHold(
        val hold: HoldTimerState?,
    )

    private data class Shown(
        val workout: WorkoutWithMovements?,
        val rest: RestTimerState?,
        val hold: HoldTimerState?,
    )

    private sealed interface TimerCommand {
        data class StartRest(
            val workoutId: Long,
        ) : TimerCommand

        data class AdjustRest(
            val workoutId: Long,
            val deltaSeconds: Int,
        ) : TimerCommand

        data class SkipRest(
            val workoutId: Long,
        ) : TimerCommand

        /** [onHandled] hears once the rest is ended and shown, or the service gives up. */
        data class RestAlarm(
            val workoutId: Long,
            val onHandled: ResultReceiver?,
        ) : TimerCommand

        data class StartHold(
            val workoutId: Long,
            val workoutMovementId: Long,
            val seconds: Int,
        ) : TimerCommand

        data class PauseHold(
            val workoutId: Long,
        ) : TimerCommand

        data class ResumeHold(
            val workoutId: Long,
        ) : TimerCommand

        data class StopHold(
            val workoutId: Long,
        ) : TimerCommand

        data class ClearHold(
            val workoutId: Long,
        ) : TimerCommand

        /** [onHandled] hears once the hold is ringing and shown, or the service gives up. */
        data class HoldAlarm(
            val workoutId: Long,
            val onHandled: ResultReceiver?,
        ) : TimerCommand
    }

    /** A start-hold command, or null when the intent lacks its movement entry or a positive time. */
    private fun Intent.startHoldCommand(workoutId: Long): TimerCommand.StartHold? {
        val entryId = getLongExtra(EXTRA_WORKOUT_MOVEMENT_ID, NO_WORKOUT_ID).takeIf { it != NO_WORKOUT_ID }
        val seconds = getIntExtra(EXTRA_HOLD_SECONDS, 0).takeIf { it > 0 }
        if (entryId == null || seconds == null) return null
        return TimerCommand.StartHold(workoutId, entryId, seconds)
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
        ) = ringAlarm(context, ACTION_REST_ALARM, workoutId)

        /** [ringRestAlarm] for a timed set's countdown, which [HoldAlarmReceiver] found current. */
        suspend fun ringHoldAlarm(
            context: Context,
            workoutId: Long,
        ) = ringAlarm(context, ACTION_HOLD_ALARM, workoutId)

        private suspend fun ringAlarm(
            context: Context,
            action: String,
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
                    .setAction(action)
                    .putExtra(EXTRA_WORKOUT_ID, workoutId)
                    .putExtra(EXTRA_ALARM_HANDLED, onHandled)
            try {
                context.applicationContext.startForegroundService(intent)
            } catch (failure: RuntimeException) {
                Log.w(TAG, "could not wake the workout service for $action", failure)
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
