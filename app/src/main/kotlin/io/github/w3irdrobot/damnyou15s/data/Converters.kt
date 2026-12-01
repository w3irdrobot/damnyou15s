package io.github.w3irdrobot.damnyou15s.data

import androidx.room.TypeConverter
import java.time.Instant

/** Timestamps are stored as epoch milliseconds. */
class Converters {
    @TypeConverter
    fun instantToMillis(instant: Instant?): Long? = instant?.toEpochMilli()

    @TypeConverter
    fun millisToInstant(millis: Long?): Instant? = millis?.let(Instant::ofEpochMilli)
}
