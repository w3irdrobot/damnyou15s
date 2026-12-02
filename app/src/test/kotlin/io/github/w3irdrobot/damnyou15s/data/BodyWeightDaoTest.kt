package io.github.w3irdrobot.damnyou15s.data

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

private val OCT_26 = Instant.parse("2026-10-26T13:05:00Z")
private val NOV_02 = Instant.parse("2026-11-02T13:05:00Z")
private val NOV_30 = Instant.parse("2026-11-30T13:05:00Z")
private const val GRAMS_187_9_LB = 85_230
private const val GRAMS_186_8_LB = 84_731
private const val GRAMS_184_6_LB = 83_733

/** Runs on the app's own database file, opened the way the app opens it. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class BodyWeightDaoTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var database: AppDatabase
    private lateinit var repository: BodyWeightRepository

    @Before
    fun openDatabase() {
        context.deleteDatabase(AppDatabase.FILE_NAME)
        database = AppDatabase.open(context)
        repository = BodyWeightRepository(database)
    }

    @After
    fun closeDatabase() {
        database.close()
        context.deleteDatabase(AppDatabase.FILE_NAME)
    }

    @Test
    fun entriesComeBackOldestFirst() =
        runTest {
            repository.add(GRAMS_184_6_LB, NOV_30)
            repository.add(GRAMS_187_9_LB, OCT_26)
            repository.add(GRAMS_186_8_LB, NOV_02)

            val entries = repository.entries.first()

            assertEquals(listOf(OCT_26, NOV_02, NOV_30), entries.map { it.measuredAt })
        }

    @Test
    fun moreThanOneEntryOnOneDayIsKept() =
        runTest {
            repository.add(GRAMS_186_8_LB, NOV_30)
            repository.add(GRAMS_184_6_LB, NOV_30.plusSeconds(60 * 60 * 8))

            val entries = repository.entries.first()

            assertEquals(2, entries.size)
            assertEquals(listOf(GRAMS_186_8_LB, GRAMS_184_6_LB), entries.map { it.weightGrams })
        }

    @Test
    fun updateReplacesTheStoredWeightAndKeepsTheId() =
        runTest {
            val id = repository.add(GRAMS_186_8_LB, NOV_02)

            repository.update(id, GRAMS_184_6_LB, NOV_02)

            val entry = repository.entries.first().single()
            assertEquals(id, entry.id)
            assertEquals(GRAMS_184_6_LB, entry.weightGrams)
            assertEquals(NOV_02, entry.measuredAt)
        }

    @Test
    fun deleteRemovesOnlyTheGivenEntry() =
        runTest {
            val keep = repository.add(GRAMS_187_9_LB, OCT_26)
            val drop = repository.add(GRAMS_186_8_LB, NOV_02)

            repository.delete(drop)

            assertEquals(listOf(keep), repository.entries.first().map { it.id })
        }

    @Test
    fun addsEditsAndDeletesSurviveReopeningTheAppDatabase() =
        runTest {
            val kept = repository.add(GRAMS_187_9_LB, OCT_26)
            val edited = repository.add(GRAMS_186_8_LB, NOV_02)
            val deleted = repository.add(GRAMS_184_6_LB, NOV_30)
            repository.update(edited, GRAMS_184_6_LB, NOV_02)
            repository.delete(deleted)

            // What an app restart does to the data: the process's database is
            // closed, and the next launch opens the file again the same way.
            database.close()
            database = AppDatabase.open(context)
            repository = BodyWeightRepository(database)

            val entries = repository.entries.first()
            assertEquals(listOf(kept, edited), entries.map { it.id })
            assertEquals(listOf(GRAMS_187_9_LB, GRAMS_184_6_LB), entries.map { it.weightGrams })
            assertEquals(listOf(OCT_26, NOV_02), entries.map { it.measuredAt })
        }

    @Test
    fun entriesAreOrderedByTimeThenInsertionOrder() =
        runTest {
            repository.add(GRAMS_187_9_LB, NOV_30)
            repository.add(GRAMS_186_8_LB, NOV_30)

            val weights = repository.entries.first().map { it.weightGrams }
            assertEquals(listOf(GRAMS_187_9_LB, GRAMS_186_8_LB), weights)
            assertTrue(
                repository.entries
                    .first()
                    .zipWithNext()
                    .all { (a, b) -> a.id < b.id },
            )
        }
}
