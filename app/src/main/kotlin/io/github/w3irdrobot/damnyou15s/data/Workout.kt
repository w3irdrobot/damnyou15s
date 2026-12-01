package io.github.w3irdrobot.damnyou15s.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

/** A workout with no end time is the active one; there is at most one. */
@Entity(indices = [Index("startedAt"), Index("endedAt")])
data class Workout(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Instant,
    val endedAt: Instant? = null,
    val note: String? = null,
)
