package com.strengthjournal.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.strengthjournal.app.R
import com.strengthjournal.app.domain.model.WorkoutSummary
import com.strengthjournal.app.ui.components.ApiKeyExpiryBanner
import com.strengthjournal.app.ui.util.Formatters
import com.strengthjournal.app.ui.viewmodel.RoutineOption
import com.strengthjournal.app.ui.viewmodel.WorkoutsUiState
import com.strengthjournal.app.ui.viewmodel.WorkoutsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutsScreen(
    viewModel: WorkoutsViewModel,
    onWorkoutClick: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    contentWindowInsets: WindowInsets = WindowInsets(0, 0, 0, 0)
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = LocalHapticFeedback.current
    val pullToRefreshState = rememberPullToRefreshState()

    BackHandler(enabled = uiState.isRoutineFilterMode) {
        viewModel.closeRoutineFilterMode()
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = contentWindowInsets,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.app_name)) },
                actions = {
                    IconButton(
                        onClick = {
                            if (!uiState.isLoading) {
                                viewModel.synchronise()
                            }
                        },
                        enabled = !uiState.isSyncing
                    ) {
                        if (uiState.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = stringResource(R.string.cd_sync)
                            )
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = stringResource(R.string.cd_settings)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
            ) {
                if (!uiState.isLoading) {
                    ApiKeyExpiryBanner(
                        expiryState = uiState.apiKeyExpiryState,
                        onClick = onOpenSettings,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                if (uiState.totalWorkoutCount > 0) {
                    WorkoutsSearchAndFilterBar(
                        uiState = uiState,
                        onSearchQueryChange = viewModel::onSearchQueryChange,
                        onRoutineFilterQueryChange = viewModel::onRoutineFilterQueryChange,
                        onToggleFilterMode = viewModel::toggleRoutineFilterMode,
                        onOpenFilterMode = viewModel::openRoutineFilterMode,
                        onCloseFilterMode = viewModel::closeRoutineFilterMode,
                        onToggleRoutineSelection = viewModel::toggleRoutineSelection,
                        onClearRoutineSelection = viewModel::clearRoutineSelection,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pullToRefresh(
                            isRefreshing = false,
                            state = pullToRefreshState,
                            enabled = !uiState.isSyncing && !uiState.isLoading,
                            onRefresh = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.synchronise()
                            }
                        )
                ) {
                    when {
                        uiState.isLoading -> Unit
                        uiState.totalWorkoutCount == 0 && !uiState.hasApiKey -> {
                            EmptyWorkoutsState(
                                title = stringResource(R.string.empty_no_api_key_title),
                                body = stringResource(R.string.empty_no_api_key_body),
                                actionLabel = stringResource(R.string.action_open_settings),
                                onAction = onOpenSettings
                            )
                        }
                        uiState.totalWorkoutCount == 0 -> {
                            EmptyWorkoutsState(
                                title = stringResource(R.string.empty_no_workouts_title),
                                body = stringResource(R.string.empty_no_workouts_body),
                                actionLabel = stringResource(R.string.action_synchronise),
                                onAction = { viewModel.synchronise() },
                                actionEnabled = !uiState.isSyncing
                            )
                        }
                        uiState.workouts.isEmpty() -> {
                            EmptyWorkoutsState(
                                title = stringResource(R.string.empty_no_matching_workouts_title),
                                body = stringResource(R.string.empty_no_matching_workouts_body),
                                actionLabel = stringResource(R.string.action_clear_filters),
                                onAction = { viewModel.clearFilters() },
                                outlinedAction = true
                            )
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 6.dp,
                                    bottom = 20.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(
                                    items = uiState.workouts,
                                    key = { it.workoutId }
                                ) { workout ->
                                    WorkoutSummaryCard(
                                        workout = workout,
                                        onClick = { onWorkoutClick(workout.workoutId) }
                                    )
                                }
                            }
                        }
                    }

                    PullToRefreshDefaults.Indicator(
                        state = pullToRefreshState,
                        isRefreshing = false,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkoutsSearchAndFilterBar(
    uiState: WorkoutsUiState,
    onSearchQueryChange: (String) -> Unit,
    onRoutineFilterQueryChange: (String) -> Unit,
    onToggleFilterMode: () -> Unit,
    onOpenFilterMode: () -> Unit,
    onCloseFilterMode: () -> Unit,
    onToggleRoutineSelection: (String) -> Unit,
    onClearRoutineSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasSelectedRoutines = uiState.selectedRoutines.isNotEmpty()

    Column(modifier = modifier.fillMaxWidth()) {
        if (!uiState.isRoutineFilterMode && hasSelectedRoutines) {
            // Locked active-filter summary bar (Option B): tap bar or filter icon to adjust, X to clear
            val summaryText = if (uiState.selectedRoutines.size == 1) {
                uiState.selectedRoutines.first()
            } else {
                pluralStringResource(
                    R.plurals.filtered_workout_types_count,
                    uiState.selectedRoutines.size,
                    uiState.selectedRoutines.size
                )
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenFilterMode),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.FilterList,
                        contentDescription = stringResource(R.string.cd_filter_workout_types),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onClearRoutineSelection) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_clear_filter)
                        )
                    }
                    IconButton(onClick = onOpenFilterMode) {
                        Icon(
                            imageVector = Icons.Default.FilterList,
                            contentDescription = stringResource(R.string.cd_filter_workout_types),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        } else {
            val fieldValue = if (uiState.isRoutineFilterMode) {
                uiState.routineFilterQuery
            } else {
                uiState.searchQuery
            }
            val onValueChange = if (uiState.isRoutineFilterMode) {
                onRoutineFilterQueryChange
            } else {
                onSearchQueryChange
            }
            val placeholderRes = if (uiState.isRoutineFilterMode) {
                R.string.search_workout_types_placeholder
            } else {
                R.string.search_workouts_placeholder
            }

            OutlinedTextField(
                value = fieldValue,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(text = stringResource(placeholderRes)) },
                leadingIcon = {
                    Icon(
                        imageVector = if (uiState.isRoutineFilterMode) {
                            Icons.Default.FilterList
                        } else {
                            Icons.Default.Search
                        },
                        contentDescription = stringResource(
                            if (uiState.isRoutineFilterMode) {
                                R.string.cd_filter_workout_types
                            } else {
                                R.string.cd_search
                            }
                        ),
                        tint = if (uiState.isRoutineFilterMode) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (fieldValue.isNotEmpty()) {
                            IconButton(onClick = { onValueChange("") }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.cd_clear_search)
                                )
                            }
                        }
                        IconButton(onClick = onToggleFilterMode) {
                            Icon(
                                imageVector = Icons.Default.FilterList,
                                contentDescription = stringResource(R.string.cd_filter_workout_types),
                                tint = if (uiState.isRoutineFilterMode || hasSelectedRoutines) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )
        }

        AnimatedVisibility(visible = uiState.isRoutineFilterMode) {
            RoutineFilterDropdown(
                options = uiState.filteredRoutineOptions,
                selectedRoutines = uiState.selectedRoutines,
                onToggleRoutine = onToggleRoutineSelection,
                onClearAll = onClearRoutineSelection,
                onDone = onCloseFilterMode,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun RoutineFilterDropdown(
    options: List<RoutineOption>,
    selectedRoutines: Set<String>,
    onToggleRoutine: (String) -> Unit,
    onClearAll: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (options.isEmpty()) {
                Text(
                    text = stringResource(R.string.empty_no_matching_workout_types),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    textAlign = TextAlign.Center
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                ) {
                    items(options, key = { it.name }) { option ->
                        val isSelected = option.name in selectedRoutines
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleRoutine(option.name) }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { onToggleRoutine(option.name) }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = option.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = pluralStringResource(
                                    R.plurals.routine_workout_count,
                                    option.workoutCount,
                                    option.workoutCount
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectedRoutines.isNotEmpty()) {
                    TextButton(onClick = onClearAll) {
                        Text(text = stringResource(R.string.action_clear))
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                TextButton(onClick = onDone) {
                    Text(text = stringResource(R.string.action_done))
                }
            }
        }
    }
}

@Composable
private fun WorkoutSummaryCard(
    workout: WorkoutSummary,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val durationLabel = Formatters.formatWorkoutDuration(context, workout.durationSeconds)

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Formatters.formatWorkoutDate(workout.startTimeEpochMs),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (workout.hasNote) {
                        Icon(
                            imageVector = Icons.Default.EditNote,
                            contentDescription = stringResource(R.string.cd_workout_note),
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (durationLabel != null) {
                        Text(
                            text = durationLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = workout.routineName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(6.dp))

            if (workout.exerciseNames.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.workout_no_exercises_resync_hint),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                val dotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                val exercisesText = remember(workout.exerciseNames, dotColor) {
                    buildAnnotatedString {
                        workout.exerciseNames.forEachIndexed { index, exerciseName ->
                            if (index > 0) {
                                withStyle(
                                    SpanStyle(
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = dotColor
                                    )
                                ) {
                                    append(" \u2022 ")
                                }
                            }
                            append(exerciseName)
                        }
                    }
                }
                Text(
                    text = exercisesText,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EmptyWorkoutsState(
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
    actionEnabled: Boolean = true,
    outlinedAction: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.FitnessCenter,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        if (outlinedAction) {
            OutlinedButton(onClick = onAction, enabled = actionEnabled) {
                Text(text = actionLabel)
            }
        } else {
            Button(onClick = onAction, enabled = actionEnabled) {
                Text(text = actionLabel)
            }
        }
    }
}
