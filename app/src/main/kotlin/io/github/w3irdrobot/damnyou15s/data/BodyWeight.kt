package io.github.w3irdrobot.damnyou15s.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

@Entity(indices = [Index("measuredAt")])
data class BodyWeight(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val measuredAt: Instant,
    val weightGrams: Int,
)
