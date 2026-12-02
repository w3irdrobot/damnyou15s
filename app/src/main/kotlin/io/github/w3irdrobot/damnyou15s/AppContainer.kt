package io.github.w3irdrobot.damnyou15s

import android.content.Context
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.readBundledMovements
import io.github.w3irdrobot.damnyou15s.notify.NotificationPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.time.Clock

/** The app's shared objects, wired by hand (DESIGN: no Hilt). */
class AppContainer(
    context: Context,
) {
    val clock: Clock = Clock.systemDefaultZone()

    /** Lives as long as the process; used for app-lifetime observers. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val database = AppDatabase.open(context)

    val workoutRepository = WorkoutRepository(database, clock) { readBundledMovements(context.assets) }

    val notificationPermission = NotificationPermission(context)
}
