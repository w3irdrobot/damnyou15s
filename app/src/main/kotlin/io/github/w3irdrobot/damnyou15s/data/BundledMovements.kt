package io.github.w3irdrobot.damnyou15s.data

import android.content.res.AssetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

internal suspend fun readBundledMovements(assets: AssetManager): List<Movement> =
    withContext(Dispatchers.IO) {
        val json = JSONArray(assets.open("movements.json").bufferedReader().use { it.readText() })
        List(json.length()) { index ->
            val exercise = json.getJSONObject(index)
            val scaleName = exercise.optString("distanceScale")
            Movement(
                name = exercise.getString("name"),
                kind = MovementKind.valueOf(exercise.getString("kind")),
                distanceScale = scaleName.takeIf { it.isNotEmpty() }?.let(DistanceScale::valueOf),
                builtinId = exercise.getString("id"),
                isCustom = false,
            )
        }
    }
