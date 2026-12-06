package io.github.w3irdrobot.damnyou15s

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextRange
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.BodyWeight
import io.github.w3irdrobot.damnyou15s.data.BodyWeightRepository
import io.github.w3irdrobot.damnyou15s.format.formatEntryDay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val ZONE: ZoneId = ZoneId.systemDefault()
private const val SHEET_OPEN_MILLIS = 2_000L
private val DAY_CELL = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.US)

/**
 * The slice's acceptance flows on a device: log, list, edit, delete, and
 * survive a restart. The orchestrator clears app data between tests.
 */
@RunWith(AndroidJUnit4::class)
class BodyWeightTest {
    @get:Rule
    val compose = createAppRule()

    @Test
    fun loggedWeightAppearsInTheListAndAsTheLatestValue() {
        openBodyTab()

        compose.waitForText("No entries yet")
        addWeight("184.6")

        compose.waitForText("184.6 lb")
        compose.onNodeWithText("184.6").assertIsDisplayed()
    }

    @Test
    fun editingAnEntryUpdatesTheListAndTheLatestValue() {
        openBodyTab()
        addWeight("184.6")

        compose.onNodeWithText("184.6 lb").performClick()
        compose.waitForText("Save")
        compose.onNodeWithContentDescription("Weight").performTextReplacement("185.2")
        compose.clickWhenStill(compose.onNodeWithText("Save"), withTheKeypad = true)

        compose.waitForText("185.2 lb")
        compose.onNodeWithText("185.2").assertIsDisplayed()
    }

    @Test
    fun entriesSurviveARestart() {
        openBodyTab()
        addWeight("184.6")

        assertEquals(listOf(83_733), storedAfterARestart().map { it.weightGrams })
    }

    @Test
    fun editedEntrySurvivesARestart() {
        openBodyTab()
        addWeight("184.6")
        val before = stored().single()

        compose.onNodeWithText("184.6 lb").performClick()
        compose.waitForText("Save")
        compose.onNodeWithContentDescription("Weight").performTextReplacement("190.4")
        compose.clickWhenStill(compose.onNodeWithText("Save"), withTheKeypad = true)
        compose.waitForText("190.4 lb")

        val after = storedAfterARestart().single()
        assertEquals(before.id, after.id)
        assertEquals(before.measuredAt, after.measuredAt)
        assertEquals(86_364, after.weightGrams)
    }

    @Test
    fun deletedEntryStaysDeletedAfterARestart() {
        openBodyTab()
        addWeight("180.5")
        addWeight("185.5")

        compose.onNodeWithText("185.5 lb").performClick()
        compose.waitForText("Delete")
        compose.clickWhenStill(compose.onNodeWithText("Delete"), withTheKeypad = true)
        compose.waitForText("Entry deleted")

        assertEquals(listOf(81_873), storedAfterARestart().map { it.weightGrams })
    }

    @Test
    fun undoPutsADeletedEntryBackAsItWas() {
        openBodyTab()
        addWeight("184.6")
        val before = stored().single()

        compose.onNodeWithText("184.6 lb").performClick()
        compose.waitForText("Delete")
        compose.clickWhenStill(compose.onNodeWithText("Delete"), withTheKeypad = true)
        compose.waitForText("No entries yet")
        compose.onNodeWithText("Undo").performClick()

        compose.waitForText("184.6 lb")
        val after = stored().single()
        assertEquals(before.weightGrams, after.weightGrams)
        assertEquals(before.measuredAt, after.measuredAt)
    }

    @Test
    fun theSheetOpensWithTheWeightSelectedAndTheKeypadUp() {
        openBodyTab()
        addWeight("184.6")

        compose.onNodeWithText("184.6 lb").performClick()
        compose.waitForText("Save")

        compose.waitUntil(WAIT_MILLIS) { compose.isKeypadShowing() }
        val wholeValue = TextRange(0, "184.6".length)
        compose.waitUntil(WAIT_MILLIS) {
            val field = compose.onNodeWithContentDescription("Weight").fetchSemanticsNode().config
            field[SemanticsProperties.Focused] && field[SemanticsProperties.TextSelectionRange] == wholeValue
        }
    }

    @Test
    fun aNewEntryInProgressSurvivesARotation() {
        openBodyTab()
        compose.onNodeWithText("Log weight").performClick()
        compose.waitForText("Save")
        compose.onNodeWithContentDescription("Weight").performTextInput("184.6")
        val yesterday = LocalDate.now(ZONE).minusDays(1)
        pickDay(yesterday)
        compose.waitForText("Yesterday", substring = true)

        compose.activityRule.scenario.recreate()

        compose.waitForText("Save")
        compose.waitForText("184.6")
        compose.waitForText("Yesterday", substring = true)
        compose.clickWhenStill(compose.onNodeWithText("Save"), withTheKeypad = true)
        compose.waitForText("184.6 lb")
        assertEquals(
            yesterday,
            stored()
                .single()
                .measuredAt
                .atZone(ZONE)
                .toLocalDate(),
        )
    }

    @Test
    fun anEditInProgressSurvivesARotation() {
        openBodyTab()
        addWeight("184.6")
        compose.onNodeWithText("184.6 lb").performClick()
        compose.waitForText("Delete")
        compose.onNodeWithContentDescription("Weight").performTextReplacement("185.2")

        compose.activityRule.scenario.recreate()

        compose.waitForText("Delete")
        compose.waitForText("185.2")
        compose.clickWhenStill(compose.onNodeWithText("Save"), withTheKeypad = true)
        compose.waitForText("185.2 lb")
        assertEquals(listOf(84_005), stored().map { it.weightGrams })
    }

    @Test
    fun aNewEntryTakesTheTimeItIsSaved() {
        openBodyTab()
        compose.onNodeWithText("Log weight").performClick()
        compose.waitForText("Save")
        compose.onNodeWithContentDescription("Weight").performTextInput("184.6")
        // Leave the sheet open a while, as when stepping on the scale after opening it.
        Thread.sleep(SHEET_OPEN_MILLIS)
        val beforeSave = Instant.now().truncatedTo(ChronoUnit.MILLIS)

        compose.clickWhenStill(compose.onNodeWithText("Save"), withTheKeypad = true)
        compose.waitForText("184.6 lb")

        val stored = stored().single().measuredAt
        assertTrue("stored $stored, Save tapped at $beforeSave", !stored.isBefore(beforeSave))
    }

    @Test
    fun switchingToKilogramsChangesTheBodyTabButNotStoredGrams() {
        openBodyTab()
        addWeight("184.6")

        chooseWeightUnit("kg")
        openBodyTab()

        compose.waitForText("83.7 kg")
        compose.onNodeWithText("83.7").assertIsDisplayed()
        assertEquals(listOf(83_733), stored().map { it.weightGrams })
    }

    @Test
    fun aDateOnlyEditInKilogramsKeepsTheStoredGrams() {
        openBodyTab()
        addWeight("184.6")
        val before = stored().single()
        chooseWeightUnit("kg")
        openBodyTab()

        compose.onNodeWithText("83.7 kg").performClick()
        compose.waitForText("Save")
        // The sheet shows two decimals, 83.73 kg, which alone would read back as 83,730 g.
        compose.onNodeWithContentDescription("Weight").assertTextEquals("83.73")
        val targetDate = LocalDate.now(ZONE).minusWeeks(1)
        pickDay(targetDate)
        // The keypad stays down after the date picker closes.
        compose.clickWhenStill(compose.onNodeWithText("Save"))

        val after = storedOnceChanged(before)
        assertEquals(before.id, after.id)
        assertEquals(83_733, after.weightGrams)
        assertEquals(targetDate, after.measuredAt.atZone(ZONE).toLocalDate())
    }

    @Test
    fun aWeightTypedInKilogramsIsStoredAsKilograms() {
        chooseWeightUnit("kg")
        openBodyTab()

        addWeight("90", expectedRowText = "90 kg")

        assertEquals(listOf(90_000), stored().map { it.weightGrams })
    }

    @Test
    fun futureDaysCannotBePicked() {
        openBodyTab()
        compose.onNodeWithText("Log weight").performClick()
        compose.waitForText("Save")
        val today = LocalDate.now(ZONE)
        val tomorrow = today.plusDays(1)
        compose.clickWhenStill(compose.onNodeWithText("Date"), withTheKeypad = true)
        compose.waitForText("Select date")
        if (tomorrow.month != today.month) {
            compose.onNodeWithContentDescription("Change to next month").performClick()
        }

        compose.onNodeWithText(tomorrow.format(DAY_CELL)).assertIsNotEnabled()
    }

    @Test
    fun deletingAnEntryRemovesItAndRestoresTheEmptyState() {
        openBodyTab()
        addWeight("184.6")

        compose.onNodeWithText("184.6 lb").performClick()
        compose.waitForText("Delete")
        compose.clickWhenStill(compose.onNodeWithText("Delete"), withTheKeypad = true)

        compose.waitForText("No entries yet")
        compose.onNodeWithText("184.6 lb").assertDoesNotExist()
    }

    @Test
    fun dateOnlyEditKeepsTheStoredGrams() {
        openBodyTab()
        // The list shows one decimal; two decimals go in and stay exact.
        addWeight("184.64", expectedRowText = "184.6 lb")
        val before = stored().single()
        assertEquals(83_751, before.weightGrams)

        compose.onNodeWithText("184.6 lb").performClick()
        compose.waitForText("Save")
        // The sheet reopens showing every accepted decimal.
        compose.onNodeWithText("184.64").assertIsDisplayed()
        // Change only the date: a week back, through the calendar.
        val targetDate = LocalDate.now(ZONE).minusWeeks(1)
        pickDay(targetDate)
        // The keypad stays down after the date picker closes.
        compose.clickWhenStill(compose.onNodeWithText("Save"))

        val after = storedOnceChanged(before)
        assertEquals(before.id, after.id)
        assertEquals(83_751, after.weightGrams)
        assertEquals(
            ZonedDateTime.ofInstant(before.measuredAt, ZONE).toLocalTime(),
            ZonedDateTime.ofInstant(after.measuredAt, ZONE).toLocalTime(),
        )
        assertEquals(targetDate, after.measuredAt.atZone(ZONE).toLocalDate())
    }

    @Test
    fun newestEntryIsListedFirst() {
        openBodyTab()
        addWeight("180.5")
        addWeight("185.5")

        val newest =
            compose
                .onNodeWithText("185.5 lb")
                .fetchSemanticsNode()
                .boundsInWindow.top
        val oldest =
            compose
                .onNodeWithText("180.5 lb")
                .fetchSemanticsNode()
                .boundsInWindow.top
        assertTrue("newest entry should be listed above the older one", newest < oldest)
    }

    @Test
    fun oneDecimalPlaceIsAcceptedAndShown() {
        openBodyTab()
        addWeight("153.8")

        compose.waitForText("153.8 lb")
    }

    private val repository: BodyWeightRepository
        get() = ApplicationProvider.getApplicationContext<DamnYouApplication>().container.bodyWeightRepository

    /** Opens the Body tab and waits for its first database read: the title draws before it. */
    private fun openBodyTab() {
        if (compose.onAllNodes(hasText("Body weight")).fetchSemanticsNodes().isEmpty()) {
            compose.onNodeWithText("Body").performClick()
        }
        compose.waitForText("Log weight")
    }

    private fun addWeight(
        weight: String,
        expectedRowText: String = "$weight lb",
    ) {
        compose.onNodeWithText("Log weight").performClick()
        compose.waitForText("Save")
        compose.onNodeWithContentDescription("Weight").performTextInput(weight)
        compose.clickWhenStill(compose.onNodeWithText("Save"), withTheKeypad = true)
        compose.waitForText(expectedRowText)
    }

    private fun stored(): List<BodyWeight> = runBlocking { repository.entries.first() }

    /**
     * The one stored entry once it differs from [before]. The sheet closes
     * before its write lands, so a read right after Save can still see the
     * old row; an edit that stores nothing new times out here.
     */
    private fun storedOnceChanged(before: BodyWeight): BodyWeight {
        compose.waitUntil(WAIT_MILLIS) { stored().single() != before }
        return stored().single()
    }

    /**
     * The entries the next launch reads: the database file opened again, on
     * its own, the way the app opens it at startup. The process cannot be
     * restarted from inside its own test, so this stands in for that; it reads
     * nothing the running app holds in memory.
     */
    private fun storedAfterARestart(): List<BodyWeight> {
        val context = ApplicationProvider.getApplicationContext<DamnYouApplication>()
        val reopened = AppDatabase.open(context)
        try {
            return runBlocking { BodyWeightRepository(reopened).entries.first() }
        } finally {
            reopened.close()
        }
    }

    /** Sets the weight unit in Settings, reached from the Workout tab, and comes back to Home. */
    private fun chooseWeightUnit(option: String) {
        grantNotificationPermission()
        if (compose.onAllNodes(hasText("Start workout")).fetchSemanticsNodes().isEmpty()) {
            compose.onNodeWithText("Workout").performClick()
        }
        compose.waitForText("Start workout")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.waitForText("WEIGHT UNIT")
        compose.onNodeWithText(option).performClick()
        compose.waitUntil(WAIT_MILLIS) { runCatching { compose.onNodeWithText(option).assertIsSelected() }.isSuccess }
        pressBack()
        compose.waitForText("Start workout")
    }

    /**
     * Picks [day] in the sheet's date picker, which must be this month or
     * earlier. Day cells carry their full date as text ("Tuesday, December 15,
     * 2026"); the emulator runs en-US, so match that pattern.
     */
    private fun pickDay(day: LocalDate) {
        compose.clickWhenStill(compose.onNodeWithText("Date"), withTheKeypad = true)
        compose.waitForText("Select date")
        var visible = LocalDate.now(ZONE).withDayOfMonth(1)
        while (visible.isAfter(day.withDayOfMonth(1))) {
            compose.onNodeWithContentDescription("Change to previous month").performClick()
            visible = visible.minusMonths(1)
        }
        compose.onNodeWithText(day.format(DAY_CELL)).performClick()
        compose.onNodeWithText("OK").performClick()
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodes(hasText("Select date")).fetchSemanticsNodes().isEmpty() }
        // A day tap that missed leaves the sheet on its old day; fail here, not after Save.
        val dayLabel = formatEntryDay(day.atStartOfDay(ZONE).toInstant(), Instant.now(), ZONE)
        compose.onNodeWithText(dayLabel).assertIsDisplayed()
    }
}
