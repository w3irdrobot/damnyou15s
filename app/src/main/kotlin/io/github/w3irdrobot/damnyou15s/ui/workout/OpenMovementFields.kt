package io.github.w3irdrobot.damnyou15s.ui.workout

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.input.then
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import io.github.w3irdrobot.damnyou15s.data.WorkoutMovementWithSets
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.durationToDigits
import io.github.w3irdrobot.damnyou15s.ui.components.CommaAsDecimalPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/**
 * The open movement's set fields, the [Draft] they were filled from, and the
 * unit settings the workout shows. All three change together in one snapshot,
 * so the fields are never read for the wrong movement or in the wrong unit.
 */
class OpenMovementFields {
    val fields = SetFields(onWeightEdited = ::forgetFilledWeight, onDistanceEdited = ::forgetFilledDistance)

    /**
     * The unit settings the workout shows. They change in the same snapshot as
     * the open movement's fields are rewritten in them, so its fields and the
     * sets always show the same units. Null until the settings are read.
     */
    private var shownUnits by mutableStateOf<DisplayUnits?>(null)

    /**
     * The open movement and what its fields were filled with. It changes in the
     * same snapshot as the field text, so the text is never read for the wrong
     * movement or unit. Null until the first fill; the last movement is open.
     */
    private var draft by mutableStateOf<Draft?>(null)

    /** The movement the open draft belongs to, or null before the first fill. */
    val draftMovementId: Long?
        get() = draft?.workoutMovementId

    /** What the fields hold, read again whenever any of it changes. */
    val text: Flow<FieldText> =
        snapshotFlow {
            FieldText(
                units = shownUnits,
                draft = draft,
                weight = fields.weight.text.toString(),
                reps = fields.reps.text.toString(),
                distance = fields.distance.text.toString(),
                time = fields.time.text.toString(),
            )
        }

    /** Shows the workout in the unit settings [settings], the open movement's fields rewritten in them. */
    fun showIn(settings: DisplayUnits) {
        val current = draft
        Snapshot.withMutableSnapshot {
            shownUnits = settings
            if (current != null) {
                rewriteFields(current, settings.forScale(current.units.distance.scale))
            }
        }
    }

    /** Moves the fields read as [current] to [units], as a distance scale switch does. */
    fun switchUnits(
        current: Draft,
        units: DisplayUnits,
    ) {
        Snapshot.withMutableSnapshot { rewriteFields(current, units) }
    }

    /** Empties the fields and forgets the draft; used when the movement the draft belongs to is gone. */
    fun clearFields() {
        Snapshot.withMutableSnapshot {
            draft = null
            fields.weight.setTextAndPlaceCursorAtEnd("")
            fields.reps.setTextAndPlaceCursorAtEnd("")
            fields.distance.setTextAndPlaceCursorAtEnd("")
            fields.time.setTextAndPlaceCursorAtEnd("")
        }
    }

    /** Opens [movement] with its fields filled from its last set, in its units, all in one snapshot. */
    suspend fun fill(movement: WorkoutMovementWithSets) {
        val settings = snapshotFlow { shownUnits }.filterNotNull().first()
        val units = settings.forScale(movement.movement.distanceScale)
        val lastSet = movement.sets.lastOrNull()
        val filled =
            Draft(
                workoutMovementId = movement.workoutMovement.id,
                kind = movement.movement.kind,
                units = units,
                filledWeightGrams = lastSet?.weightGrams,
                filledDistanceMm = lastSet?.distanceMm,
            )
        Snapshot.withMutableSnapshot {
            draft = filled
            fields.weight.setTextAndPlaceCursorAtEnd(filled.weightText)
            fields.reps.setTextAndPlaceCursorAtEnd(lastSet?.reps?.toString().orEmpty())
            fields.distance.setTextAndPlaceCursorAtEnd(filled.distanceText)
            fields.time.setTextAndPlaceCursorAtEnd(lastSet?.durationSeconds?.let(::durationToDigits).orEmpty())
        }
    }

    /** The user changed the weight, so it is read as typed from now on. */
    private fun forgetFilledWeight() {
        val current = draft ?: return
        if (current.filledWeightGrams != null) {
            draft = current.copy(filledWeightGrams = null)
        }
    }

    /** The user changed the distance, so it is read as typed from now on. */
    private fun forgetFilledDistance() {
        val current = draft ?: return
        if (current.filledDistanceMm != null) {
            draft = current.copy(filledDistanceMm = null)
        }
    }

    /**
     * Moves the open movement's fields to [units], inside the caller's mutable
     * snapshot. A weight or distance whose unit changes keeps its amount: it
     * is read in the unit the field showed and written out in the new one, and
     * kept as filled so switching back and forth never compounds rounding. One
     * that is not valid is cleared rather than read in the other unit.
     */
    private fun rewriteFields(
        current: Draft,
        units: DisplayUnits,
    ) {
        val held =
            SetInput(
                draft = current,
                weight = fields.weight.text.toString(),
                reps = "",
                distance = fields.distance.text.toString(),
                time = "",
            )
        val isWeightUnitChange = units.weight != current.units.weight
        val isDistanceUnitChange = units.distance != current.units.distance
        val rewritten =
            current.copy(
                units = units,
                filledWeightGrams = if (isWeightUnitChange) held.weightGrams else current.filledWeightGrams,
                filledDistanceMm = if (isDistanceUnitChange) held.distanceMm else current.filledDistanceMm,
            )
        draft = rewritten
        if (isWeightUnitChange) {
            fields.weight.setTextAndPlaceCursorAtEnd(rewritten.weightText)
        }
        if (isDistanceUnitChange) {
            fields.distance.setTextAndPlaceCursorAtEnd(rewritten.distanceText)
        }
    }
}

/**
 * The open movement's text fields; its kind decides which ones show. The
 * weight and distance fields report the user's edits, which end their filled
 * values (see [Draft]).
 */
class SetFields(
    onWeightEdited: () -> Unit,
    onDistanceEdited: () -> Unit,
) {
    val weight = TextFieldState()
    val reps = TextFieldState()
    val distance = TextFieldState()

    /** Digits only, shown as a clock. */
    val time = TextFieldState()

    val weightInput: InputTransformation = CommaAsDecimalPoint.then(userEdits(onWeightEdited))
    val distanceInput: InputTransformation = CommaAsDecimalPoint.then(userEdits(onDistanceEdited))
}

/** What the fields hold, the draft they were filled from, and the units shown, read in one snapshot. */
data class FieldText(
    val units: DisplayUnits?,
    val draft: Draft?,
    val weight: String,
    val reps: String,
    val distance: String,
    val time: String,
) {
    /** The fields read for [open]; before its first fill they are read in its own units with nothing filled. */
    fun asInput(open: MovementUi): SetInput {
        val openDraft = draft?.takeIf { it.workoutMovementId == open.workoutMovementId }
        return if (openDraft != null) {
            SetInput(draft = openDraft, weight = weight, reps = reps, distance = distance, time = time)
        } else {
            // The open movement's fields are not filled yet; the texts in hand belong
            // to a movement that may already be gone, so they must not leak into a
            // loggable input for this one.
            SetInput(
                draft = Draft(workoutMovementId = open.workoutMovementId, kind = open.kind, units = open.units),
                weight = "",
                reps = "",
                distance = "",
                time = "",
            )
        }
    }
}
