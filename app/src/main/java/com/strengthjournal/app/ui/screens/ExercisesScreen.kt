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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.strengthjournal.app.R
import com.strengthjournal.app.domain.model.ExerciseDirectoryItem
import com.strengthjournal.app.domain.model.MuscleGroup
import com.strengthjournal.app.domain.model.WeightUnit
import com.strengthjournal.app.ui.util.Formatters
import com.strengthjournal.app.ui.viewmodel.ExercisesUiState
import com.strengthjournal.app.ui.viewmodel.ExercisesViewModel
import com.strengthjournal.app.ui.viewmodel.MuscleFilterOption

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisesScreen(
    viewModel: ExercisesViewModel,
    onExerciseClick: (exerciseKey: String, exerciseName: String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    BackHandler(enabled = uiState.isMuscleFilterMode) {
        viewModel.closeMuscleFilterMode()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.nav_exercises)) },
                actions = {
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
                if (uiState.totalExerciseCount > 0) {
                    ExercisesSearchAndFilterBar(
                        uiState = uiState,
                        onSearchQueryChange = viewModel::onSearchQueryChange,
                        onMuscleFilterQueryChange = viewModel::onMuscleFilterQueryChange,
                        onToggleFilterMode = viewModel::toggleMuscleFilterMode,
                        onOpenFilterMode = viewModel::openMuscleFilterMode,
                        onCloseFilterMode = viewModel::closeMuscleFilterMode,
                        onToggleMuscleSelection = viewModel::toggleMuscleSelection,
                        onClearMuscleSelection = viewModel::clearMuscleSelection,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                when {
                    uiState.isLoading -> Unit
                    uiState.totalExerciseCount == 0 -> {
                        EmptyExercisesState(
                            title = stringResource(R.string.empty_no_exercises_title),
                            body = stringResource(R.string.empty_no_exercises_body)
                        )
                    }
                    uiState.exercises.isEmpty() -> {
                        EmptyExercisesState(
                            title = stringResource(R.string.empty_no_matching_exercises_title),
                            body = stringResource(R.string.empty_no_matching_exercises_body),
                            actionLabel = stringResource(R.string.action_clear_filters),
                            onAction = viewModel::clearFilters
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
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(
                                items = uiState.exercises,
                                key = { it.exerciseKey }
                            ) { item ->
                                ExerciseDirectoryCard(
                                    item = item,
                                    weightUnit = uiState.weightUnit,
                                    onClick = { onExerciseClick(item.exerciseKey, item.exerciseName) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExercisesSearchAndFilterBar(
    uiState: ExercisesUiState,
    onSearchQueryChange: (String) -> Unit,
    onMuscleFilterQueryChange: (String) -> Unit,
    onToggleFilterMode: () -> Unit,
    onOpenFilterMode: () -> Unit,
    onCloseFilterMode: () -> Unit,
    onToggleMuscleSelection: (MuscleGroup) -> Unit,
    onClearMuscleSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasSelectedMuscles = uiState.selectedMuscles.isNotEmpty()

    Column(modifier = modifier.fillMaxWidth()) {
        if (!uiState.isMuscleFilterMode && hasSelectedMuscles) {
            val summaryText = if (uiState.selectedMuscles.size == 1) {
                stringResource(uiState.selectedMuscles.first().labelRes)
            } else {
                pluralStringResource(
                    R.plurals.filtered_muscle_groups_count,
                    uiState.selectedMuscles.size,
                    uiState.selectedMuscles.size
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
                        contentDescription = stringResource(R.string.cd_filter_muscle_groups),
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
                    IconButton(onClick = onClearMuscleSelection) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_clear_muscle_filter)
                        )
                    }
                    IconButton(onClick = onOpenFilterMode) {
                        Icon(
                            imageVector = Icons.Default.FilterList,
                            contentDescription = stringResource(R.string.cd_filter_muscle_groups),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        } else {
            val fieldValue = if (uiState.isMuscleFilterMode) {
                uiState.muscleFilterQuery
            } else {
                uiState.searchQuery
            }
            val onValueChange = if (uiState.isMuscleFilterMode) {
                onMuscleFilterQueryChange
            } else {
                onSearchQueryChange
            }
            val placeholderRes = if (uiState.isMuscleFilterMode) {
                R.string.search_muscle_groups_placeholder
            } else {
                R.string.search_exercises_placeholder
            }

            OutlinedTextField(
                value = fieldValue,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(text = stringResource(placeholderRes)) },
                leadingIcon = {
                    Icon(
                        imageVector = if (uiState.isMuscleFilterMode) {
                            Icons.Default.FilterList
                        } else {
                            Icons.Default.Search
                        },
                        contentDescription = stringResource(
                            if (uiState.isMuscleFilterMode) {
                                R.string.cd_filter_muscle_groups
                            } else {
                                R.string.cd_search
                            }
                        ),
                        tint = if (uiState.isMuscleFilterMode) {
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
                                contentDescription = stringResource(R.string.cd_filter_muscle_groups),
                                tint = if (uiState.isMuscleFilterMode || hasSelectedMuscles) {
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

        AnimatedVisibility(visible = uiState.isMuscleFilterMode) {
            MuscleFilterDropdown(
                options = uiState.filteredMuscleOptions,
                selectedMuscles = uiState.selectedMuscles,
                onToggleMuscle = onToggleMuscleSelection,
                onClearAll = onClearMuscleSelection,
                onDone = onCloseFilterMode,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun MuscleFilterDropdown(
    options: List<MuscleFilterOption>,
    selectedMuscles: Set<MuscleGroup>,
    onToggleMuscle: (MuscleGroup) -> Unit,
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
                    text = stringResource(R.string.empty_no_matching_muscle_groups),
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
                        .heightIn(max = 280.dp)
                ) {
                    items(options, key = { it.group.name }) { option ->
                        val isSelected = option.group in selectedMuscles
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleMuscle(option.group) }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { onToggleMuscle(option.group) }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(option.group.labelRes),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = pluralStringResource(
                                    R.plurals.muscle_exercise_count,
                                    option.exerciseCount,
                                    option.exerciseCount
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
                if (selectedMuscles.isNotEmpty()) {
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
private fun ExerciseDirectoryCard(
    item: ExerciseDirectoryItem,
    weightUnit: WeightUnit,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val musclesLabel = item.muscleGroups
        .map { stringResource(it.labelRes) }
        .joinToString(", ")
    val lastSessionSummary = Formatters.formatLastSessionSummary(
        context = context,
        lastPerformedEpochMs = item.lastPerformedEpochMs,
        stats = item.lastSessionStats,
        unit = weightUnit
    )

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.exerciseName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium
                    )
                    if (item.hasNote) {
                        Icon(
                            imageVector = Icons.Default.EditNote,
                            contentDescription = stringResource(R.string.cd_exercise_note),
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (musclesLabel.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = musclesLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = lastSessionSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = stringResource(R.string.cd_open_history),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EmptyExercisesState(
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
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
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(20.dp))
            OutlinedButton(onClick = onAction) {
                Text(text = actionLabel)
            }
        }
    }
}
