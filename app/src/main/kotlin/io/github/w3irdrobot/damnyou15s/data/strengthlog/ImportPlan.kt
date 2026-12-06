package io.github.w3irdrobot.damnyou15s.data.strengthlog

import io.github.w3irdrobot.damnyou15s.data.BodyWeight
import io.github.w3irdrobot.damnyou15s.data.Movement
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.movementNameKey
import io.github.w3irdrobot.damnyou15s.data.normalizedMovementName
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import java.time.Instant

internal sealed interface ImportPlan {
    val count: Int
    val skipped: Int

    data class Workouts(
        val workouts: List<ImportedWorkout>,
        val newMovements: List<Movement>,
        val unit: WeightUnit,
        override val skipped: Int,
    ) : ImportPlan {
        override val count = workouts.size
        val setCount = workouts.sumOf { workout -> workout.movements.sumOf { it.sets.size } }
    }

    data class Measurements(
        val entries: List<BodyWeight>,
        override val skipped: Int,
    ) : ImportPlan {
        override val count = entries.size
    }
}

internal data class ImportedWorkout(
    val key: WorkoutKey,
    val movements: List<ImportedMovement>,
)

internal data class ImportedMovement(
    val movement: Movement,
    val sets: List<ImportedSet>,
)

internal data class ImportedSet(
    val metrics: ImportedMetrics,
    val loggedAt: Instant,
)

internal fun planWorkouts(
    workouts: Map<WorkoutKey, List<WorkoutRow>>,
    catalog: List<Movement>,
    unit: WeightUnit,
    skipped: Int,
): ImportPlan.Workouts {
    val resolver = ImportMovementResolver(catalog)
    val planned =
        workouts.map { (key, rows) ->
            val setsByMovement = linkedMapOf<Movement, MutableList<ImportedSet>>()
            for (row in rows) {
                val movement = resolver.resolve(row)
                val set = ImportedSet(row.metrics, row.checked ?: key.times.start)
                setsByMovement.getOrPut(movement, ::mutableListOf).add(set)
            }
            ImportedWorkout(key, setsByMovement.map { (movement, sets) -> ImportedMovement(movement, sets) })
        }
    return ImportPlan.Workouts(planned, resolver.newMovements.toList(), unit, skipped)
}

private class ImportMovementResolver(
    catalog: List<Movement>,
) {
    private val keys = mutableMapOf<String, String>()
    private val movementsByKey = mutableMapOf<String, Movement>()
    val newMovements = mutableListOf<Movement>()

    init {
        for (movement in catalog) {
            val key = keyFor(movement.name)
            movementsByKey.putIfAbsent(key, movement)
        }
    }

    fun resolve(row: WorkoutRow): Movement {
        val match = findMovement(row.exercise)
        val kind = row.metrics.kind
        if (match?.kind == kind) {
            return match
        }

        val name = if (match == null) row.exercise else alternateName(match.name.normalizedMovementName(), kind)
        val key = keyFor(name)
        val compatible = movementsByKey[key]
        if (compatible != null) {
            return compatible
        }

        val scale = (row.metrics as? ImportedMetrics.Distance)?.scale
        val movement = Movement(name = name, kind = kind, distanceScale = scale, isCustom = true)
        movementsByKey[key] = movement
        newMovements.add(movement)
        return movement
    }

    private fun alternateName(
        base: String,
        kind: MovementKind,
    ): String {
        val suffix =
            when (kind) {
                MovementKind.WEIGHT_REPS -> "weight"
                MovementKind.DISTANCE -> "distance"
                MovementKind.TIME -> "timed"
            }
        val alternate = "$base ($suffix)"
        var candidate = alternate
        var number = 2
        while (true) {
            val match = findMovement(candidate)
            if (match == null || match.kind == kind) {
                return candidate
            }
            candidate = "$alternate $number"
            number++
        }
    }

    private fun findMovement(name: String): Movement? = movementsByKey[keyFor(name)]

    private fun keyFor(name: String): String = keys.getOrPut(name) { name.movementNameKey() }
}
