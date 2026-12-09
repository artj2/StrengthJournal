package com.strengthjournal.app.ui

import android.app.Application
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.strengthjournal.app.R
import com.strengthjournal.app.ui.screens.ExerciseHistoryScreen
import com.strengthjournal.app.ui.screens.ExercisesScreen
import com.strengthjournal.app.ui.screens.SettingsScreen
import com.strengthjournal.app.ui.screens.TrainingLogScreen
import com.strengthjournal.app.ui.screens.WorkoutDetailScreen
import com.strengthjournal.app.ui.screens.WorkoutsScreen
import com.strengthjournal.app.ui.viewmodel.ExerciseHistoryViewModel
import com.strengthjournal.app.ui.viewmodel.ExercisesViewModel
import com.strengthjournal.app.ui.viewmodel.SettingsViewModel
import com.strengthjournal.app.ui.viewmodel.TrainingLogViewModel
import com.strengthjournal.app.ui.viewmodel.WorkoutDetailViewModel
import com.strengthjournal.app.ui.viewmodel.WorkoutsViewModel

private object Routes {
    const val HOME = "home"
    const val WORKOUT_DETAIL = "workout_detail/{workoutId}"
    const val EXERCISE_HISTORY =
        "exercise_history?exerciseKey={exerciseKey}&exerciseName={exerciseName}&highlightWorkoutId={highlightWorkoutId}"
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
}

private const val NAV_TRANSITION_DURATION_MS = 260
private const val TAB_WORKOUTS = 0
private const val TAB_LOG = 1
private const val TAB_EXERCISES = 2

@Composable
fun StrengthJournalApp() {
    val navController = rememberNavController()
    val application = LocalContext.current.applicationContext as Application

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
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
                pageCount = { 3 }
            )
            val coroutineScope = rememberCoroutineScope()
            val workoutsViewModel: WorkoutsViewModel = viewModel()
            val trainingLogViewModel: TrainingLogViewModel = viewModel()
            val exercisesViewModel: ExercisesViewModel = viewModel()

            LaunchedEffect(pagerState.currentPage) {
                if (pagerState.currentPage != TAB_WORKOUTS) {
                    workoutsViewModel.closeRoutineFilterMode()
                }
                if (pagerState.currentPage != TAB_LOG) {
                    trainingLogViewModel.closeFilter()
                }
                if (pagerState.currentPage != TAB_EXERCISES) {
                    exercisesViewModel.closeMuscleFilterMode()
                }
            }

            BackHandler(enabled = pagerState.currentPage != TAB_LOG) {
                coroutineScope.launch {
                    pagerState.animateScrollToPage(
                        page = TAB_LOG,
                        animationSpec = tween(
                            durationMillis = NAV_TRANSITION_DURATION_MS,
                            easing = FastOutSlowInEasing
                        )
                    )
                }
            }

            Scaffold(
                bottomBar = {
                    CompactNavigationBar(
                        selectedTab = pagerState.targetPage,
                        onTabSelected = { tab ->
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(
                                    page = tab,
                                    animationSpec = tween(
                                        durationMillis = NAV_TRANSITION_DURATION_MS,
                                        easing = FastOutSlowInEasing
                                    )
                                )
                            }
                        }
                    )
                }
            ) { innerPadding ->
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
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
                                modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
                            )
                        }
                        else -> {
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

        composable(Routes.SETTINGS) {
            val settingsViewModel: SettingsViewModel = viewModel()
            SettingsScreen(
                viewModel = settingsViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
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
        NavTabSpec(TAB_EXERCISES, R.string.nav_exercises, Icons.Default.FitnessCenter)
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
                            contentDescription = label,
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
