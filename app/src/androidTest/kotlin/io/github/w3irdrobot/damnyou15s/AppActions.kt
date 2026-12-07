package io.github.w3irdrobot.damnyou15s

import android.Manifest
import android.os.Build
import android.os.SystemClock
import android.view.Choreographer
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.IdlingResource
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.unit.toSize
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import kotlinx.coroutines.flow.first

// Shared steps for the instrumented tests, written the way a person uses the app.

internal const val BENCH_PRESS = "Barbell Bench Press - Medium Grip"

// The longest a step may take to show. The emulator renders in software and can
// take a second a frame while other builds run on the machine, so this is
// generous; a wait still ends as soon as what it waits for shows.
internal const val WAIT_MILLIS = 30_000L

// How often a test's Back looks again whether the app would take it.
private const val GUARD_POLL_MILLIS = 20L

// The app ignores Log taps for a second after a set is logged; a bit longer here.
internal const val LOG_COOLDOWN_MILLIS = 1_200L

internal typealias AppRule = AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>

/**
 * Whether the test waits out the moment the app ignores taps for before it
 * looks at the screen or taps. A double tap turns it off to watch the screen
 * between its two taps.
 */
@Volatile
internal var waitsOutIgnoredTaps = true

/**
 * The app in a test. For a moment after the screen changes, the app ignores
 * taps, so the second half of a double tap cannot reach what appeared under
 * it. A test's own taps are deliberate ones, so they wait that moment out; the
 * raw double taps in DoubleTapTest do not wait.
 */
internal fun createAppRule(): AppRule =
    createAndroidComposeRule<MainActivity>().apply {
        val guard = ApplicationProvider.getApplicationContext<DamnYouApplication>().container.tapGuard
        registerIdlingResource(
            object : IdlingResource {
                override val isIdleNow: Boolean
                    get() = !waitsOutIgnoredTaps || !guard.isIgnoringTouches
            },
        )
    }

internal fun ComposeTestRule.waitForText(
    text: String,
    substring: Boolean = false,
    timeoutMillis: Long = WAIT_MILLIS,
) {
    try {
        waitUntil(timeoutMillis) {
            onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty()
        }
    } catch (error: ComposeTimeoutException) {
        // Say what was on screen instead, in logcat, under the tag below.
        onRoot().printToLog(MISSING_TEXT_TAG)
        throw AssertionError("'$text' never appeared within $timeoutMillis ms", error)
    }
}

/** The logcat tag a failed [waitForText] prints the screen under. */
internal const val MISSING_TEXT_TAG = "MissingText"

/** Grants what the notification needs on API 33+, as if the user had allowed it. */
internal fun grantNotificationPermission() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation.grantRuntimePermission(
            instrumentation.targetContext.packageName,
            Manifest.permission.POST_NOTIFICATIONS,
        )
    }
}

internal fun AppRule.startWorkout() {
    // The first Start workout asks for the notification permission on API 33+;
    // grant it so the tests land on the workout screen like an accepted prompt would.
    grantNotificationPermission()
    // Home draws nothing until its first database read returns.
    waitForText("Start workout")
    onNodeWithText("Start workout").performClick()
    waitForText("Stop")
}

/** From the empty workout or the Add movement link, picks a movement from the list. */
internal fun AppRule.addMovement(name: String) {
    val isEmptyWorkout = onAllNodes(hasText("Nothing logged yet")).fetchSemanticsNodes().isNotEmpty()
    if (isEmptyWorkout) {
        onNodeWithText("Add movement").performClick()
    }
    searchMovements(name)
    val result = hasText(name) and !hasSetTextAction()
    waitUntil(WAIT_MILLIS) { onAllNodes(result).fetchSemanticsNodes().isNotEmpty() }
    onNode(result).performClick()
    waitForText("Log set", substring = true)
}

internal fun AppRule.searchMovements(query: String) {
    onNodeWithContentDescription("Search movements").performTextInput(query)
}

internal fun AppRule.typeSet(
    weight: String,
    reps: String,
) {
    if (weight.isNotEmpty()) {
        onNodeWithContentDescription("Weight").performTextInput(weight)
    }
    if (reps.isNotEmpty()) {
        onNodeWithContentDescription("Reps").performTextInput(reps)
    }
}

internal fun AppRule.isKeypadShowing(): Boolean {
    val insets = ViewCompat.getRootWindowInsets(activity.window.decorView) ?: return false
    return insets.isVisible(WindowInsetsCompat.Type.ime())
}

/** Whether the node with [text] is on screen in full, above the keypad and the navigation bar. */
internal fun AppRule.isFullyVisible(text: String): Boolean {
    val node = onAllNodes(hasText(text)).fetchSemanticsNodes().singleOrNull() ?: return false
    val root = activity.window.decorView
    val insets = ViewCompat.getRootWindowInsets(root) ?: return false
    val covered = insets.getInsets(WindowInsetsCompat.Type.ime() or WindowInsetsCompat.Type.systemBars())
    val unclipped = onNodeWithText(text).getUnclippedBoundsInRoot()
    val bounds = node.boundsInWindow
    val fullHeight = with(density) { (unclipped.bottom - unclipped.top).toPx() }
    if (bounds.height + 1f < fullHeight) return false
    return bounds.top >= covered.top && bounds.bottom <= root.height - covered.bottom
}

/** Where the keypad's top edge is on screen, or null while the keypad is down. */
private fun AppRule.keypadTopOnScreen(): Float? {
    val root = activity.window.decorView
    val insets = ViewCompat.getRootWindowInsets(root) ?: return null
    if (!insets.isVisible(WindowInsetsCompat.Type.ime())) return null
    val origin = IntArray(2).also { root.getLocationOnScreen(it) }
    return (origin[1] + root.height - insets.getInsets(WindowInsetsCompat.Type.ime()).bottom).toFloat()
}

// How long a button must hold still before a test taps it, and how many frames
// the app must run meanwhile. A frame is what moves it, so looks with no frame
// between them show nothing new.
private const val STILL_MILLIS = 300L
private const val STILL_FRAMES = 3

/**
 * Waits for [node] to stop moving, so a tap aimed at it lands on it, and
 * returns where it stopped.
 *
 * Focusing a field brings the keypad up, and the keypad lifts what sits above
 * it: a sheet's Save moves from the bottom of the screen to just above the
 * keypad. On a busy device the keypad can land a second or more after the
 * focus, and a click aimed at Save's old place goes to the keypad. So with
 * [withTheKeypad], the keypad must be up and the node above it. Either way the
 * node and the keypad must then hold still for [STILL_MILLIS] of real time with
 * frames run in between.
 *
 * Each look at the screen also waits out the moment the app ignores taps for,
 * unless the caller turned that off, so a tap sent right after this lands.
 */
internal fun AppRule.awaitStill(
    node: SemanticsNodeInteraction,
    withTheKeypad: Boolean = false,
): Rect {
    val frames = FrameCounter()
    var bounds = Rect.Zero
    var keypadTop: Float? = null
    var stillSince = SystemClock.uptimeMillis()
    try {
        var framesBefore = 0
        waitUntil(WAIT_MILLIS) {
            val nowBounds = node.boundsOnScreen()
            val nowKeypadTop = keypadTopOnScreen()
            val now = SystemClock.uptimeMillis()
            if (nowBounds != bounds || nowKeypadTop != keypadTop) {
                bounds = nowBounds
                keypadTop = nowKeypadTop
                stillSince = now
                framesBefore = frames.count
            }
            val inPlace = !withTheKeypad || keypadTop.let { it != null && bounds.bottom <= it }
            inPlace && now - stillSince >= STILL_MILLIS && frames.count - framesBefore >= STILL_FRAMES
        }
        return bounds
    } catch (error: ComposeTimeoutException) {
        // A bare 30 s timeout says nothing about which half of the wait failed.
        val keypad = if (isKeypadShowing()) "up" else "down"
        throw AssertionError(
            "The target never held still: last bounds $bounds, keypad $keypad, " +
                "keypad top $keypadTop, keypad required $withTheKeypad",
            error,
        )
    } finally {
        frames.stop()
    }
}

/** Clicks [node] once it has stopped moving; see [awaitStill]. */
internal fun AppRule.clickWhenStill(
    node: SemanticsNodeInteraction,
    withTheKeypad: Boolean = false,
) {
    awaitStill(node, withTheKeypad)
    node.performClick()
}

/** Counts the frames the app's main thread runs, where all its windows lay out and draw, until stopped. */
private class FrameCounter : Choreographer.FrameCallback {
    @Volatile
    var count = 0
        private set

    @Volatile
    private var running = true

    init {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        count++
        if (running) {
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    fun stop() {
        running = false
    }
}

/** The node's bounds in screen pixels, whichever window it is in: the app's, a sheet's, or a menu's. */
internal fun SemanticsNodeInteraction.boundsOnScreen(): Rect {
    val node = fetchSemanticsNode()
    return Rect(node.positionOnScreen, node.size.toSize())
}

internal fun AppRule.startWorkoutWithOneSet() {
    startWorkout()
    addMovement(BENCH_PRESS)
    typeSet(weight = "225", reps = "5")
    logSet(1)
}

/** With a field focused: the first Back closes the keypad, the second is the screen's. */
internal fun AppRule.pressBackTwiceFromTheKeypad() {
    waitUntil(WAIT_MILLIS) { isKeypadShowing() }
    pressBack()
    waitUntil(WAIT_MILLIS) { !isKeypadShowing() }
    pressBack()
}

/**
 * The system Back key, sent the way the navigation bar sends it. A test's own
 * Back is a deliberate one, so like its taps it waits out the moment after a
 * screen change, when the app swallows Back and taps alike.
 */
internal fun pressBack() {
    val guard = ApplicationProvider.getApplicationContext<DamnYouApplication>().container.tapGuard
    val deadline = SystemClock.uptimeMillis() + WAIT_MILLIS
    while ((guard.isIgnoringTouches || guard.isBackSwallowArmed()) && SystemClock.uptimeMillis() < deadline) {
        SystemClock.sleep(GUARD_POLL_MILLIS)
    }
    InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
}

/** Types one key at a time, the way the keypad sends them. */
internal fun AppRule.typeKeys(
    field: String,
    keys: String,
) {
    val node = onNodeWithContentDescription(field)
    keys.forEach { key -> node.performTextInput(key.toString()) }
}

/**
 * Taps the Log button once it has stopped moving, which the keypad opening or
 * closing above it does. The keypad is not required: typing into a field
 * focuses it, but the emulator's hardware keyboard means the keypad may stay
 * down, and a Log tap that waited for one would hang.
 */
internal fun AppRule.logSet(number: Int) {
    val button = "Log set $number"
    waitForText(button)
    clickWhenStill(onNodeWithText(button))
    waitForText("Log set ${number + 1}")
    Thread.sleep(LOG_COOLDOWN_MILLIS)
}

/** Logs a distance or timed set with its fields blank, which the button offers as done. */
internal fun AppRule.logSetAsDone(number: Int) {
    val button = "Log set $number as done"
    waitForText(button)
    clickWhenStill(onNodeWithText(button))
    waitForText("Log set ${number + 1} as done")
    Thread.sleep(LOG_COOLDOWN_MILLIS)
}

/** Replaces a field's value, as a tap that selects it and typing would. */
internal fun AppRule.replaceText(
    field: String,
    text: String,
) {
    val node = onNodeWithContentDescription(field)
    node.performTextClearance()
    if (text.isNotEmpty()) {
        node.performTextInput(text)
    }
}

/** The text a field holds, as its editable text reads. */
internal fun AppRule.fieldText(field: String): String? =
    onNodeWithContentDescription(field)
        .fetchSemanticsNode()
        .config
        .getOrNull(SemanticsProperties.EditableText)
        ?.text

internal suspend fun WorkoutRepository.activeWorkoutMovements(): Map<String, Int> {
    val active = activeWorkout.first() ?: return emptyMap()
    val workout = workout(active.id).first() ?: return emptyMap()
    return workout.movements.associate { it.movement.name to it.sets.size }
}

internal suspend fun WorkoutRepository.activeSets() =
    activeWorkout.first()?.let { active -> workout(active.id).first()?.movements?.flatMap { it.sets } }.orEmpty()

private const val SWIPE_STEPS = 16

/** Drags the row named [contentDescription] from right to left, the way a thumb would. */
internal fun AppRule.swipeLeft(contentDescription: String) = swipeLeft(onNodeWithContentDescription(contentDescription))

/** Drags [node], across its whole width, from right to left, the way a thumb would. */
internal fun AppRule.swipeLeft(node: SemanticsNodeInteraction) {
    val bounds = node.fetchSemanticsNode().boundsInWindow
    val y = (bounds.top + bounds.bottom) / 2f
    val fromX = bounds.right - 24f
    val toX = bounds.left + 24f
    val downTime = SystemClock.uptimeMillis()
    injectTouch(downTime, MotionEvent.ACTION_DOWN, fromX, y)
    for (step in 1..SWIPE_STEPS) {
        val fraction = step.toFloat() / SWIPE_STEPS
        injectTouch(downTime, MotionEvent.ACTION_MOVE, fromX + (toX - fromX) * fraction, y)
    }
    injectTouch(downTime, MotionEvent.ACTION_UP, toX, y)
}

/**
 * Taps the Delete button a swipe revealed, the way a thumb would. The swipe
 * alone deletes nothing; this tap is what deletes (D-034).
 */
internal fun AppRule.tapRevealedDelete() {
    waitUntil { onAllNodesWithText("Delete").fetchSemanticsNodes().isNotEmpty() }
    tapOn(onNodeWithText("Delete").fetchSemanticsNode().boundsInWindow.center)
}

/**
 * One real tap at [point] on screen, the way a thumb sends it, stamped with
 * [downTime] so a caller can judge it by the app's double-tap rule. The test
 * framework's own clicks go through Compose's semantics and skip the window
 * filters a finger passes, so a control only ever proven that way is not
 * proven for a thumb.
 */
internal fun tapOn(
    point: Offset,
    downTime: Long = SystemClock.uptimeMillis(),
) {
    injectTouch(downTime, MotionEvent.ACTION_DOWN, point.x, point.y)
    injectTouch(downTime, MotionEvent.ACTION_UP, point.x, point.y)
}

/**
 * Sends one touchscreen event of a gesture that went down at [downTime], the
 * way the touchscreen does, so it passes through the app's window filters.
 */
internal fun injectTouch(
    downTime: Long,
    action: Int,
    x: Float,
    y: Float,
) {
    val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0)
    event.source = InputDevice.SOURCE_TOUCHSCREEN
    val injected = InstrumentationRegistry.getInstrumentation().uiAutomation.injectInputEvent(event, true)
    event.recycle()
    check(injected) { "The system refused a touch event ($action at $x, $y)" }
}
