package io.github.w3irdrobot.damnyou15s.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** What a set of a movement records (D-003). */
enum class MovementKind {
    WEIGHT_REPS,
    DISTANCE,
    TIME,
}

/** Whether a distance movement shows mi/km or ft/m (D-023). */
enum class DistanceScale {
    LONG,
    SHORT,
}

@Entity(indices = [Index(value = ["builtinId"], unique = true)])
data class Movement(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: MovementKind,
    /** Set only for distance movements. */
    val distanceScale: DistanceScale? = null,
    /** The bundled dataset's id; null for custom movements. */
    val builtinId: String? = null,
    val isCustom: Boolean,
)
