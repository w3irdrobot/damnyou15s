package io.github.w3irdrobot.damnyou15s.records

import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.data.WorkoutWithMovements

/**
 * Which of a movement's sets are personal records (D-018, D-020). Records are
 * computed from the set history, never stored, so editing or deleting a set
 * can never leave a stale record behind.
 */
object Records {
    /**
     * The ids of [history]'s sets that are records. [history] holds every set
     * of one movement, in any order; "earlier" means earlier by logged time,
     * with position and then id breaking ties, so earlier sets in the same
     * workout count as history too (D-018).
     *
     * A weight × reps set is a record when no earlier set of the movement
     * matched or beat it on both weight and reps, so a new heaviest weight
     * always qualifies and so does more reps than any earlier set at that
     * weight or a heavier one. A bodyweight set counts as no added weight and
     * competes with weighted sets: bodyweight × 5 after 25 lb × 8 is not a
     * record, bodyweight × 9 is. A distance movement's record is its longest
     * distance and a timed one's its longest duration; a set logged without
     * that number is never a record and never one to beat (D-020).
     *
     * Markers stay hidden in the movement's first session that has a number
     * to compare, where every set would otherwise be one. That is usually its
     * first-ever session, but an all-"Done" session before it, common in
     * imported history, has nothing to beat and does not count.
     */
    fun recordSetIds(
        history: List<SetEntry>,
        kind: MovementKind,
    ): Set<Long> {
        val ordered = history.sortedWith(compareBy({ it.loggedAt }, { it.position }, { it.id }))
        val firstNumberedSet = ordered.firstOrNull { comparedNumber(it, kind) != null } ?: return emptySet()
        val firstSession = firstNumberedSet.workoutMovementId
        val records = mutableSetOf<Long>()
        // The sets logged before the one being judged, in order.
        val earlier = mutableListOf<SetEntry>()
        for (set in ordered) {
            if (set.workoutMovementId != firstSession && beatsHistory(set, earlier, kind)) {
                records.add(set.id)
            }
            earlier.add(set)
        }
        return records
    }

    /**
     * Each movement's record set ids over [allWorkouts], which must hold
     * every workout that logged the movement, finished and active alike, in
     * any order. The History list shows only finished workouts but must pass
     * the active one too: an imported finished workout can be logged later
     * than a set logged in the active one, so leaving either out changes
     * which sets are records. The rule then runs once per movement over the
     * data in hand, instead of a query per movement per workout.
     */
    fun recordSetIds(allWorkouts: List<WorkoutWithMovements>): Map<Long, Set<Long>> {
        val kindByMovement = HashMap<Long, MovementKind>()
        val historyByMovement = HashMap<Long, MutableList<SetEntry>>()
        for (workout in allWorkouts) {
            for (entry in workout.movements) {
                kindByMovement.putIfAbsent(entry.movement.id, entry.movement.kind)
                historyByMovement.getOrPut(entry.movement.id) { mutableListOf() }.addAll(entry.sets)
            }
        }
        return historyByMovement.mapValues { (movementId, history) ->
            recordSetIds(history, kindByMovement.getValue(movementId))
        }
    }

    /**
     * The movement's single best set (D-022): the heaviest weight for weight ×
     * reps, ties broken by reps; the longest distance or duration otherwise.
     * Only sets that carry the number their kind records can hold it, so a
     * blank "Done" set never does, and when the best value was set more than
     * once, the first set to hold it is the record, as D-018 counts a match
     * as no record. The best set is always among the sets [recordSetIds]
     * marks: nothing before it matched or beat it on both weight and reps, or
     * ran as far or as long.
     */
    fun bestSet(
        history: List<SetEntry>,
        kind: MovementKind,
    ): SetEntry? {
        val numbered = history.filter { comparedNumber(it, kind) != null }
        if (numbered.isEmpty()) {
            return null
        }
        val ordered = numbered.sortedWith(compareBy({ it.loggedAt }, { it.position }, { it.id }))
        return when (kind) {
            MovementKind.WEIGHT_REPS -> ordered.maxWithOrNull(compareBy({ it.weightGrams ?: 0 }, { it.reps ?: 0 }))
            MovementKind.DISTANCE -> ordered.maxWithOrNull(compareBy { it.distanceMm ?: 0 })
            MovementKind.TIME -> ordered.maxWithOrNull(compareBy { it.durationSeconds ?: 0 })
        }
    }

    /** The number a set of [kind] competes on, or null when it was logged without one. */
    internal fun comparedNumber(
        set: SetEntry,
        kind: MovementKind,
    ): Int? =
        when (kind) {
            MovementKind.WEIGHT_REPS -> set.reps
            MovementKind.DISTANCE -> set.distanceMm
            MovementKind.TIME -> set.durationSeconds
        }

    /** Whether [set] beats every earlier set the way its kind records (D-018). */
    private fun beatsHistory(
        set: SetEntry,
        earlier: List<SetEntry>,
        kind: MovementKind,
    ): Boolean =
        when (kind) {
            MovementKind.WEIGHT_REPS -> beatsWeightRepsHistory(set, earlier)
            MovementKind.DISTANCE, MovementKind.TIME -> beatsLongest(set, earlier, kind)
        }

    /** No earlier set matched or beat it on both weight and reps; no weight counts as zero added weight. */
    private fun beatsWeightRepsHistory(
        set: SetEntry,
        earlier: List<SetEntry>,
    ): Boolean {
        val reps = set.reps ?: return false
        val weightGrams = set.weightGrams ?: 0
        return earlier.none { earlierSet ->
            val earlierMatchesReps = (earlierSet.reps ?: 0) >= reps
            val earlierMatchesWeight = (earlierSet.weightGrams ?: 0) >= weightGrams
            earlierMatchesReps && earlierMatchesWeight
        }
    }

    /** A missing number is never a record, and an equal earlier one means it is not either. */
    private fun beatsLongest(
        set: SetEntry,
        earlier: List<SetEntry>,
        kind: MovementKind,
    ): Boolean {
        val longest = comparedNumber(set, kind) ?: return false
        return earlier.none { earlierSet ->
            val earlierNumber = comparedNumber(earlierSet, kind)
            earlierNumber != null && earlierNumber >= longest
        }
    }
}
