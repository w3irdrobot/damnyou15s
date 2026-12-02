package io.github.w3irdrobot.damnyou15s

import android.content.Context
import androidx.datastore.preferences.preferencesDataStoreFile
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.BodyWeightRepository
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.readBundledMovements
import io.github.w3irdrobot.damnyou15s.notify.NotificationPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.time.Clock

private const val SETTINGS_FILE = "settings"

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

    // DataStore allows one instance per file, so the container owns it.
    val unitSettings = UnitSettings.open(context.preferencesDataStoreFile(SETTINGS_FILE))

    val bodyWeightRepository = BodyWeightRepository(database)
}
