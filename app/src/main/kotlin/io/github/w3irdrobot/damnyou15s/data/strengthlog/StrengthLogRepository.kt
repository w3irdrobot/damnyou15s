package io.github.w3irdrobot.damnyou15s.data.strengthlog

import androidx.room.withTransaction
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.Movement
import io.github.w3irdrobot.damnyou15s.data.Workout
import io.github.w3irdrobot.damnyou15s.data.WorkoutMovement
import io.github.w3irdrobot.damnyou15s.data.toEntry
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant

internal class StrengthLogRepository(
    private val database: AppDatabase,
    private val bundledMovements: suspend () -> List<Movement>,
) {
    private val workouts = database.workoutDao()
    private val movements = database.movementDao()
    private val bodyWeight = database.bodyWeightDao()

    suspend fun preview(
        file: StrengthLogFile,
        unit: WeightUnit,
    ): ImportPlan =
        withContext(Dispatchers.IO) {
            val bundled = if (file is StrengthLogFile.Workouts) bundledMovements() else emptyList()
            database.withTransaction {
                val stored = if (file is StrengthLogFile.Workouts) movements.all() else emptyList()
                plan(file, unit, bundled, stored)
            }
        }

    /** The preview is the only plan we may write. If data changed, ask for confirmation again. */
    suspend fun confirm(
        file: StrengthLogFile,
        preview: ImportPlan,
        onProgress: (Int) -> Unit,
    ): ImportResult =
        withContext(Dispatchers.IO) {
            val bundled = if (file is StrengthLogFile.Workouts) bundledMovements() else emptyList()
            val workoutUnit = (preview as? ImportPlan.Workouts)?.unit
            database.withTransaction {
                val stored = if (file is StrengthLogFile.Workouts) movements.all() else emptyList()
                val current = plan(file, workoutUnit, bundled, stored)
                if (current != preview) {
                    return@withTransaction ImportResult.UpdatedPreview(current)
                }
                when (current) {
                    is ImportPlan.Workouts -> {
                        insertWorkouts(current, stored, onProgress)
                    }

                    is ImportPlan.Measurements -> {
                        bodyWeight.insertAll(current.entries)
                        onProgress(current.count)
                    }
                }
                ImportResult.Finished
            }
        }

    private suspend fun plan(
        file: StrengthLogFile,
        workoutUnit: WeightUnit?,
        bundled: List<Movement>,
        stored: List<Movement>,
    ): ImportPlan =
        when (file) {
            is StrengthLogFile.Workouts -> {
                val groups = file.rows.groupBy(WorkoutRow::workout)
                val seen = mutableSetOf<WorkoutTimes>()
                val pending =
                    groups.filterKeys { key ->
                        val times = key.times
                        seen.add(times) && !workouts.hasWorkoutAt(times.start, times.end)
                    }
                val storedBuiltins = stored.mapNotNull(Movement::builtinId).toSet()
                val unseeded = bundled.filter { it.builtinId !in storedBuiltins }
                // A seeded built-in has the same identity as its catalog entry.
                val catalog = stored.map(::catalogIdentity) + unseeded
                planWorkouts(pending, catalog, checkNotNull(workoutUnit), skipped = groups.size - pending.size)
            }

            is StrengthLogFile.Measurements -> {
                val seen = mutableSetOf<Instant>()
                val pending =
                    file.entries.filter { entry ->
                        seen.add(entry.measuredAt) && !bodyWeight.hasMeasurementAt(entry.measuredAt)
                    }
                ImportPlan.Measurements(pending, skipped = file.entries.size - pending.size)
            }
        }

    private suspend fun insertWorkouts(
        plan: ImportPlan.Workouts,
        stored: List<Movement>,
        onProgress: (Int) -> Unit,
    ) {
        val builtinIds = stored.filter { it.builtinId != null }.associate { it.builtinId to it.id }
        val resolvedIds = mutableMapOf<Movement, Long>()
        for ((index, workout) in plan.workouts.withIndex()) {
            val times = workout.key.times
            val workoutId =
                workouts.insertWorkout(
                    Workout(startedAt = times.start, endedAt = times.end, note = workout.key.title),
                )
            for ((position, entry) in workout.movements.withIndex()) {
                val movement = entry.movement
                val movementId =
                    resolvedIds.getOrPut(movement) {
                        movement.id.takeIf { it != 0L } ?: builtinIds[movement.builtinId] ?: movements.insert(movement)
                    }
                val entryId =
                    workouts.insertWorkoutMovement(
                        WorkoutMovement(workoutId = workoutId, movementId = movementId, position = position + 1),
                    )
                val sets =
                    entry.sets.mapIndexed { setIndex, set ->
                        set.metrics.values(plan.unit).toEntry(entryId, setIndex + 1, set.loggedAt)
                    }
                workouts.insertSets(sets)
            }
            onProgress(index + 1)
        }
    }
}

private fun catalogIdentity(movement: Movement): Movement =
    if (movement.builtinId == null) movement else movement.copy(id = 0)

internal sealed interface ImportResult {
    data object Finished : ImportResult

    data class UpdatedPreview(
        val plan: ImportPlan,
    ) : ImportResult
}
