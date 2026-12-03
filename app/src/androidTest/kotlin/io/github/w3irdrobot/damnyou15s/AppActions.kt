package io.github.w3irdrobot.damnyou15s

import android.Manifest
import android.os.Build
import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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

// The app ignores Log taps for a second after a set is logged; a bit longer here.
internal const val LOG_COOLDOWN_MILLIS = 1_200L

internal typealias AppRule = AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>

internal fun ComposeTestRule.waitForText(
    text: String,
    substring: Boolean = false,
    timeoutMillis: Long = WAIT_MILLIS,
) {
    waitUntil(timeoutMillis) { onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty() }
}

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

/** The system Back key, sent the way the navigation bar sends it. */
internal fun pressBack() {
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

internal fun AppRule.logSet(number: Int) {
    val button = "Log set $number"
    waitForText(button)
    onNodeWithText(button).performClick()
    waitForText("Log set ${number + 1}")
    Thread.sleep(LOG_COOLDOWN_MILLIS)
}

/** Logs a distance or timed set with its fields blank, which the button offers as done. */
internal fun AppRule.logSetAsDone(number: Int) {
    val button = "Log set $number as done"
    waitForText(button)
    onNodeWithText(button).performClick()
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
