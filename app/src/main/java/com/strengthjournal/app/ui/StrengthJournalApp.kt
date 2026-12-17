package com.strengthjournal.app.ui

import android.app.Application
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.strengthjournal.app.R
import com.strengthjournal.app.ui.screens.ExerciseHistoryScreen
import com.strengthjournal.app.ui.screens.ExercisesScreen
import com.strengthjournal.app.ui.screens.PlanScreen
import com.strengthjournal.app.ui.screens.PlanWorkoutDetailScreen
import com.strengthjournal.app.ui.screens.SettingsScreen
import com.strengthjournal.app.ui.screens.TrainingLogScreen
import com.strengthjournal.app.ui.screens.WorkoutDetailScreen
import com.strengthjournal.app.ui.screens.WorkoutsScreen
import com.strengthjournal.app.ui.viewmodel.ExerciseHistoryViewModel
import com.strengthjournal.app.ui.viewmodel.ExercisesViewModel
import com.strengthjournal.app.ui.viewmodel.PlanViewModel
import com.strengthjournal.app.ui.viewmodel.PlanWorkoutDetailViewModel
import com.strengthjournal.app.ui.viewmodel.SettingsViewModel
import com.strengthjournal.app.ui.viewmodel.TrainingLogViewModel
import com.strengthjournal.app.ui.viewmodel.WorkoutDetailViewModel
import com.strengthjournal.app.ui.viewmodel.WorkoutsViewModel

private object Routes {
    const val HOME = "home"
    const val WORKOUT_DETAIL = "workout_detail/{workoutId}"
    const val EXERCISE_HISTORY =
        "exercise_history?exerciseKey={exerciseKey}&exerciseName={exerciseName}&highlightWorkoutId={highlightWorkoutId}"
    const val PLAN_WORKOUT_DETAIL =
        "plan_workout_detail?weekKey={weekKey}&dayDate={dayDate}&workoutIndex={workoutIndex}&isStrength={isStrength}"
    const val SETTINGS = "settings"

    fun workoutDetail(workoutId: Long) = "workout_detail/$workoutId"

    fun exerciseHistory(
        exerciseKey: String,
        exerciseName: String,
        highlightWorkoutId: Long? = null
    ): String {
        val encodedKey = Uri.encode(exerciseKey)
        val encodedName = Uri.encode(exerciseName)
        val highlight = highlightWorkoutId ?: -1L
        return "exercise_history?exerciseKey=$encodedKey&exerciseName=$encodedName&highlightWorkoutId=$highlight"
    }

    fun planWorkoutDetail(
        weekKey: String,
        dayDate: String,
        workoutIndex: Int,
        isStrength: Boolean
    ): String {
        val encodedWeek = Uri.encode(weekKey)
        val encodedDate = Uri.encode(dayDate)
        return "plan_workout_detail?weekKey=$encodedWeek&dayDate=$encodedDate&workoutIndex=$workoutIndex&isStrength=$isStrength"
    }
}

private sealed interface CompanionScreen {
    val stateKey: String

    data object Workouts : CompanionScreen {
        override val stateKey: String = "companion_workouts"
    }

    data class WorkoutDetail(val workoutId: Long) : CompanionScreen {
        override val stateKey: String = "companion_detail_$workoutId"
    }

    data class ExerciseHistory(
        val exerciseKey: String,
        val exerciseName: String,
        val highlightWorkoutId: Long?
    ) : CompanionScreen {
        override val stateKey: String = "companion_history_${exerciseKey}_${highlightWorkoutId ?: -1L}"
    }
}

private const val NAV_TRANSITION_DURATION_MS = 260
private const val TAB_WORKOUTS = 0
private const val TAB_LOG = 1
private const val TAB_EXERCISES = 2
private const val TAB_PLAN = 3

private data class DirectTabJump(
    val fromPage: Int,
    val toPage: Int
)

@Composable
fun StrengthJournalApp(
    onInitialContentReady: () -> Unit = {}
) {
    val navController = rememberNavController()
    val application = LocalContext.current.applicationContext as Application
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentBackStackEntry?.destination?.route

    if (currentRoute != null && currentRoute != Routes.HOME) {
        SideEffect {
            onInitialContentReady()
        }
    }

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        enterTransition = {
            slideInHorizontally(
                animationSpec = tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing),
                initialOffsetX = { fullWidth -> fullWidth }
            )
        },
        exitTransition = {
            slideOutHorizontally(
                animationSpec = tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing),
                targetOffsetX = { fullWidth -> -(fullWidth / 5) }
            )
        },
        popEnterTransition = {
            slideInHorizontally(
                animationSpec = tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing),
                initialOffsetX = { fullWidth -> -(fullWidth / 5) }
            )
        },
        popExitTransition = {
            slideOutHorizontally(
                animationSpec = tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing),
                targetOffsetX = { fullWidth -> fullWidth }
            )
        }
    ) {
        composable(Routes.HOME) {
            val pagerState = rememberPagerState(
                initialPage = TAB_LOG,
                pageCount = { 4 }
            )
            val coroutineScope = rememberCoroutineScope()
            val workoutsViewModel: WorkoutsViewModel = viewModel()
            val trainingLogViewModel: TrainingLogViewModel = viewModel()
            val exercisesViewModel: ExercisesViewModel = viewModel()
            val planViewModel: PlanViewModel = viewModel()

            var directJump by remember { mutableStateOf<DirectTabJump?>(null) }
            val jumpProgress = remember { Animatable(0f) }
            var tabNavJob by remember { mutableStateOf<Job?>(null) }

            val activeTab = directJump?.toPage ?: pagerState.targetPage

            LaunchedEffect(activeTab) {
                if (activeTab != TAB_WORKOUTS) {
                    workoutsViewModel.closeRoutineFilterMode()
                }
                if (activeTab != TAB_LOG) {
                    trainingLogViewModel.closeFilter()
                }
                if (activeTab != TAB_EXERCISES) {
                    exercisesViewModel.closeMuscleFilterMode()
                }
            }

            fun navigateToTab(targetTab: Int) {
                val current = directJump?.toPage ?: pagerState.currentPage
                if (targetTab == current && directJump == null) return

                tabNavJob?.cancel()
                tabNavJob = coroutineScope.launch {
                    val startPage = pagerState.currentPage
                    if (abs(targetTab - startPage) > 1) {
                        // Direct slide between Workouts (0) and Exercises (2), skipping Log (1)
                        try {
                            jumpProgress.snapTo(0f)
                            directJump = DirectTabJump(fromPage = startPage, toPage = targetTab)
                            jumpProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(
                                    durationMillis = NAV_TRANSITION_DURATION_MS,
                                    easing = FastOutSlowInEasing
                                )
                            )
                            pagerState.requestScrollToPage(targetTab)
                        } finally {
                            directJump = null
                            jumpProgress.snapTo(0f)
                        }
                    } else {
                        directJump = null
                        pagerState.animateScrollToPage(
                            page = targetTab,
                            animationSpec = tween(
                                durationMillis = NAV_TRANSITION_DURATION_MS,
                                easing = FastOutSlowInEasing
                            )
                        )
                    }
                }
            }

            BackHandler(enabled = activeTab != TAB_LOG) {
                navigateToTab(TAB_LOG)
            }

            Scaffold(
                bottomBar = {
                    CompactNavigationBar(
                        selectedTab = activeTab,
                        onTabSelected = ::navigateToTab
                    )
                }
            ) { innerPadding ->
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 3,
                    userScrollEnabled = directJump == null,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val pageModifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val jump = directJump
                            if (jump != null) {
                                val p = jumpProgress.value
                                val forward = jump.toPage > jump.fromPage
                                val delta = abs(jump.toPage - jump.fromPage).toFloat()
                                when (page) {
                                    jump.fromPage -> {
                                        translationX = if (forward) -p * size.width else p * size.width
                                    }
                                    jump.toPage -> {
                                        translationX = if (forward) {
                                            -(delta - 1f + p) * size.width
                                        } else {
                                            (delta - 1f + p) * size.width
                                        }
                                    }
                                    else -> {
                                        alpha = 0f
                                    }
                                }
                            }
                        }

                    Box(modifier = pageModifier) {
                        when (page) {
                            TAB_WORKOUTS -> {
                                WorkoutsScreen(
                                    viewModel = workoutsViewModel,
                                    onWorkoutClick = { workoutId ->
                                        navController.navigate(Routes.workoutDetail(workoutId))
                                    },
                                    onOpenSettings = {
                                        navController.navigate(Routes.SETTINGS)
                                    },
                                    modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
                                )
                            }
                            TAB_LOG -> {
                                TrainingLogScreen(
                                    viewModel = trainingLogViewModel,
                                    onOpenWorkoutDetail = { workoutId ->
                                        navController.navigate(Routes.workoutDetail(workoutId))
                                    },
                                    onOpenSettings = {
                                        navController.navigate(Routes.SETTINGS)
                                    },
                                    onContentReady = onInitialContentReady,
                                    modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
                                )
                            }
                            TAB_EXERCISES -> {
                                ExercisesScreen(
                                    viewModel = exercisesViewModel,
                                    onExerciseClick = { key, name ->
                                        navController.navigate(
                                            Routes.exerciseHistory(
                                                exerciseKey = key,
                                                exerciseName = name,
                                                highlightWorkoutId = null
                                            )
                                        )
                                    },
                                    onOpenSettings = {
                                        navController.navigate(Routes.SETTINGS)
                                    },
                                    modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
                                )
                            }
                            else -> {
                                PlanScreen(
                                    viewModel = planViewModel,
                                    onOpenWorkoutDetail = { weekKey, dayDate, workoutIndex, isStrength ->
                                        navController.navigate(
                                            Routes.planWorkoutDetail(
                                                weekKey = weekKey,
                                                dayDate = dayDate,
                                                workoutIndex = workoutIndex,
                                                isStrength = isStrength
                                            )
                                        )
                                    },
                                    onOpenSettings = {
                                        navController.navigate(Routes.SETTINGS)
                                    },
                                    modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
                                )
                            }
                        }
                    }
                }
            }
        }

        composable(
            route = Routes.WORKOUT_DETAIL,
            arguments = listOf(navArgument("workoutId") { type = NavType.LongType })
        ) { backStackEntry ->
            val workoutId = backStackEntry.arguments?.getLong("workoutId") ?: return@composable
            val detailViewModel: WorkoutDetailViewModel = viewModel(
                factory = WorkoutDetailViewModel.Factory(application, workoutId)
            )
            WorkoutDetailScreen(
                viewModel = detailViewModel,
                onNavigateBack = { navController.popBackStack() },
                onExerciseClick = { key, name, originWorkoutId ->
                    navController.navigate(
                        Routes.exerciseHistory(
                            exerciseKey = key,
                            exerciseName = name,
                            highlightWorkoutId = originWorkoutId
                        )
                    )
                }
            )
        }

        composable(
            route = Routes.EXERCISE_HISTORY,
            arguments = listOf(
                navArgument("exerciseKey") { type = NavType.StringType },
                navArgument("exerciseName") { type = NavType.StringType },
                navArgument("highlightWorkoutId") {
                    type = NavType.LongType
                    defaultValue = -1L
                }
            )
        ) { backStackEntry ->
            val exerciseKey = backStackEntry.arguments?.getString("exerciseKey").orEmpty()
            val exerciseName = backStackEntry.arguments?.getString("exerciseName").orEmpty()
            val rawHighlight = backStackEntry.arguments?.getLong("highlightWorkoutId") ?: -1L
            val highlightWorkoutId = rawHighlight.takeIf { it > 0L }

            val historyViewModel: ExerciseHistoryViewModel = viewModel(
                factory = ExerciseHistoryViewModel.Factory(
                    application = application,
                    exerciseKey = exerciseKey,
                    initialExerciseName = exerciseName,
                    highlightedWorkoutId = highlightWorkoutId
                )
            )
            ExerciseHistoryScreen(
                viewModel = historyViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Routes.PLAN_WORKOUT_DETAIL,
            arguments = listOf(
                navArgument("weekKey") { type = NavType.StringType },
                navArgument("dayDate") { type = NavType.StringType },
                navArgument("workoutIndex") { type = NavType.IntType },
                navArgument("isStrength") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val weekKey = backStackEntry.arguments?.getString("weekKey").orEmpty()
            val dayDate = backStackEntry.arguments?.getString("dayDate").orEmpty()
            val workoutIndex = backStackEntry.arguments?.getInt("workoutIndex") ?: 0
            val isStrength = backStackEntry.arguments?.getBoolean("isStrength") ?: false
            val detailViewModel: PlanWorkoutDetailViewModel = viewModel(
                factory = PlanWorkoutDetailViewModel.Factory(
                    application = application,
                    weekKey = weekKey,
                    dayDate = dayDate,
                    workoutIndex = workoutIndex
                )
            )
            if (isStrength) {
                StrengthPlanWithWorkoutsPager(
                    application = application,
                    planDetailViewModel = detailViewModel,
                    isActiveDestination = currentRoute == Routes.PLAN_WORKOUT_DETAIL,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) }
                )
            } else {
                PlanWorkoutDetailScreen(
                    viewModel = detailViewModel,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
        }

        composable(Routes.SETTINGS) {
            val settingsViewModel: SettingsViewModel = viewModel()
            SettingsScreen(
                viewModel = settingsViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}

@Composable
private fun StrengthPlanWithWorkoutsPager(
    application: Application,
    planDetailViewModel: PlanWorkoutDetailViewModel,
    isActiveDestination: Boolean,
    onNavigateBack: () -> Unit,
    onOpenSettings: () -> Unit
) {
    // Page 0 (left): fresh companion Workouts -> Workout Detail -> Exercise History stack
    // Page 1 (right, default): active Planned Strength workout
    val pagerState = rememberPagerState(initialPage = 1, pageCount = { 2 })
    val coroutineScope = rememberCoroutineScope()
    val companionWorkoutsViewModel: WorkoutsViewModel = viewModel()
    val companionWorkoutsUiState by companionWorkoutsViewModel.uiState.collectAsStateWithLifecycle()
    val companionStack = remember { mutableStateListOf<CompanionScreen>(CompanionScreen.Workouts) }
    val saveableStateHolder = rememberSaveableStateHolder()

    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage != 0) {
            companionWorkoutsViewModel.closeRoutineFilterMode()
        }
    }

    fun popCompanionStack() {
        if (companionStack.size > 1) {
            companionStack.removeAt(companionStack.lastIndex)
        }
    }

    HorizontalPager(
        state = pagerState,
        beyondViewportPageCount = 1,
        modifier = Modifier.fillMaxSize()
    ) { page ->
        if (page == 0) {
            val currentScreen = companionStack.last()
            AnimatedContent(
                targetState = currentScreen,
                transitionSpec = {
                    val forward = companionScreenDepth(targetState) >= companionScreenDepth(initialState)
                    val enter = if (forward) {
                        slideInHorizontally(
                            animationSpec = tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing),
                            initialOffsetX = { fullWidth -> fullWidth }
                        )
                    } else {
                        slideInHorizontally(
                            animationSpec = tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing),
                            initialOffsetX = { fullWidth -> -(fullWidth / 5) }
                        )
                    }
                    val exit = if (forward) {
                        slideOutHorizontally(
                            animationSpec = tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing),
                            targetOffsetX = { fullWidth -> -(fullWidth / 5) }
                        )
                    } else {
                        slideOutHorizontally(
                            animationSpec = tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing),
                            targetOffsetX = { fullWidth -> fullWidth }
                        )
                    }
                    ContentTransform(
                        targetContentEnter = enter,
                        initialContentExit = exit,
                        targetContentZIndex = companionScreenDepth(targetState).toFloat(),
                        sizeTransform = null
                    )
                },
                contentKey = { it.stateKey },
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds(),
                label = "companion_workouts_stack"
            ) { screen ->
                saveableStateHolder.SaveableStateProvider(key = screen.stateKey) {
                    when (screen) {
                        CompanionScreen.Workouts -> {
                            WorkoutsScreen(
                                viewModel = companionWorkoutsViewModel,
                                onWorkoutClick = { workoutId ->
                                    companionStack.add(CompanionScreen.WorkoutDetail(workoutId))
                                },
                                onOpenSettings = onOpenSettings,
                                contentWindowInsets = ScaffoldDefaults.contentWindowInsets
                            )
                        }
                        is CompanionScreen.WorkoutDetail -> {
                            val detailViewModel: WorkoutDetailViewModel = viewModel(
                                key = screen.stateKey,
                                factory = WorkoutDetailViewModel.Factory(application, screen.workoutId)
                            )
                            WorkoutDetailScreen(
                                viewModel = detailViewModel,
                                onNavigateBack = ::popCompanionStack,
                                onExerciseClick = { key, name, originWorkoutId ->
                                    companionStack.add(
                                        CompanionScreen.ExerciseHistory(
                                            exerciseKey = key,
                                            exerciseName = name,
                                            highlightWorkoutId = originWorkoutId
                                        )
                                    )
                                }
                            )
                        }
                        is CompanionScreen.ExerciseHistory -> {
                            val historyViewModel: ExerciseHistoryViewModel = viewModel(
                                key = screen.stateKey,
                                factory = ExerciseHistoryViewModel.Factory(
                                    application = application,
                                    exerciseKey = screen.exerciseKey,
                                    initialExerciseName = screen.exerciseName,
                                    highlightedWorkoutId = screen.highlightWorkoutId
                                )
                            )
                            ExerciseHistoryScreen(
                                viewModel = historyViewModel,
                                onNavigateBack = ::popCompanionStack
                            )
                        }
                    }
                }
            }
        } else {
            PlanWorkoutDetailScreen(
                viewModel = planDetailViewModel,
                onNavigateBack = onNavigateBack
            )
        }
    }

    // Only intercept Back on Page 0 (companion Workouts stack); on Page 1 let NavHost's
    // native PredictiveBackHandler pop straight back to the Plan tab in a single swipe.
    BackHandler(enabled = isActiveDestination && pagerState.currentPage == 0) {
        when {
            companionStack.lastOrNull() == CompanionScreen.Workouts &&
                companionWorkoutsUiState.isRoutineFilterMode -> {
                companionWorkoutsViewModel.closeRoutineFilterMode()
            }
            companionStack.size > 1 -> {
                popCompanionStack()
            }
            else -> {
                coroutineScope.launch {
                    pagerState.animateScrollToPage(1)
                }
            }
        }
    }
}

private fun companionScreenDepth(screen: CompanionScreen): Int = when (screen) {
    CompanionScreen.Workouts -> 0
    is CompanionScreen.WorkoutDetail -> 1
    is CompanionScreen.ExerciseHistory -> 2
}

private data class NavTabSpec(
    val index: Int,
    val labelRes: Int,
    val icon: ImageVector
)

@Composable
private fun CompactNavigationBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit
) {
    val tabs = listOf(
        NavTabSpec(TAB_WORKOUTS, R.string.nav_workouts, Icons.Default.History),
        NavTabSpec(TAB_LOG, R.string.nav_log, Icons.Default.CalendarMonth),
        NavTabSpec(TAB_EXERCISES, R.string.nav_exercises, Icons.Default.FitnessCenter),
        NavTabSpec(TAB_PLAN, R.string.nav_plan, Icons.AutoMirrored.Filled.EventNote)
    )

    Surface(
        color = NavigationBarDefaults.containerColor,
        tonalElevation = NavigationBarDefaults.Elevation
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(NavigationBarDefaults.windowInsets)
                .height(60.dp)
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val selected = selectedTab == tab.index
                val label = stringResource(tab.labelRes)
                val iconTint = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                val labelColor = if (selected) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(60.dp)
                        .selectable(
                            selected = selected,
                            onClick = { onTabSelected(tab.index) },
                            role = Role.Tab
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(64.dp)
                            .height(32.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (selected) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    Color.Transparent
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = labelColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
