package io.github.w3irdrobot.damnyou15s.ui.sheets

/** What the note sheet is editing, and what saving it means. */
sealed interface NoteTarget {
    val title: String
    val initialText: String

    /** Clearing the field deletes the note. */
    data class WorkoutNote(
        override val initialText: String,
    ) : NoteTarget {
        override val title: String = "Note for workout"
    }

    data class MovementNote(
        val workoutMovementId: Long,
        val movementName: String,
        override val initialText: String,
    ) : NoteTarget {
        override val title: String = "Note for $movementName"
    }
}
