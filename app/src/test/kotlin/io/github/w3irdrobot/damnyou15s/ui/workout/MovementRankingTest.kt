package io.github.w3irdrobot.damnyou15s.ui.workout

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.readBundledMovements
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

private val START = Instant.parse("2026-12-01T23:32:00Z")
private const val BENCH = "Barbell Bench Press - Medium Grip"
private const val DUMBBELL_BENCH = "Dumbbell Bench Press"

// A name the create sheet accepts that has no letters or digits to search by.
private const val SYMBOLS_ONLY = "!!!"

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class MovementRankingTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private val repository =
        WorkoutRepository(database, Clock.fixed(START, ZoneOffset.UTC)) {
            readBundledMovements(context.assets)
        }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun searchMatchesPrefixesRegardlessOfCase() =
        runTest {
            assertBenchMatch("bEN", matches = true)
        }

    @Test
    fun searchRejectsSubstringsThatDoNotStartAWord() =
        runTest {
            assertBenchMatch("ch", matches = false)
        }

    @Test
    fun searchMatchesPrefixesInAnyWordOrder() =
        runTest {
            assertBenchMatch("mEd bEn", matches = true)
        }

    @Test
    fun searchRequiresEveryPrefixToMatch() =
        runTest {
            assertBenchMatch("bench missing", matches = false)
        }

    @Test
    fun recentsRankMovementsWithoutSetsInReverseAddOrder() =
        runTest {
            val workoutId = repository.startWorkout()
            val catalog = repository.movements.first().associateBy { it.movement.name }
            repository.addMovement(workoutId, catalog.getValue(BENCH).movement.id)
            repository.addMovement(workoutId, catalog.getValue(DUMBBELL_BENCH).movement.id)

            val recent = rankMovements(repository.movements.first(), "").recent

            assertEquals(listOf(DUMBBELL_BENCH, BENCH), recent.map { it.movement.name })
        }

    @Test
    fun recentsRankByLastUseThenWorkoutCount() =
        runTest {
            val entries = benchVariants()
            val recent = rankMovements(entries.reversed(), "").recent

            assertEquals(entries.take(3), recent)
        }

    @Test
    fun searchRanksUsedMatchesByLastUseThenWorkoutCountAheadOfUnused() =
        runTest {
            val entries = benchVariants()
            val matches = rankMovements(entries.reversed(), "bench").movements

            assertEquals(entries, matches)
        }

    @Test
    fun createIsOfferedWhenMatchesHaveOtherNames() =
        runTest {
            val results = rankMovements(repository.movements.first(), "bench press")

            assertTrue(results.movements.isNotEmpty())
            assertTrue(results.offersCreate)
        }

    @Test
    fun createIsNotOfferedForAnExistingNameInOtherCaseAndSpacing() =
        runTest {
            val results = rankMovements(repository.movements.first(), "  barbell  bench PRESS - medium grip ")

            assertFalse(results.offersCreate)
        }

    @Test
    fun createIsNotOfferedWithoutAQuery() =
        runTest {
            assertFalse(rankMovements(repository.movements.first(), " ").offersCreate)
        }

    @Test
    fun aNameOfOnlySymbolsIsFoundByTypingItWhole() =
        runTest {
            repository.createMovement(repository.startWorkout(), SYMBOLS_ONLY, MovementKind.WEIGHT_REPS)

            val results = rankMovements(repository.movements.first(), SYMBOLS_ONLY)

            assertEquals(listOf(SYMBOLS_ONLY), results.movements.map { it.movement.name })
            assertFalse(results.offersCreate)
        }

    private suspend fun assertBenchMatch(
        query: String,
        matches: Boolean,
    ) {
        val bench = repository.movements.first().single { it.movement.name == BENCH }
        val expected = if (matches) listOf(bench) else emptyList()
        assertEquals(expected, rankMovements(listOf(bench), query).movements)
    }

    private suspend fun benchVariants() =
        repository.movements.first().associateBy { it.movement.name }.let { catalog ->
            listOf(
                catalog.getValue("Smith Machine Incline Bench Press").copy(lastUsed = START, workoutCount = 3),
                catalog.getValue(DUMBBELL_BENCH).copy(lastUsed = START, workoutCount = 1),
                catalog.getValue(BENCH).copy(lastUsed = START.minusSeconds(1), workoutCount = 10),
                catalog.getValue("Bench Dips"),
            )
        }
}
