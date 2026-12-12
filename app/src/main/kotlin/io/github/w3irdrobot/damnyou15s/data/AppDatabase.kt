package io.github.w3irdrobot.damnyou15s.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.w3irdrobot.damnyou15s.data.backup.BackupDao

/**
 * Version 1 holds the design's whole data model (D-027). Version 2 adds
 * [SetEntry.type] and [WorkoutMovement.supersetGroup] (D-037). Every schema
 * change after version 1 needs a migration and a migration test.
 */
@Database(
    entities = [Movement::class, Workout::class, WorkoutMovement::class, SetEntry::class, BodyWeight::class],
    version = 2,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun movementDao(): MovementDao

    abstract fun workoutDao(): WorkoutDao

    abstract fun bodyWeightDao(): BodyWeightDao

    abstract fun backupDao(): BackupDao

    companion object {
        internal const val FILE_NAME = "damnyou15s.db"

        internal val MIGRATION_1_2 =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `SetEntry` ADD COLUMN `type` TEXT NOT NULL DEFAULT 'NORMAL'")
                    db.execSQL("ALTER TABLE `WorkoutMovement` ADD COLUMN `supersetGroup` INTEGER")
                }
            }

        fun open(context: Context): AppDatabase =
            Room
                .databaseBuilder(context, AppDatabase::class.java, FILE_NAME)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
