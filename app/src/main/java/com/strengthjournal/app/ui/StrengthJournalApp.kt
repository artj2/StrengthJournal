package com.strengthjournal.app.ui

import android.app.Application
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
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
            var selectedTab by rememberSaveable { mutableIntStateOf(TAB_LOG) }

            BackHandler(enabled = selectedTab != TAB_LOG) {
                selectedTab = TAB_LOG
            }

            Scaffold(
                bottomBar = {
                    NavigationBar {
                        NavigationBarItem(
                            selected = selectedTab == TAB_WORKOUTS,
                            onClick = { selectedTab = TAB_WORKOUTS },
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = stringResource(R.string.nav_workouts)
                                )
                            },
                            label = { Text(text = stringResource(R.string.nav_workouts)) }
                        )
                        NavigationBarItem(
                            selected = selectedTab == TAB_LOG,
                            onClick = { selectedTab = TAB_LOG },
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = stringResource(R.string.nav_log)
                                )
                            },
                            label = { Text(text = stringResource(R.string.nav_log)) }
                        )
                        NavigationBarItem(
                            selected = selectedTab == TAB_EXERCISES,
                            onClick = { selectedTab = TAB_EXERCISES },
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.FitnessCenter,
                                    contentDescription = stringResource(R.string.nav_exercises)
                                )
                            },
                            label = { Text(text = stringResource(R.string.nav_exercises)) }
                        )
                    }
                }
            ) { innerPadding ->
                val workoutsViewModel: WorkoutsViewModel = viewModel()
                val trainingLogViewModel: TrainingLogViewModel = viewModel()
                val exercisesViewModel: ExercisesViewModel = viewModel()

                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        val animSpec = tween<IntOffset>(
                            durationMillis = NAV_TRANSITION_DURATION_MS,
                            easing = FastOutSlowInEasing
                        )
                        if (targetState > initialState) {
                            slideInHorizontally(animSpec) { width -> width } togetherWith
                                slideOutHorizontally(animSpec) { width -> -width }
                        } else {
                            slideInHorizontally(animSpec) { width -> -width } togetherWith
                                slideOutHorizontally(animSpec) { width -> width }
                        }
                    },
                    label = "home_tab_transition"
                ) { tab ->
                    when (tab) {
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
