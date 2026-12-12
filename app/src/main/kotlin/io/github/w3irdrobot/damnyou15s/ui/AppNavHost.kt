package io.github.w3irdrobot.damnyou15s.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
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
import io.github.w3irdrobot.damnyou15s.ui.movements.MovementDetailScreen
import io.github.w3irdrobot.damnyou15s.ui.movements.MovementDetailViewModel
import io.github.w3irdrobot.damnyou15s.ui.movements.MovementsScreen
import io.github.w3irdrobot.damnyou15s.ui.movements.MovementsViewModel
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
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

@Serializable
object HomeRoute

@Serializable
object HistoryRoute

@Serializable
object MovementsRoute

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
    /** The entry whose card menu opened the picker, to link the pick into a superset with; null for a plain add. */
    val anchorId: Long? = null,
)

@Serializable
data class StopSummaryRoute(
    val workoutId: Long,
)

@Serializable
data class WorkoutDetailRoute(
    val workoutId: Long,
)

@Serializable
data class MovementDetailRoute(
    val movementId: Long,
)

/** The movement the picker added or reopened, handed back to the active workout. */
private const val PICKED_MOVEMENT_KEY = "pickedWorkoutMovementId"

// Pushed and popped screens fade in or out in this long; switching tabs shows
// the new tab at once (D-031).
private const val SCREEN_FADE_MILLIS = 150

// The bar's height, set on the NavigationBar itself so slot and bar cannot
// drift apart; the tab() wrapper keeps this much clear above the gesture inset.
private val BOTTOM_BAR_HEIGHT = 80.dp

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
    val isOnMovements = destination?.hasRoute<MovementsRoute>() == true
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

    // The bar overlays the screen rather than sitting under it in a Column:
    // its appearing and disappearing must never resize the NavHost, or the
    // screen being left re-lays out under the fade and its content jumps
    // (D-034). The tab() wrapper keeps the bar's slot clear on the tab screens.
    // The bar fades with the screens, not before them: it appears and vanishes
    // over the same 150 ms the screens do, so no frame shows a tab screen
    // without its bar or a pushed screen with one.
    val isOnTab = isOnHome || isOnHistory || isOnMovements || isOnBody
    Box(Modifier.fillMaxSize()) {
        AppDestinations(navController, container, Modifier.fillMaxSize())
        AnimatedVisibility(
            visible = isOnTab,
            enter = fadeIn(tween(SCREEN_FADE_MILLIS)),
            exit = fadeOut(tween(SCREEN_FADE_MILLIS)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            BottomNav(
                isOnHome = isOnHome,
                isOnHistory = isOnHistory,
                isOnMovements = isOnMovements,
                isOnBody = isOnBody,
                onSelectHome = { if (isOnTab) navController.switchTab(HomeRoute) },
                onSelectHistory = { if (isOnTab) navController.switchTab(HistoryRoute) },
                onSelectMovements = { if (isOnTab) navController.switchTab(MovementsRoute) },
                onSelectBody = { if (isOnTab) navController.switchTab(BodyRoute) },
            )
        }
    }

    // A second system Back can arrive between destinations. The NavHost's
    // automatic Back would pop again before the incoming screen is resumed.
    // The swallow check happens right here, in the handler, against the clock:
    // a Compose-managed `enabled` flag would only change on the next frame,
    // and a second Back dispatched before that frame would still pop. A Back
    // dispatched while the transition that a pop (or a tap that changes
    // screens) started is the tail of that change, not a deliberate second
    // step, so it is swallowed; one dispatched after the moment ends pops.
    // Backs on Home and Backs no transition armed are unaffected. Android
    // 16+ never dispatches a Back key event, so the swallow lives here rather
    // than in a key-event filter. Screens with their own BackHandler (the
    // active workout, the stop summary) outrank this one and pop without the
    // swallow, and it is off on Home, so two fast Backs can still skip a
    // screen or leave the app.
    BackHandler(enabled = destination != null && !isOnHome) {
        if (container.tapGuard.isBackSwallowArmed()) return@BackHandler
        navController.currentBackStackEntry?.ifResumed {
            container.tapGuard.armBackSwallow()
            navController.popBackStack()
        }
    }
}

@Composable
private fun AppDestinations(
    navController: NavHostController,
    container: AppContainer,
    modifier: Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = HomeRoute,
        modifier = modifier,
        enterTransition = { screenEnter() },
        exitTransition = { screenExit() },
        popEnterTransition = { screenEnter() },
        popExitTransition = { screenExit() },
        // Every destination fills the screen, so animating their size only
        // makes the container lag behind the content.
        sizeTransform = { null },
    ) {
        tab<HomeRoute>(navController) { entry ->
            HomeScreen(
                viewModel = viewModel { HomeViewModel(container.workoutRepository, container.clock) },
                notificationPermission = container.notificationPermission,
                onOpenWorkout = { entry.ifResumed { navController.navigate(ActiveWorkoutRoute) } },
                onOpenSettings = { entry.ifResumed { navController.navigate(SettingsRoute) } },
            )
        }
        composable<SettingsRoute> { entry ->
            val files = LocalContext.current.applicationContext.contentResolver
            SettingsScreen(
                viewModel =
                    viewModel {
                        SettingsViewModel(
                            container.unitSettings,
                            container.backupRepository,
                            files,
                            container.clock,
                            container.appScope,
                        )
                    },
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
        tab<BodyRoute>(navController) {
            BodyScreen(
                viewModel =
                    viewModel {
                        BodyViewModel(
                            container.bodyWeightRepository,
                            container.unitSettings,
                            container.clock,
                            container.pendingRestores,
                        )
                    },
                zone = container.clock.zone,
            )
        }
        tab<HistoryRoute>(navController) { entry ->
            HistoryScreen(
                viewModel =
                    viewModel {
                        HistoryViewModel(
                            container.workoutRepository,
                            container.pendingRestores,
                            container.clock,
                        )
                    },
                onOpenImport = { entry.ifResumed { navController.navigate(StrengthLogRoute) } },
                onOpenWorkout = { workoutId ->
                    entry.ifResumed { navController.navigate(WorkoutDetailRoute(workoutId)) }
                },
            )
        }
        tab<MovementsRoute>(navController) { entry ->
            MovementsScreen(
                viewModel = viewModel { MovementsViewModel(container.workoutRepository, container.clock) },
                onOpenMovement = { movementId ->
                    entry.ifResumed { navController.navigate(MovementDetailRoute(movementId)) }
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
                            container.holdTimer,
                            container.pendingRestores,
                            container.clock,
                        )
                    },
                pickedMovement = pickedMovement,
                onPickedMovementHandled = { entry.savedStateHandle.set<Long?>(PICKED_MOVEMENT_KEY, null) },
                onBack = { entry.ifResumed { navController.popBackStack() } },
                onAddMovement = { workoutId ->
                    entry.ifResumed { navController.navigate(MovementPickerRoute(workoutId)) }
                },
                onAddSupersetMovement = { workoutId, anchorId ->
                    entry.ifResumed { navController.navigate(MovementPickerRoute(workoutId, anchorId)) }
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
                        MovementPickerViewModel(
                            route.workoutId,
                            route.anchorId,
                            container.workoutRepository,
                            container.clock,
                        )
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
                            container.pendingRestores,
                            container.unitSettings,
                            container.clock,
                        )
                    },
                onBack = { entry.ifResumed { navController.popBackStack() } },
            )
        }
        composable<MovementDetailRoute> { entry ->
            val route = entry.toRoute<MovementDetailRoute>()
            MovementDetailScreen(
                viewModel =
                    viewModel {
                        MovementDetailViewModel(
                            route.movementId,
                            container.workoutRepository,
                            container.pendingRestores,
                            container.unitSettings,
                            container.clock,
                        )
                    },
                zone = container.clock.zone,
                onBack = { entry.ifResumed { navController.popBackStack() } },
                onOpenWorkout = { workoutId ->
                    entry.ifResumed { navController.navigate(WorkoutDetailRoute(workoutId)) }
                },
            )
        }
    }
}

/**
 * A bottom-bar tab, which stops drawing the moment the app switches to another
 * tab. With no exit animation the tab being left would still be drawn under the
 * new one for a frame or more: NavHost runs every change, even one with no
 * animation, as a transition that only advances on the frames after it starts,
 * and keeps the old screen until it ends. The tab stays composed while it is
 * hidden, so its saved state, such as the list's scroll, is still saved.
 */
private inline fun <reified T : Any> NavGraphBuilder.tab(
    navController: NavHostController,
    crossinline content: @Composable (NavBackStackEntry) -> Unit,
) {
    composable<T> { entry ->
        val isLeaving = transition.targetState == EnterExitState.PostExit
        val isLeavingForAnotherTab = isLeaving && navController.currentDestination?.isTab() == true
        Box(
            Modifier
                .drawWithContent { if (!isLeavingForAnotherTab) drawContent() }
                .fillMaxSize()
                // The bottom bar overlays this screen, so keep its slot clear:
                // the bar covers only this padding, never content, and the
                // screen is the size it was when the bar sat in the layout.
                .navigationBarsPadding()
                // Room for the overlayed bar, whose height is pinned to this constant.
                .padding(bottom = BOTTOM_BAR_HEIGHT),
        ) {
            content(entry)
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

/** The bottom-bar tabs are read at a glance, so moving between them shows no animation. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch(): Boolean =
    initialState.destination.isTab() && targetState.destination.isTab()

private fun NavDestination.isTab(): Boolean =
    hasRoute<HomeRoute>() || hasRoute<HistoryRoute>() || hasRoute<MovementsRoute>() || hasRoute<BodyRoute>()

private fun AnimatedContentTransitionScope<NavBackStackEntry>.screenEnter(): EnterTransition =
    if (isTabSwitch()) EnterTransition.None else fadeIn(tween(SCREEN_FADE_MILLIS))

private fun AnimatedContentTransitionScope<NavBackStackEntry>.screenExit(): ExitTransition =
    if (isTabSwitch()) ExitTransition.None else fadeOut(tween(SCREEN_FADE_MILLIS))

private fun NavHostController.switchTab(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** The app's four tabs (D-022): Workout, History, Movements, Body. */
@Composable
private fun BottomNav(
    modifier: Modifier = Modifier,
    isOnHome: Boolean,
    isOnHistory: Boolean,
    isOnMovements: Boolean,
    isOnBody: Boolean,
    onSelectHome: () -> Unit,
    onSelectHistory: () -> Unit,
    onSelectMovements: () -> Unit,
    onSelectBody: () -> Unit,
) {
    NavigationBar(containerColor = Palette.surface, modifier = modifier.height(BOTTOM_BAR_HEIGHT)) {
        BottomNavItem(label = "Workout", icon = R.drawable.ic_workout, selected = isOnHome, onClick = onSelectHome)
        BottomNavItem(
            label = "History",
            icon = R.drawable.ic_history,
            selected = isOnHistory,
            onClick = onSelectHistory,
        )
        BottomNavItem(
            label = "Movements",
            icon = R.drawable.ic_movements,
            selected = isOnMovements,
            onClick = onSelectMovements,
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
