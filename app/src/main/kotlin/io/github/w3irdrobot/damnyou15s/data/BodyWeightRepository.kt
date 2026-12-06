package io.github.w3irdrobot.damnyou15s.data

import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** Body weight entries, oldest first. The chart plots them in this order. */
class BodyWeightRepository(
    private val database: AppDatabase,
) {
    val entries: Flow<List<BodyWeight>> = database.bodyWeightDao().observeAll()

    suspend fun add(
        weightGrams: Int,
        measuredAt: Instant,
    ): Long = database.bodyWeightDao().insert(BodyWeight(measuredAt = measuredAt, weightGrams = weightGrams))

    suspend fun update(
        id: Long,
        weightGrams: Int,
        measuredAt: Instant,
    ) {
        database.bodyWeightDao().update(BodyWeight(id = id, measuredAt = measuredAt, weightGrams = weightGrams))
    }

    suspend fun delete(id: Long) {
        database.bodyWeightDao().delete(id)
    }

    /** Puts an entry deleted with [delete] back as it was, its id included. */
    suspend fun restore(entry: BodyWeight) {
        database.bodyWeightDao().insert(entry)
    }
}
