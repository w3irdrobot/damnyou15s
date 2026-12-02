package io.github.w3irdrobot.damnyou15s

import android.app.Application
import io.github.w3irdrobot.damnyou15s.notify.WorkoutService
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class DamnYouApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Bring the notification service up whenever a workout is open,
        // including after process death. The service removes the notification
        // itself when the workout ends.
        container.appScope.launch {
            container.workoutRepository.activeWorkout
                .map { it?.id }
                .distinctUntilChanged()
                .collect { activeId ->
                    if (activeId != null) {
                        WorkoutService.requestStart(this@DamnYouApplication)
                    }
                }
        }
    }
}
