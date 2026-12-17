package com.strengthjournal.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.strengthjournal.app.R
import com.strengthjournal.app.domain.ActivityTypeVisuals
import com.strengthjournal.app.domain.model.ActivityTypeFilterOption
import com.strengthjournal.app.domain.model.DistanceUnit
import com.strengthjournal.app.domain.model.TrainingLogActivity
import com.strengthjournal.app.domain.model.TrainingLogDay
import com.strengthjournal.app.domain.model.TrainingLogWeek
import com.strengthjournal.app.ui.components.ApiKeyExpiryBanner
import com.strengthjournal.app.ui.util.Formatters
import com.strengthjournal.app.ui.viewmodel.TrainingLogViewModel
import java.time.LocalDate
import java.time.ZoneId

private sealed interface LogSheetState {
    data class SingleActivity(val activity: TrainingLogActivity) : LogSheetState
    data class DayList(val day: TrainingLogDay) : LogSheetState
    data class ActivityFromDay(val day: TrainingLogDay, val activity: TrainingLogActivity) : LogSheetState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainingLogScreen(
    viewModel: TrainingLogViewModel,
    onOpenWorkoutDetail: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onContentReady: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val pullToRefreshState = rememberPullToRefreshState()
    val currentYear = remember { LocalDate.now(ZoneId.systemDefault()).year }

    if (!uiState.isLoading) {
        SideEffect {
            onContentReady()
        }
    }

    var sheetState by remember { mutableStateOf<LogSheetState?>(null) }

    BackHandler(enabled = uiState.isFilterOpen) {
        viewModel.closeFilter()
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val hasActiveFilter = uiState.selectedActivityTypes.isNotEmpty()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.training_log_title)) },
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
                    if (uiState.availableActivityTypes.isNotEmpty()) {
                        val filterHighlighted = uiState.isFilterOpen || hasActiveFilter
                        IconButton(onClick = viewModel::toggleFilterOpen) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (filterHighlighted) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            Color.Transparent
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FilterList,
                                    contentDescription = stringResource(R.string.cd_filter_activity_types),
                                    tint = if (filterHighlighted) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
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
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                if (hasActiveFilter) {
                    val selectedLabels = uiState.availableActivityTypes
                        .filter { it.canonicalTypeKey in uiState.selectedActivityTypes }
                        .map { ActivityTypeVisuals.resolve(context, it.canonicalTypeKey, it.sampleRawTypeKey).label }
                    val summaryPart = if (selectedLabels.size <= 2) {
                        selectedLabels.joinToString(", ")
                    } else {
                        pluralStringResource(
                            R.plurals.filtered_activity_types_count,
                            selectedLabels.size,
                            selectedLabels.size
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clickable(onClick = viewModel::toggleFilterOpen),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.activity_filtered_bar_prefix, summaryPart),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = viewModel::clearActivityTypeFilter,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.cd_clear_activity_filter),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = uiState.isFilterOpen) {
                    ActivityTypeFilterDropdown(
                        options = uiState.availableActivityTypes,
                        selectedTypes = uiState.selectedActivityTypes,
                        includeRunningDistance = uiState.includeRunningInWeeklyDistance,
                        includeHikingDistance = uiState.includeHikingInWeeklyDistance,
                        includeWalkingDistance = uiState.includeWalkingInWeeklyDistance,
                        onToggleType = viewModel::toggleActivityType,
                        onToggleRunningDistance = viewModel::setIncludeRunningInWeeklyDistance,
                        onToggleHikingDistance = viewModel::setIncludeHikingInWeeklyDistance,
                        onToggleWalkingDistance = viewModel::setIncludeWalkingInWeeklyDistance,
                        onClear = viewModel::clearActivityTypeFilter,
                        onDone = viewModel::closeFilter,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                val showCalendarWeeks = !uiState.isLoading &&
                    uiState.totalActivityCount > 0 &&
                    uiState.weeks.isNotEmpty()

                if (showCalendarWeeks) {
                    WeekdayHeaderRow(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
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
                        uiState.totalActivityCount == 0 && !uiState.hasApiKey -> {
                            EmptyLogState(
                                title = stringResource(R.string.empty_no_api_key_title),
                                body = stringResource(R.string.empty_no_api_key_body),
                                actionLabel = stringResource(R.string.action_open_settings),
                                onAction = onOpenSettings
                            )
                        }
                        uiState.totalActivityCount == 0 -> {
                            EmptyLogState(
                                title = stringResource(R.string.empty_log_no_activities_title),
                                body = stringResource(R.string.empty_log_no_activities_body),
                                actionLabel = stringResource(R.string.action_synchronise),
                                onAction = viewModel::synchronise,
                                actionEnabled = !uiState.isSyncing
                            )
                        }
                        uiState.weeks.isEmpty() -> {
                            EmptyLogState(
                                title = stringResource(R.string.empty_log_no_matching_title),
                                body = stringResource(R.string.empty_log_no_matching_body),
                                actionLabel = stringResource(R.string.action_clear_filters),
                                onAction = viewModel::clearActivityTypeFilter,
                                outlinedAction = true
                            )
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 20.dp)
                            ) {
                                items(
                                    items = uiState.weeks,
                                    key = { it.weekStartMonday.toEpochDay() }
                                ) { week ->
                                    TrainingLogWeekRow(
                                        week = week,
                                        currentYear = currentYear,
                                        distanceUnit = uiState.distanceUnit,
                                        onDayClick = { day ->
                                            when (day.activities.size) {
                                                0 -> Unit
                                                1 -> {
                                                    val only = day.activities.first()
                                                    if (only.isStrength) {
                                                        onOpenWorkoutDetail(only.activityId)
                                                    } else {
                                                        sheetState = LogSheetState.SingleActivity(only)
                                                    }
                                                }
                                                else -> {
                                                    sheetState = LogSheetState.DayList(day)
                                                }
                                            }
                                        }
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

    val activeSheet = sheetState
    if (activeSheet != null) {
        val modalSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { sheetState = null },
            sheetState = modalSheetState
        ) {
            when (activeSheet) {
                is LogSheetState.SingleActivity -> {
                    ActivitySummarySheetContent(
                        activity = activeSheet.activity,
                        distanceUnit = uiState.distanceUnit,
                        onBackToDay = null
                    )
                }
                is LogSheetState.DayList -> {
                    DayActivitiesSheetContent(
                        day = activeSheet.day,
                        distanceUnit = uiState.distanceUnit,
                        onActivityClick = { act ->
                            if (act.isStrength) {
                                sheetState = null
                                onOpenWorkoutDetail(act.activityId)
                            } else {
                                sheetState = LogSheetState.ActivityFromDay(activeSheet.day, act)
                            }
                        }
                    )
                }
                is LogSheetState.ActivityFromDay -> {
                    ActivitySummarySheetContent(
                        activity = activeSheet.activity,
                        distanceUnit = uiState.distanceUnit,
                        onBackToDay = { sheetState = LogSheetState.DayList(activeSheet.day) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivityTypeFilterDropdown(
    options: List<ActivityTypeFilterOption>,
    selectedTypes: Set<String>,
    includeRunningDistance: Boolean,
    includeHikingDistance: Boolean,
    includeWalkingDistance: Boolean,
    onToggleType: (String) -> Unit,
    onToggleRunningDistance: (Boolean) -> Unit,
    onToggleHikingDistance: (Boolean) -> Unit,
    onToggleWalkingDistance: (Boolean) -> Unit,
    onClear: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.activity_filter_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
            ) {
                items(options, key = { it.canonicalTypeKey }) { option ->
                    val style = ActivityTypeVisuals.resolve(
                        context = context,
                        canonicalTypeKey = option.canonicalTypeKey,
                        rawTypeKey = option.sampleRawTypeKey
                    )
                    val isSelected = option.canonicalTypeKey in selectedTypes
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleType(option.canonicalTypeKey) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onToggleType(option.canonicalTypeKey) }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(style.color),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = style.icon,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = style.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = option.count.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = stringResource(R.string.weekly_distance_total_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WeeklyDistanceToggleChip(
                    label = stringResource(R.string.activity_type_running),
                    selected = includeRunningDistance,
                    onClick = { onToggleRunningDistance(!includeRunningDistance) }
                )
                WeeklyDistanceToggleChip(
                    label = stringResource(R.string.activity_type_hiking),
                    selected = includeHikingDistance,
                    onClick = { onToggleHikingDistance(!includeHikingDistance) }
                )
                WeeklyDistanceToggleChip(
                    label = stringResource(R.string.activity_type_walking),
                    selected = includeWalkingDistance,
                    onClick = { onToggleWalkingDistance(!includeWalkingDistance) }
                )
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(top = 6.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectedTypes.isNotEmpty()) {
                    TextButton(onClick = onClear) {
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
private fun WeeklyDistanceToggleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = if (selected) {
            {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else {
            null
        }
    )
}

@Composable
private fun WeekdayHeaderRow(modifier: Modifier = Modifier) {
    val labels = listOf(
        R.string.weekday_mon,
        R.string.weekday_tue,
        R.string.weekday_wed,
        R.string.weekday_thu,
        R.string.weekday_fri,
        R.string.weekday_sat,
        R.string.weekday_sun
    )
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        labels.forEach { resId ->
            Text(
                text = stringResource(resId),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TrainingLogWeekRow(
    week: TrainingLogWeek,
    currentYear: Int,
    distanceUnit: DistanceUnit,
    onDayClick: (TrainingLogDay) -> Unit
) {
    val context = LocalContext.current
    val rangeLabel = Formatters.formatWeekRange(week.weekStartMonday, week.weekEndSunday, currentYear)
    val durationLabel = Formatters.formatWeeklyDuration(context, week.totalDurationSeconds)
    val distanceLabel = Formatters.formatWeeklyDistance(context, week.totalDistanceMeters, distanceUnit)
    val summaryLabel = if (distanceLabel != null) {
        stringResource(R.string.weekly_distance_duration_format, distanceLabel, durationLabel)
    } else {
        durationLabel
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = rangeLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = summaryLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            week.days.forEach { day ->
                TrainingLogDayCell(
                    day = day,
                    onClick = { onDayClick(day) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            modifier = Modifier.padding(horizontal = 12.dp)
        )
    }
}

@Composable
private fun TrainingLogDayCell(
    day: TrainingLogDay,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val dotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    val todayIndicatorColor = MaterialTheme.colorScheme.onSurface

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = day.activities.isNotEmpty(), onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(54.dp),
            contentAlignment = Alignment.Center
        ) {
            when (day.activities.size) {
                0 -> {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
                1 -> {
                    val act = day.activities[0]
                    val size = scaleDiameter(act.durationSeconds, minDp = 26f, maxDp = 44f)
                    ActivityBubble(
                        activity = act,
                        diameter = size,
                        borderColor = null
                    )
                }
                2 -> {
                    // Tight diagonal cluster; day.activities is sorted longest-first so smaller draws in front
                    val a1 = day.activities[0]
                    val a2 = day.activities[1]
                    val d1 = scaleDiameter(a1.durationSeconds, minDp = 26f, maxDp = 32f)
                    val d2 = scaleDiameter(a2.durationSeconds, minDp = 26f, maxDp = 32f)
                    ActivityBubble(
                        activity = a1,
                        diameter = d1,
                        borderColor = surfaceColor,
                        modifier = Modifier.offset(x = (-9.5).dp, y = (-9).dp)
                    )
                    ActivityBubble(
                        activity = a2,
                        diameter = d2,
                        borderColor = surfaceColor,
                        modifier = Modifier.offset(x = 9.5.dp, y = 9.dp)
                    )
                }
                3 -> {
                    // Tight equilateral triangle; longest in back, smaller circles drawn in front
                    val a1 = day.activities[0]
                    val a2 = day.activities[1]
                    val a3 = day.activities[2]
                    val d1 = scaleDiameter(a1.durationSeconds, minDp = 23f, maxDp = 28f)
                    val d2 = scaleDiameter(a2.durationSeconds, minDp = 23f, maxDp = 28f)
                    val d3 = scaleDiameter(a3.durationSeconds, minDp = 23f, maxDp = 28f)
                    ActivityBubble(
                        activity = a1,
                        diameter = d1,
                        borderColor = surfaceColor,
                        modifier = Modifier.offset(x = 0.dp, y = (-10).dp)
                    )
                    ActivityBubble(
                        activity = a2,
                        diameter = d2,
                        borderColor = surfaceColor,
                        modifier = Modifier.offset(x = (-11).dp, y = 9.dp)
                    )
                    ActivityBubble(
                        activity = a3,
                        diameter = d3,
                        borderColor = surfaceColor,
                        modifier = Modifier.offset(x = 11.dp, y = 9.dp)
                    )
                }
                else -> {
                    // Tight 2x2 cluster for 4 activities; 5+ adds centered +N badge in the middle
                    val a1 = day.activities[0]
                    val a2 = day.activities[1]
                    val a3 = day.activities[2]
                    val a4 = day.activities[3]
                    val d1 = scaleDiameter(a1.durationSeconds, minDp = 22f, maxDp = 26f)
                    val d2 = scaleDiameter(a2.durationSeconds, minDp = 22f, maxDp = 26f)
                    val d3 = scaleDiameter(a3.durationSeconds, minDp = 22f, maxDp = 26f)
                    val d4 = scaleDiameter(a4.durationSeconds, minDp = 22f, maxDp = 26f)
                    val extraCount = day.activities.size - 4

                    ActivityBubble(
                        activity = a1,
                        diameter = d1,
                        borderColor = surfaceColor,
                        modifier = Modifier.offset(x = (-10.5).dp, y = (-10.5).dp)
                    )
                    ActivityBubble(
                        activity = a2,
                        diameter = d2,
                        borderColor = surfaceColor,
                        modifier = Modifier.offset(x = 10.5.dp, y = (-10.5).dp)
                    )
                    ActivityBubble(
                        activity = a3,
                        diameter = d3,
                        borderColor = surfaceColor,
                        modifier = Modifier.offset(x = (-10.5).dp, y = 10.5.dp)
                    )
                    ActivityBubble(
                        activity = a4,
                        diameter = d4,
                        borderColor = surfaceColor,
                        modifier = Modifier.offset(x = 10.5.dp, y = 10.5.dp)
                    )

                    if (extraCount > 0) {
                        Surface(
                            modifier = Modifier.align(Alignment.Center),
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            border = BorderStroke(1.2.dp, surfaceColor)
                        ) {
                            Text(
                                text = stringResource(R.string.overflow_activities_badge, extraCount),
                                fontSize = 9.sp,
                                lineHeight = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier.height(10.dp),
            contentAlignment = Alignment.Center
        ) {
            if (day.isToday) {
                Canvas(modifier = Modifier.size(width = 8.dp, height = 5.dp)) {
                    val triangle = Path().apply {
                        moveTo(size.width / 2f, 0f)
                        lineTo(0f, size.height)
                        lineTo(size.width, size.height)
                        close()
                    }
                    drawPath(triangle, color = todayIndicatorColor)
                }
            }
        }
    }
}

@Composable
private fun ActivityBubble(
    activity: TrainingLogActivity,
    diameter: Dp,
    borderColor: Color?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val style = ActivityTypeVisuals.resolve(context, activity.canonicalTypeKey, activity.rawTypeKey)
    val iconSize = (diameter.value * 0.60f).dp

    Box(
        modifier = modifier
            .size(diameter)
            .clip(CircleShape)
            .background(style.color)
            .then(
                if (borderColor != null) {
                    Modifier.border(width = 1.2.dp, color = borderColor, shape = CircleShape)
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = style.icon,
            contentDescription = style.label,
            tint = Color.White,
            modifier = Modifier.size(iconSize)
        )
    }
}

private fun scaleDiameter(durationSeconds: Double, minDp: Float, maxDp: Float): Dp {
    val minutes = (durationSeconds / 60.0).toFloat()
    val minRef = 15f
    val maxRef = 90f
    val fraction = ((minutes - minRef) / (maxRef - minRef)).coerceIn(0f, 1f)
    return (minDp + fraction * (maxDp - minDp)).dp
}

@Composable
private fun DayActivitiesSheetContent(
    day: TrainingLogDay,
    distanceUnit: DistanceUnit,
    onActivityClick: (TrainingLogActivity) -> Unit
) {
    val context = LocalContext.current
    val totalSeconds = day.activities.sumOf { it.durationSeconds }
    val chronological = remember(day) { day.activities.sortedBy { it.startTimeEpochMs } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = Formatters.formatLocalDateHeader(day.date),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = pluralStringResource(
                R.plurals.day_sheet_subtitle,
                day.activities.size,
                day.activities.size,
                Formatters.formatWeeklyDuration(context, totalSeconds)
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(4.dp))

        chronological.forEach { activity ->
            val style = ActivityTypeVisuals.resolve(context, activity.canonicalTypeKey, activity.rawTypeKey)
            val strengthExerciseCountLabel = if (activity.isStrength && activity.exerciseCount > 0) {
                pluralStringResource(
                    R.plurals.strength_exercise_count,
                    activity.exerciseCount,
                    activity.exerciseCount
                )
            } else {
                null
            }
            val subtitleParts = buildList {
                Formatters.formatWorkoutDuration(context, activity.durationSeconds)?.let { add(it) }
                if (strengthExerciseCountLabel != null) {
                    add(strengthExerciseCountLabel)
                } else {
                    activity.distanceMeters?.let { add(Formatters.formatDistance(context, it, distanceUnit)) }
                    activity.averageSpeedMps?.let { mps ->
                        val paceOrSpeed = if (style.usesSpeedInsteadOfPace) {
                            Formatters.formatSpeed(context, mps, distanceUnit)
                        } else {
                            Formatters.formatPace(context, mps, distanceUnit)
                        }
                        if (paceOrSpeed != null) add(paceOrSpeed)
                    }
                }
            }

            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onActivityClick(activity) },
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(style.color),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = style.icon,
                            contentDescription = style.label,
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activity.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (subtitleParts.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = subtitleParts.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = stringResource(R.string.cd_open_activity),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivitySummarySheetContent(
    activity: TrainingLogActivity,
    distanceUnit: DistanceUnit,
    onBackToDay: (() -> Unit)?
) {
    val context = LocalContext.current
    val style = ActivityTypeVisuals.resolve(context, activity.canonicalTypeKey, activity.rawTypeKey)

    val metrics = buildList {
        add(
            stringResource(R.string.metric_duration) to
                Formatters.formatActivityDuration(context, activity.durationSeconds)
        )
        activity.distanceMeters?.let { dist ->
            add(
                stringResource(R.string.metric_distance) to
                    Formatters.formatDistance(context, dist, distanceUnit)
            )
        }
        activity.averageSpeedMps?.let { mps ->
            if (style.usesSpeedInsteadOfPace) {
                Formatters.formatSpeed(context, mps, distanceUnit)?.let { speed ->
                    add(stringResource(R.string.metric_avg_speed) to speed)
                }
            } else {
                Formatters.formatPace(context, mps, distanceUnit)?.let { pace ->
                    add(stringResource(R.string.metric_avg_pace) to pace)
                }
            }
        }
        activity.averageHr?.let { hr ->
            add(
                stringResource(R.string.metric_avg_hr) to
                    stringResource(R.string.heart_rate_bpm_format, hr)
            )
        }
        activity.maxHr?.let { hr ->
            add(
                stringResource(R.string.metric_max_hr) to
                    stringResource(R.string.heart_rate_bpm_format, hr)
            )
        }
        activity.elevationGainMeters?.let { elev ->
            add(
                stringResource(R.string.metric_elevation_gain) to
                    Formatters.formatElevation(context, elev, distanceUnit)
            )
        }
        activity.calories?.let { kcal ->
            add(
                stringResource(R.string.metric_calories) to
                    stringResource(R.string.calories_kcal_format, kcal)
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBackToDay != null) {
                IconButton(
                    onClick = onBackToDay,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_navigate_back)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(style.color),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = style.icon,
                    contentDescription = style.label,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activity.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${style.label} · ${Formatters.formatWorkoutDate(activity.startTimeEpochMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(16.dp))

        val rows = metrics.chunked(2)
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            rows.forEach { rowMetrics ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowMetrics.forEach { (label, value) ->
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = value,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (rowMetrics.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLogState(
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
            imageVector = Icons.Default.CalendarMonth,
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
