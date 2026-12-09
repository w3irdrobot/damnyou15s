package io.github.w3irdrobot.damnyou15s

import android.content.Context
import androidx.datastore.preferences.preferencesDataStoreFile
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.BodyWeightRepository
import io.github.w3irdrobot.damnyou15s.data.PendingRestores
import io.github.w3irdrobot.damnyou15s.data.RestTimerStore
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.backup.BackupRepository
import io.github.w3irdrobot.damnyou15s.data.readBundledMovements
import io.github.w3irdrobot.damnyou15s.data.strengthlog.StrengthLogRepository
import io.github.w3irdrobot.damnyou15s.notify.NotificationPermission
import io.github.w3irdrobot.damnyou15s.notify.RestTimerController
import io.github.w3irdrobot.damnyou15s.ui.components.TapGuard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.time.Clock

private const val SETTINGS_FILE = "settings"
private const val REST_TIMER_FILE = "rest-timer"

/** The app's shared objects, wired by hand (DESIGN: no Hilt). */
class AppContainer(
    context: Context,
) {
    private val appContext = context.applicationContext

    val clock: Clock = Clock.systemDefaultZone()

    /** Lives as long as the process; used for app-lifetime observers. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val database = AppDatabase.open(appContext)

    /** The movements pending Undo offers cover; app-wide, since an offer outlives the screen it started on. */
    val pendingRestores = PendingRestores()

    val workoutRepository =
        WorkoutRepository(database, clock, pendingRestores) { readBundledMovements(appContext.assets) }

    val notificationPermission = NotificationPermission(appContext)

    // DataStore allows one instance per file, so the container owns them.
    val unitSettings = UnitSettings.open(appContext.preferencesDataStoreFile(SETTINGS_FILE))

    val restTimerStore = RestTimerStore.open(appContext.preferencesDataStoreFile(REST_TIMER_FILE), appScope)

    val restTimer = RestTimerController(appContext, restTimerStore)

    internal val strengthLogRepository = StrengthLogRepository(database) { readBundledMovements(appContext.assets) }

    internal val backupRepository = BackupRepository(database, unitSettings, clock, pendingRestores)

    val bodyWeightRepository = BodyWeightRepository(database)

    val tapGuard = TapGuard()
}
