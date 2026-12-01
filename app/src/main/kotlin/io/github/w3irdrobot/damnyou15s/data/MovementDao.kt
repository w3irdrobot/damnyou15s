package io.github.w3irdrobot.damnyou15s.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface MovementDao {
    @Query("SELECT * FROM Movement WHERE name = :name LIMIT 1")
    suspend fun findByName(name: String): Movement?

    @Insert
    suspend fun insert(movement: Movement): Long
}
