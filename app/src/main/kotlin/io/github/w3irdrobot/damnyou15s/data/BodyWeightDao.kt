package io.github.w3irdrobot.damnyou15s.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BodyWeightDao {
    /** Oldest first, so the chart can plot left to right; ties keep insertion order. */
    @Query("SELECT * FROM BodyWeight ORDER BY measuredAt ASC, id ASC")
    fun observeAll(): Flow<List<BodyWeight>>

    @Insert
    suspend fun insert(entry: BodyWeight): Long

    @Update
    suspend fun update(entry: BodyWeight)

    @Query("DELETE FROM BodyWeight WHERE id = :id")
    suspend fun delete(id: Long)
}
