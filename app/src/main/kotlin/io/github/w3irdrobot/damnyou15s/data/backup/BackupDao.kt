package io.github.w3irdrobot.damnyou15s.data.backup

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import io.github.w3irdrobot.damnyou15s.data.BodyWeight
import io.github.w3irdrobot.damnyou15s.data.Movement
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.data.Workout
import io.github.w3irdrobot.damnyou15s.data.WorkoutMovement

/**
 * Whole-table reads and writes for export and restore. Nothing else in the app
 * goes through here; the screens keep using their own DAOs.
 */
@Dao
interface BackupDao {
    @Query("SELECT * FROM Movement ORDER BY id")
    suspend fun movements(): List<Movement>

    @Query("SELECT * FROM Workout ORDER BY id")
    suspend fun workouts(): List<Workout>

    @Query("SELECT * FROM WorkoutMovement ORDER BY id")
    suspend fun workoutMovements(): List<WorkoutMovement>

    @Query("SELECT * FROM SetEntry ORDER BY id")
    suspend fun sets(): List<SetEntry>

    @Query("SELECT * FROM BodyWeight ORDER BY id")
    suspend fun bodyWeights(): List<BodyWeight>

    @Insert
    suspend fun insertMovements(rows: List<Movement>)

    @Insert
    suspend fun insertWorkouts(rows: List<Workout>)

    @Insert
    suspend fun insertWorkoutMovements(rows: List<WorkoutMovement>)

    @Insert
    suspend fun insertSets(rows: List<SetEntry>)

    @Insert
    suspend fun insertBodyWeights(rows: List<BodyWeight>)

    @Query("DELETE FROM SetEntry")
    suspend fun deleteSets()

    @Query("DELETE FROM WorkoutMovement")
    suspend fun deleteWorkoutMovements()

    @Query("DELETE FROM Workout")
    suspend fun deleteWorkouts()

    @Query("DELETE FROM BodyWeight")
    suspend fun deleteBodyWeights()

    @Query("DELETE FROM Movement")
    suspend fun deleteMovements()
}
