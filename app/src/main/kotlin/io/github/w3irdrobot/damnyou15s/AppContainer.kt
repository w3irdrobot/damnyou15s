package io.github.w3irdrobot.damnyou15s

import android.content.Context
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.readBundledMovements
import java.time.Clock

/** The app's shared objects, wired by hand (DESIGN: no Hilt). */
class AppContainer(
    context: Context,
) {
    val clock: Clock = Clock.systemDefaultZone()

    private val database = AppDatabase.open(context)

    val workoutRepository = WorkoutRepository(database, clock) { readBundledMovements(context.assets) }
}
