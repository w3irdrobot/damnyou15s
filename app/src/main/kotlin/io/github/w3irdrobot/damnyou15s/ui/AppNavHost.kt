package io.github.w3irdrobot.damnyou15s.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.github.w3irdrobot.damnyou15s.AppContainer
import io.github.w3irdrobot.damnyou15s.BuildConfig
import io.github.w3irdrobot.damnyou15s.R
import io.github.w3irdrobot.damnyou15s.ui.body.BodyScreen
import io.github.w3irdrobot.damnyou15s.ui.body.BodyViewModel
import io.github.w3irdrobot.damnyou15s.ui.history.HistoryScreen
import io.github.w3irdrobot.damnyou15s.ui.history.HistoryViewModel
import io.github.w3irdrobot.damnyou15s.ui.history.WorkoutDetailScreen
import io.github.w3irdrobot.damnyou15s.ui.history.WorkoutDetailViewModel
import io.github.w3irdrobot.damnyou15s.ui.home.HomeScreen
import io.github.w3irdrobot.damnyou15s.ui.home.HomeViewModel
import io.github.w3irdrobot.damnyou15s.ui.settings.SettingsScreen
import io.github.w3irdrobot.damnyou15s.ui.settings.SettingsViewModel
import io.github.w3irdrobot.damnyou15s.ui.strengthlog.StrengthLogScreen
import io.github.w3irdrobot.damnyou15s.ui.strengthlog.StrengthLogViewModel
import io.github.w3irdrobot.damnyou15s.ui.summary.StopSummaryScreen
import io.github.w3irdrobot.damnyou15s.ui.summary.StopSummaryViewModel
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.workout.ActiveWorkoutScreen
import io.github.w3irdrobot.damnyou15s.ui.workout.ActiveWorkoutViewModel
import io.github.w3irdrobot.damnyou15s.ui.workout.MovementPickerScreen
import io.github.w3irdrobot.damnyou15s.ui.workout.MovementPickerViewModel
import kotlinx.serialization.Serializable

@Serializable
object HomeRoute

@Serializable
object HistoryRoute

@Serializable
object BodyRoute

@Serializable
object ActiveWorkoutRoute

@Serializable
object SettingsRoute

@Serializable
object StrengthLogRoute

@Serializable
data class MovementPickerRoute(
    val workoutId: Long,
)

@Serializable
data class StopSummaryRoute(
    val workoutId: Long,
)

@Serializable
data class WorkoutDetailRoute(
    val workoutId: Long,
)

/** The movement the picker added or reopened, handed back to the active workout. */
private const val PICKED_MOVEMENT_KEY = "pickedWorkoutMovementId"

@Composable
fun AppNavHost(
    container: AppContainer,
    openWorkout: Boolean = false,
    onOpenWorkoutHandled: () -> Unit = {},
) {
    val navController = rememberNavController()
    val currentEntry by navController.currentBackStackEntryAsState()
    val destination = currentEntry?.destination
    val isOnHome = destination?.hasRoute<HomeRoute>() == true
    val isOnHistory = destination?.hasRoute<HistoryRoute>() == true
    val isOnBody = destination?.hasRoute<BodyRoute>() == true

    // While a screen transition runs, the incoming screen and the one it
    // replaces are both visible; the app's double-tap rule ignores taps until
    // only one is left.
    LaunchedEffect(navController) {
        navController.visibleEntries.collect { entries -> container.tapGuard.screenSettling(entries.size > 1) }
    }

    // Set when the ongoing notification is tapped: bring the running workout
    // to the top. If it is already in the stack (e.g. under the add-movement
    // picker), pop back to it instead of stacking a second copy — otherwise
    // the picker stays under the workout and Done can reopen it for a
    // finished workout. Returns false only when the workout is not in the
    // stack at all, which is when it needs to be created.
    LaunchedEffect(openWorkout) {
        if (openWorkout) {
            val alreadyInStack = navController.popBackStack(ActiveWorkoutRoute, inclusive = false)
            if (!alreadyInStack) {
                navController.navigate(ActiveWorkoutRoute) { launchSingleTop = true }
            }
            onOpenWorkoutHandled()
        }
    }

    Column(Modifier.fillMaxSize()) {
        AppDestinations(navController, container, Modifier.weight(1f))
        if (isOnHome || isOnHistory || isOnBody) {
            BottomNav(
                isOnHome = isOnHome,
                isOnHistory = isOnHistory,
                isOnBody = isOnBody,
                onSelectHome = { navController.switchTab(HomeRoute) },
                onSelectHistory = { navController.switchTab(HistoryRoute) },
                onSelectBody = { navController.switchTab(BodyRoute) },
            )
        }
    }

    // A second system Back can arrive between destinations. The NavHost's
    // automatic Back would pop again before the incoming screen is resumed.
    BackHandler(enabled = destination != null && !isOnHome) {
        navController.currentBackStackEntry?.ifResumed { navController.popBackStack() }
    }
}

@Composable
private fun AppDestinations(
    navController: NavHostController,
    container: AppContainer,
    modifier: Modifier,
) {
    NavHost(navController = navController, startDestination = HomeRoute, modifier = modifier) {
        composable<HomeRoute> { entry ->
            HomeScreen(
                viewModel = viewModel { HomeViewModel(container.workoutRepository, container.clock) },
                notificationPermission = container.notificationPermission,
                onOpenWorkout = { entry.ifResumed { navController.navigate(ActiveWorkoutRoute) } },
                onOpenSettings = { entry.ifResumed { navController.navigate(SettingsRoute) } },
            )
        }
        composable<SettingsRoute> { entry ->
            SettingsScreen(
                viewModel = viewModel { SettingsViewModel(container.unitSettings, container.appScope) },
                version = BuildConfig.VERSION_NAME,
                onOpenImport = { entry.ifResumed { navController.navigate(StrengthLogRoute) } },
                onBack = { entry.ifResumed { navController.popBackStack() } },
            )
        }
        composable<StrengthLogRoute> { entry ->
            val files = LocalContext.current.applicationContext.contentResolver
            StrengthLogScreen(
                viewModel =
                    viewModel {
                        StrengthLogViewModel(
                            container.strengthLogRepository,
                            container.unitSettings,
                            files,
                        )
                    },
                onBack = { entry.ifResumed { navController.popBackStack() } },
            )
        }
        composable<BodyRoute> {
            BodyScreen(
                viewModel =
                    viewModel {
                        BodyViewModel(
                            container.bodyWeightRepository,
                            container.unitSettings,
                            container.clock,
                        )
                    },
                zone = container.clock.zone,
            )
        }
        composable<HistoryRoute> { entry ->
            HistoryScreen(
                viewModel = viewModel { HistoryViewModel(container.workoutRepository, container.clock) },
                onOpenImport = { entry.ifResumed { navController.navigate(StrengthLogRoute) } },
                onOpenWorkout = { workoutId ->
                    entry.ifResumed { navController.navigate(WorkoutDetailRoute(workoutId)) }
                },
            )
        }
        composable<ActiveWorkoutRoute> { entry ->
            val pickedMovement = entry.savedStateHandle.getStateFlow<Long?>(PICKED_MOVEMENT_KEY, null)
            ActiveWorkoutScreen(
                viewModel =
                    viewModel {
                        ActiveWorkoutViewModel(
                            container.workoutRepository,
                            container.unitSettings,
                            container.restTimer,
                            container.clock,
                        )
                    },
                pickedMovement = pickedMovement,
                onPickedMovementHandled = { entry.savedStateHandle.set<Long?>(PICKED_MOVEMENT_KEY, null) },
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
                viewModel =
                    viewModel {
                        MovementPickerViewModel(route.workoutId, container.workoutRepository, container.clock)
                    },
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
                            container.unitSettings,
                            container.clock,
                        )
                    },
                onDone = { entry.ifResumed { navController.popBackStack() } },
            )
        }
        composable<WorkoutDetailRoute> { entry ->
            val route = entry.toRoute<WorkoutDetailRoute>()
            WorkoutDetailScreen(
                viewModel =
                    viewModel {
                        WorkoutDetailViewModel(
                            route.workoutId,
                            container.workoutRepository,
                            container.unitSettings,
                            container.clock,
                        )
                    },
                onBack = { entry.ifResumed { navController.popBackStack() } },
            )
        }
    }
}

/**
 * Runs a screen action only while it is resumed. During a screen
 * change both screens are on screen and the outgoing one still takes taps, so
 * a double tap would otherwise navigate twice: pop past Home to a blank
 * screen, or pop the workout along with the picker.
 */
internal inline fun LifecycleOwner.ifResumed(action: () -> Unit) {
    if (lifecycle.currentState == Lifecycle.State.RESUMED) {
        action()
    }
}

private fun NavHostController.switchTab(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Workout, History, and Body; slice 008 inserts Movements before Body. */
@Composable
private fun BottomNav(
    isOnHome: Boolean,
    isOnHistory: Boolean,
    isOnBody: Boolean,
    onSelectHome: () -> Unit,
    onSelectHistory: () -> Unit,
    onSelectBody: () -> Unit,
) {
    NavigationBar(containerColor = Palette.surface) {
        BottomNavItem(label = "Workout", icon = R.drawable.ic_workout, selected = isOnHome, onClick = onSelectHome)
        BottomNavItem(
            label = "History",
            icon = R.drawable.ic_history,
            selected = isOnHistory,
            onClick = onSelectHistory,
        )
        BottomNavItem(label = "Body", icon = R.drawable.ic_body, selected = isOnBody, onClick = onSelectBody)
    }
}

@Composable
private fun RowScope.BottomNavItem(
    label: String,
    @DrawableRes icon: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(painterResource(icon), contentDescription = null) },
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        colors =
            NavigationBarItemDefaults.colors(
                selectedIconColor = Palette.ink,
                selectedTextColor = Palette.ink,
                indicatorColor = Palette.surfaceHighest,
                unselectedIconColor = Palette.inkMuted,
                unselectedTextColor = Palette.inkMuted,
            ),
    )
}
