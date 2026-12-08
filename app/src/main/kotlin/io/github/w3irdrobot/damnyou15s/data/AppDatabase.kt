package io.github.w3irdrobot.damnyou15s.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import io.github.w3irdrobot.damnyou15s.data.backup.BackupDao

/**
 * Version 1 holds the design's whole data model (D-027), including tables
 * later slices fill. Every schema change after this needs a migration and a
 * migration test.
 */
@Database(
    entities = [Movement::class, Workout::class, WorkoutMovement::class, SetEntry::class, BodyWeight::class],
    version = 1,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun movementDao(): MovementDao

    abstract fun workoutDao(): WorkoutDao

    abstract fun bodyWeightDao(): BodyWeightDao

    abstract fun backupDao(): BackupDao

    companion object {
        internal const val FILE_NAME = "damnyou15s.db"

        fun open(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, FILE_NAME).build()
    }
}
