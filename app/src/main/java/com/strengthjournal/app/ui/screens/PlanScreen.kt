package com.strengthjournal.app.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.strengthjournal.app.R
import com.strengthjournal.app.data.plan.TrainingPlanParser
import com.strengthjournal.app.domain.model.PlanDay
import com.strengthjournal.app.domain.model.PlanHeartRateTarget
import com.strengthjournal.app.domain.model.PlanUnits
import com.strengthjournal.app.domain.model.PlannedWorkout
import com.strengthjournal.app.domain.model.TrainingPlanWeek
import com.strengthjournal.app.domain.model.TrainingPlanWeekSummary
import com.strengthjournal.app.ui.viewmodel.PlanViewModel
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanScreen(
    viewModel: PlanViewModel,
    onOpenWorkoutDetail: (weekKey: String, dayDate: String, workoutIndex: Int, isStrength: Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val todayIso = remember { LocalDate.now(ZoneId.systemDefault()).toString() }

    var showWeekSwitcher by remember { mutableStateOf(false) }
    var weekPendingDelete by remember { mutableStateOf<TrainingPlanWeekSummary?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val pasteFromClipboard: () -> Unit = {
        val raw = readClipboardText(context)
        viewModel.importFromClipboardText(raw)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.plan_title)) },
                actions = {
                    if (!uiState.isLoading) {
                        IconButton(onClick = pasteFromClipboard) {
                            Icon(
                                imageVector = Icons.Default.ContentPaste,
                                contentDescription = stringResource(R.string.cd_paste_plan)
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
                when {
                    uiState.isLoading -> Unit
                    uiState.activeWeek == null -> {
                        EmptyPlanState(onPaste = pasteFromClipboard)
                    }
                    else -> {
                        val activeWeek = uiState.activeWeek!!
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 6.dp,
                                bottom = 24.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item(key = "week_selector_${activeWeek.weekKey}") {
                                WeekSelectorBanner(
                                    week = activeWeek,
                                    weekCount = uiState.weekSummaries.size,
                                    onClick = { showWeekSwitcher = true }
                                )
                            }

                            item(key = "week_summary_${activeWeek.weekKey}") {
                                WeekSummaryCard(week = activeWeek)
                            }

                            items(
                                items = activeWeek.days,
                                key = { "${activeWeek.weekKey}_${it.date}" }
                            ) { day ->
                                PlanDayCard(
                                    day = day,
                                    units = activeWeek.units,
                                    isToday = day.date == todayIso,
                                    completedWorkoutIds = activeWeek.completedWorkoutIds,
                                    onWorkoutClick = { workout ->
                                        onOpenWorkoutDetail(
                                            activeWeek.weekKey,
                                            day.date,
                                            workout.indexInDay,
                                            workout.type.equals("strength", ignoreCase = true)
                                        )
                                    },
                                    onToggleCompleted = { workout ->
                                        viewModel.toggleWorkoutCompleted(activeWeek.weekKey, workout.id)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showWeekSwitcher && uiState.weekSummaries.isNotEmpty()) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showWeekSwitcher = false },
            sheetState = sheetState
        ) {
            WeekSwitcherSheetContent(
                weeks = uiState.weekSummaries,
                activeWeekKey = uiState.activeWeek?.weekKey,
                onSelectWeek = { key ->
                    viewModel.selectWeek(key)
                    showWeekSwitcher = false
                },
                onRequestDeleteWeek = { summary ->
                    weekPendingDelete = summary
                }
            )
        }
    }

    val pendingDelete = weekPendingDelete
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { weekPendingDelete = null },
            title = {
                Text(text = stringResource(R.string.plan_delete_dialog_title, pendingDelete.title))
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.plan_delete_dialog_body,
                        formatPlanDateRange(pendingDelete.startDate, pendingDelete.endDate)
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteWeek(pendingDelete.weekKey, pendingDelete.title)
                        weekPendingDelete = null
                        if (uiState.weekSummaries.size <= 1) {
                            showWeekSwitcher = false
                        }
                    }
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { weekPendingDelete = null }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
        )
    }

    val pendingReplace = uiState.pendingReplace
    if (pendingReplace != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissReplaceWeek() },
            title = { Text(text = stringResource(R.string.plan_replace_dialog_title)) },
            text = {
                Text(
                    text = stringResource(
                        R.string.plan_replace_dialog_body,
                        pendingReplace.existingTitle,
                        formatPlanDateRange(
                            pendingReplace.incomingWeek.startDate,
                            pendingReplace.incomingWeek.endDate
                        )
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmReplaceWeek() }) {
                    Text(text = stringResource(R.string.action_replace))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissReplaceWeek() }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun EmptyPlanState(
    onPaste: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.EventNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.empty_plan_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.empty_plan_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(onClick = onPaste) {
            Icon(
                imageVector = Icons.Default.ContentPaste,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stringResource(R.string.action_paste_plan))
        }
    }
}

@Composable
private fun WeekSelectorBanner(
    week: TrainingPlanWeek,
    weekCount: Int,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = week.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!week.phase.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = week.phase,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.plan_week_progress_subtitle,
                        formatPlanDateRange(week.startDate, week.endDate),
                        week.completedWorkoutCount,
                        week.totalWorkoutCount
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (weekCount > 1) {
                Text(
                    text = pluralStringResource(
                        R.plurals.plan_saved_weeks_badge,
                        weekCount,
                        weekCount
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
            Icon(
                imageVector = Icons.Default.ExpandMore,
                contentDescription = stringResource(R.string.cd_switch_plan_week),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekSummaryCard(week: TrainingPlanWeek) {
    var notesExpanded by remember(week.weekKey) { mutableStateOf(false) }
    val hasNotesOrHr = week.notes.isNotEmpty() || week.heartRate != null

    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (week.planName.isNotBlank()) {
                Text(
                    text = week.planName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (!week.focus.isNullOrBlank()) {
                Text(
                    text = week.focus,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            val hasMetrics = week.plannedRunningKm != null ||
                week.longestRunKm != null ||
                (week.hikeHours != null && week.hikeHours > 0.0)
            if (hasMetrics) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    week.plannedRunningKm?.let { km ->
                        PlanMetricChip(
                            text = stringResource(
                                R.string.plan_metric_running_format,
                                formatPlanNumber(km),
                                week.units.distance
                            )
                        )
                    }
                    week.longestRunKm?.let { longest ->
                        PlanMetricChip(
                            text = stringResource(
                                R.string.plan_metric_longest_run_format,
                                formatPlanNumber(longest),
                                week.units.distance
                            )
                        )
                    }
                    week.hikeHours?.takeIf { it > 0.0 }?.let { hrs ->
                        PlanMetricChip(
                            text = stringResource(
                                R.string.plan_metric_hike_hours_format,
                                formatPlanNumber(hrs)
                            )
                        )
                    }
                }
            }

            if (hasNotesOrHr) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { notesExpanded = !notesExpanded }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val hrMax = week.heartRate?.maxEstimate
                    val headerText = if (hrMax != null) {
                        stringResource(
                            R.string.plan_notes_and_hr_header_with_max,
                            hrMax,
                            week.units.heartRate
                        )
                    } else {
                        stringResource(R.string.plan_notes_and_hr_header)
                    }
                    Text(
                        text = headerText,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                    Icon(
                        imageVector = if (notesExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = stringResource(R.string.cd_toggle_plan_notes),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                AnimatedVisibility(visible = notesExpanded) {
                    Column(
                        modifier = Modifier.padding(top = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        week.heartRate?.let { hr ->
                            if (hr.zones.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = stringResource(R.string.plan_hr_zones_title),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    hr.zones.forEach { zone ->
                                        val rangeText = formatHeartRateTarget(zone.target, week.units.heartRate)
                                        if (rangeText != null) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = zone.label,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = rangeText,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    textAlign = TextAlign.End
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (week.notes.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = stringResource(R.string.plan_notes_title),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                week.notes.forEach { note ->
                                    Text(
                                        text = "• $note",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanMetricChip(text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun PlanDayCard(
    day: PlanDay,
    units: PlanUnits,
    isToday: Boolean,
    completedWorkoutIds: Set<String>,
    onWorkoutClick: (PlannedWorkout) -> Unit,
    onToggleCompleted: (PlannedWorkout) -> Unit
) {
    val border = if (isToday) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }
    val containerColor = if (isToday) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = border
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatPlanDayHeader(day),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
                if (isToday) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = stringResource(R.string.plan_today_badge),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (day.workouts.isEmpty()) {
                Text(
                    text = stringResource(R.string.plan_day_no_workouts),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            } else {
                Spacer(modifier = Modifier.height(4.dp))
                day.workouts.forEachIndexed { index, workout ->
                    if (index > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        )
                    }
                    val isCompleted = workout.id in completedWorkoutIds
                    PlanWorkoutRow(
                        workout = workout,
                        units = units,
                        isCompleted = isCompleted,
                        onClick = { onWorkoutClick(workout) },
                        onToggleCompleted = { onToggleCompleted(workout) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanWorkoutRow(
    workout: PlannedWorkout,
    units: PlanUnits,
    isCompleted: Boolean,
    onClick: () -> Unit,
    onToggleCompleted: () -> Unit
) {
    val dotColor = planWorkoutTypeColor(workout.type)
    val subtitle = buildWorkoutRowSubtitle(workout, units)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (isCompleted) dotColor.copy(alpha = 0.45f) else dotColor)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = workout.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isCompleted) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                textDecoration = if (isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Checkbox(
            checked = isCompleted,
            onCheckedChange = { onToggleCompleted() }
        )
    }
}

@Composable
private fun WeekSwitcherSheetContent(
    weeks: List<TrainingPlanWeekSummary>,
    activeWeekKey: String?,
    onSelectWeek: (String) -> Unit,
    onRequestDeleteWeek: (TrainingPlanWeekSummary) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.plan_weeks_sheet_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        weeks.forEach { summary ->
            val selected = summary.weekKey == activeWeekKey
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectWeek(summary.weekKey) },
                shape = RoundedCornerShape(12.dp),
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                } else {
                    MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = summary.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Text(
                            text = stringResource(
                                R.string.plan_week_progress_subtitle,
                                formatPlanDateRange(summary.startDate, summary.endDate),
                                summary.completedCount,
                                summary.totalWorkoutCount
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { onRequestDeleteWeek(summary) }) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_plan_week),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun buildWorkoutRowSubtitle(workout: PlannedWorkout, units: PlanUnits): String {
    val parts = ArrayList<String>()
    parts.add(planWorkoutTypeLabel(workout.type))

    workout.distanceKm?.let { dist ->
        parts.add("${formatPlanNumber(dist)} ${units.distance}")
    }
    workout.durationHours?.let { hrs ->
        parts.add(stringResource(R.string.plan_duration_hours_format, formatPlanNumber(hrs)))
    }
    workout.durationMin?.let { mins ->
        parts.add(stringResource(R.string.plan_duration_minutes_format, formatPlanNumber(mins)))
    }
    if (workout.exercises.isNotEmpty()) {
        parts.add(
            pluralStringResource(
                R.plurals.strength_exercise_count,
                workout.exercises.size,
                workout.exercises.size
            )
        )
    }
    val repeatStep = workout.steps.firstOrNull { it.stepType == "repeat" && it.repeatCount != null }
    if (repeatStep != null) {
        val intervalSec = repeatStep.subSteps.firstOrNull { it.durationSec != null }?.durationSec
        if (intervalSec != null) {
            parts.add(
                stringResource(
                    R.string.plan_repeat_duration_summary,
                    repeatStep.repeatCount ?: 1,
                    intervalSec
                )
            )
        } else {
            parts.add(stringResource(R.string.plan_repeat_count_summary, repeatStep.repeatCount ?: 1))
        }
    }
    workout.heartRate?.let { hr ->
        formatHeartRateTarget(hr, units.heartRate)?.let { parts.add(it) }
    }
    if (parts.size == 1 && !workout.description.isNullOrBlank()) {
        parts.add(workout.description)
    }
    return parts.joinToString(" · ")
}

@Composable
internal fun planWorkoutTypeLabel(type: String): String {
    return when (type.lowercase(Locale.US)) {
        "run" -> stringResource(R.string.plan_type_run)
        "strength" -> stringResource(R.string.plan_type_strength)
        "foot" -> stringResource(R.string.plan_type_foot)
        "rest" -> stringResource(R.string.plan_type_rest)
        "hike" -> stringResource(R.string.plan_type_hike)
        else -> type.replaceFirstChar { it.titlecase(Locale.getDefault()) }
    }
}

internal fun planWorkoutTypeColor(type: String): Color {
    return when (type.lowercase(Locale.US)) {
        "run" -> Color(0xFF2E7D32)
        "strength" -> Color(0xFF1565C0)
        "foot" -> Color(0xFF00838F)
        "hike" -> Color(0xFFEF6C00)
        "rest" -> Color(0xFF757575)
        else -> Color(0xFF5E35B1)
    }
}

internal fun formatPlanNumber(value: Double): String {
    val rounded = (value * 10.0).roundToInt() / 10.0
    return if (abs(rounded - rounded.roundToInt()) < 0.05) {
        rounded.roundToInt().toString()
    } else {
        String.format(Locale.getDefault(), "%.1f", rounded)
    }
}

internal fun formatHeartRateTarget(target: PlanHeartRateTarget, unit: String): String? {
    val base = when {
        target.minBpm != null && target.maxBpm != null -> "${target.minBpm}–${target.maxBpm} $unit"
        target.maxBpm != null -> "≤${target.maxBpm} $unit"
        target.minBpm != null -> "≥${target.minBpm} $unit"
        else -> null
    }
    return when {
        base != null && !target.note.isNullOrBlank() -> "$base (${target.note})"
        base != null -> base
        !target.note.isNullOrBlank() -> target.note
        else -> null
    }
}

internal fun formatPlanDateRange(startIso: String, endIso: String): String {
    val locale = Locale.getDefault()
    val start = TrainingPlanParser.parseLocalDateOrNull(startIso)
    val end = TrainingPlanParser.parseLocalDateOrNull(endIso)
    if (start == null || end == null) return "$startIso – $endIso"
    val fmt = DateTimeFormatter.ofPattern("MMM d", locale)
    return if (start.year == end.year) {
        "${start.format(fmt)} – ${end.format(fmt)}"
    } else {
        val withYear = DateTimeFormatter.ofPattern("MMM d, yyyy", locale)
        "${start.format(withYear)} – ${end.format(withYear)}"
    }
}

internal fun formatPlanDayHeader(day: PlanDay): String {
    val parsed = TrainingPlanParser.parseLocalDateOrNull(day.date)
    if (parsed != null) {
        val fmt = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
        return parsed.format(fmt)
    }
    return listOf(day.weekday, day.date).filter { it.isNotBlank() }.joinToString(", ")
}

private fun readClipboardText(context: Context): String {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return ""
    val clip = clipboard.primaryClip ?: return ""
    if (clip.itemCount == 0) return ""
    return clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
}
