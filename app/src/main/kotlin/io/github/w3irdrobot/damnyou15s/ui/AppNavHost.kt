package io.github.w3irdrobot.damnyou15s.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.github.w3irdrobot.damnyou15s.AppContainer
import io.github.w3irdrobot.damnyou15s.ui.home.HomeScreen
import io.github.w3irdrobot.damnyou15s.ui.home.HomeViewModel
import io.github.w3irdrobot.damnyou15s.ui.summary.StopSummaryScreen
import io.github.w3irdrobot.damnyou15s.ui.summary.StopSummaryViewModel
import io.github.w3irdrobot.damnyou15s.ui.workout.ActiveWorkoutScreen
import io.github.w3irdrobot.damnyou15s.ui.workout.ActiveWorkoutViewModel
import io.github.w3irdrobot.damnyou15s.ui.workout.MovementPickerScreen
import io.github.w3irdrobot.damnyou15s.ui.workout.MovementPickerViewModel
import kotlinx.serialization.Serializable

@Serializable
object HomeRoute

@Serializable
object ActiveWorkoutRoute

@Serializable
data class MovementPickerRoute(
    val workoutId: Long,
)

@Serializable
data class StopSummaryRoute(
    val workoutId: Long,
)

/** The movement the picker added or reopened, handed back to the active workout. */
private const val PICKED_MOVEMENT_KEY = "pickedWorkoutMovementId"

@Composable
fun AppNavHost(container: AppContainer) {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = HomeRoute) {
        composable<HomeRoute> { entry ->
            HomeScreen(
                viewModel = viewModel { HomeViewModel(container.workoutRepository, container.clock) },
                onOpenWorkout = { entry.ifResumed { navController.navigate(ActiveWorkoutRoute) } },
            )
        }
        composable<ActiveWorkoutRoute> { entry ->
            val pickedMovement = entry.savedStateHandle.getStateFlow<Long?>(PICKED_MOVEMENT_KEY, null)
            ActiveWorkoutScreen(
                viewModel = viewModel { ActiveWorkoutViewModel(container.workoutRepository, container.clock) },
                pickedMovement = pickedMovement,
                onPickedMovementHandled = { entry.savedStateHandle.remove<Long>(PICKED_MOVEMENT_KEY) },
                onBack = { entry.ifResumed { navController.popBackStack() } },
                onAddMovement = { workoutId ->
                    entry.ifResumed { navController.navigate(MovementPickerRoute(workoutId)) }
                },
                onFinished = { workoutId ->
                    entry.ifResumed {
                        navController.navigate(StopSummaryRoute(workoutId)) {
                            popUpTo<ActiveWorkoutRoute> { inclusive = true }
                        }
                    }
                },
            )
        }
        composable<MovementPickerRoute> { entry ->
            val route = entry.toRoute<MovementPickerRoute>()
            MovementPickerScreen(
                viewModel = viewModel { MovementPickerViewModel(route.workoutId, container.workoutRepository) },
                onBack = { entry.ifResumed { navController.popBackStack() } },
                onPicked = { workoutMovementId ->
                    entry.ifResumed {
                        navController.previousBackStackEntry?.savedStateHandle?.set(
                            PICKED_MOVEMENT_KEY,
                            workoutMovementId,
                        )
                        navController.popBackStack()
                    }
                },
            )
        }
        composable<StopSummaryRoute> { entry ->
            val route = entry.toRoute<StopSummaryRoute>()
            StopSummaryScreen(
                viewModel =
                    viewModel {
                        StopSummaryViewModel(
                            route.workoutId,
                            container.workoutRepository,
                            container.clock,
                        )
                    },
                onDone = { entry.ifResumed { navController.popBackStack() } },
            )
        }
    }
}

/**
 * Runs a screen's navigation only while it is the resumed one. During a screen
 * change both screens are on screen and the outgoing one still takes taps, so
 * a double tap would otherwise navigate twice: pop past Home to a blank
 * screen, or pop the workout along with the picker.
 */
private inline fun NavBackStackEntry.ifResumed(navigate: () -> Unit) {
    if (lifecycle.currentState == Lifecycle.State.RESUMED) {
        navigate()
    }
}
