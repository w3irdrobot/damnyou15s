package io.github.w3irdrobot.damnyou15s

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.w3irdrobot.damnyou15s.data.BodyWeight
import io.github.w3irdrobot.damnyou15s.data.BodyWeightRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

private const val GRAMS_184_6_LB = 83_733
private const val GRAMS_190_4_LB = 86_364
private val ENTRY_TIME = Instant.parse("2026-11-30T13:05:00Z")
private val OTHER_TIME = Instant.parse("2026-11-29T13:05:00Z")
private const val DELETED = "Entry deleted"

// Long enough for a second deletion to land, if one was coming.
private const val SETTLE_MILLIS = 3_000L

/**
 * Swiping a body weight entry deletes it, and Undo puts it back as it was
 * (D-031). Both entries exist in every case, so the list keeps a row while the
 * other is swiped.
 */
@RunWith(AndroidJUnit4::class)
class BodySwipeTest {
    @get:Rule
    val compose = createAppRule()

    private val bodyWeightRepository: BodyWeightRepository
        get() = ApplicationProvider.getApplicationContext<DamnYouApplication>().container.bodyWeightRepository

    @Test
    fun aRealTapOnUndoPutsTheEntryBack() {
        openBody()
        val (entry, other) = runBlocking { writeTwoEntries() }
        compose.waitForText("184.6 lb")

        compose.swipeLeft(compose.onNodeWithText("184.6 lb"))

        // The swipe only revealed; the entry is still there, behind Delete.
        compose.onNodeWithText("Delete").assertExists()
        assertEquals(2, runBlocking { bodyWeightRepository.entries.first() }.size)

        compose.tapRevealedDelete()

        compose.waitForText(DELETED)
        compose.waitUntil(WAIT_MILLIS) { runBlocking { bodyWeightRepository.entries.first() }.size == 1 }

        // A thumb, not the Undo semantics action: a real touch where Undo is drawn.
        tapOn(compose.onNodeWithText("Undo").boundsOnScreen().center)

        compose.waitUntil(WAIT_MILLIS) { runBlocking { bodyWeightRepository.entries.first() }.size == 2 }
        assertEquals(entry, storedEntry(entry.id))
        // The restored row keeps the id it was swiped with, so it must not come
        // back still dismissed and delete itself a second time.
        Thread.sleep(SETTLE_MILLIS)
        assertEquals("the restored entry was deleted again", entry, storedEntry(entry.id))
        assertEquals("the other entry went missing", other, storedEntry(other.id))
        compose.onAllNodes(hasText("184.6 lb")).assertCountEquals(1)
        compose.onAllNodes(hasText(DELETED)).assertCountEquals(0)
    }

    @Test
    fun swipingAnEntryDeletesItAndUndoPutsItBack() {
        openBody()
        val (entry, other) = runBlocking { writeTwoEntries() }
        compose.waitForText("184.6 lb")

        compose.swipeLeft(compose.onNodeWithText("184.6 lb"))

        // The swipe only revealed; the tap on Delete does the deleting.
        compose.onNodeWithText("Delete").assertExists()
        compose.tapRevealedDelete()

        compose.waitForText(DELETED)
        compose.waitUntil(WAIT_MILLIS) { runBlocking { bodyWeightRepository.entries.first() }.size == 1 }

        compose.onNodeWithText("Undo").performClick()

        compose.waitUntil(WAIT_MILLIS) { runBlocking { bodyWeightRepository.entries.first() }.size == 2 }
        assertEquals(entry, storedEntry(entry.id))
        Thread.sleep(SETTLE_MILLIS)
        assertEquals(entry, storedEntry(entry.id))
        assertEquals(other, storedEntry(other.id))
        compose.waitForText("184.6 lb")
        compose.onAllNodes(hasText(DELETED)).assertCountEquals(0)
    }

    private fun openBody() {
        compose.waitForText("Body")
        compose.onNodeWithText("Body").performClick()
        compose.waitForText("No entries yet")
    }

    private fun storedEntry(id: Long): BodyWeight? =
        runBlocking { bodyWeightRepository.entries.first() }.singleOrNull { it.id == id }

    /** Two entries, newest first in the list, so one row stays while the other is swiped. */
    private suspend fun writeTwoEntries(): Pair<BodyWeight, BodyWeight> {
        val newest = bodyWeightRepository.add(GRAMS_184_6_LB, ENTRY_TIME)
        val older = bodyWeightRepository.add(GRAMS_190_4_LB, OTHER_TIME)
        return BodyWeight(newest, ENTRY_TIME, GRAMS_184_6_LB) to BodyWeight(older, OTHER_TIME, GRAMS_190_4_LB)
    }
}
