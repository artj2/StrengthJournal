package com.strengthjournal.app.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.strengthjournal.app.R
import com.strengthjournal.app.domain.model.PlanUnits
import com.strengthjournal.app.domain.model.PlannedExercise
import com.strengthjournal.app.domain.model.PlannedStep
import com.strengthjournal.app.domain.model.PlannedWorkout
import com.strengthjournal.app.ui.viewmodel.PlanWorkoutDetailViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlanWorkoutDetailScreen(
    viewModel: PlanWorkoutDetailViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val workout = uiState.workout
    val day = uiState.day

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = workout?.name ?: stringResource(R.string.plan_title),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (day != null) {
                            val sub = buildString {
                                append(formatPlanDayHeader(day))
                                workout?.session?.let { session ->
                                    append(" · ")
                                    append(stringResource(R.string.plan_session_badge_format, session))
                                }
                            }
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back)
                        )
                    }
                },
                actions = {
                    if (workout != null) {
                        FilterChip(
                            selected = uiState.isCompleted,
                            onClick = viewModel::toggleCompleted,
                            label = { Text(text = stringResource(R.string.action_done)) },
                            leadingIcon = if (uiState.isCompleted) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else {
                                null
                            },
                            modifier = Modifier.padding(end = 12.dp)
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
            when {
                uiState.isLoading -> Unit
                workout == null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.plan_workout_not_found),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                else -> {
                    val accentColor = planWorkoutTypeColor(workout.type)
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 600.dp),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = 28.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Top metadata & description card
                        item(key = "header") {
                            PlanWorkoutHeaderCard(
                                workout = workout,
                                units = uiState.units,
                                accentColor = accentColor
                            )
                        }

                        // Collapsible Rest & Progression guidance (e.g. Foot sessions)
                        if (!workout.restGuidance.isNullOrBlank() || !workout.progressionGuidance.isNullOrBlank()) {
                            item(key = "guidance") {
                                FootGuidanceCard(
                                    restGuidance = workout.restGuidance,
                                    progressionGuidance = workout.progressionGuidance,
                                    accentColor = accentColor
                                )
                            }
                        }

                        // Structured Steps (Run / Intervals / Repeats)
                        if (workout.steps.isNotEmpty()) {
                            item(key = "steps_title") {
                                Text(
                                    text = stringResource(R.string.plan_steps_section_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            items(
                                items = workout.steps.withIndex().toList(),
                                key = { "step_${it.index}" }
                            ) { (idx, step) ->
                                PlannedStepCard(
                                    stepNumber = idx + 1,
                                    step = step,
                                    units = uiState.units
                                )
                            }
                        }

                        // Numbered Exercises (Strength & Foot)
                        if (workout.exercises.isNotEmpty()) {
                            item(key = "exercises_title") {
                                Text(
                                    text = stringResource(R.string.plan_exercises_section_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            items(
                                items = workout.exercises,
                                key = { "ex_${it.order}_${it.name}" }
                            ) { exercise ->
                                PlannedExerciseCard(
                                    exercise = exercise,
                                    units = uiState.units,
                                    accentColor = accentColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanWorkoutHeaderCard(
    workout: PlannedWorkout,
    units: PlanUnits,
    accentColor: Color
) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accentColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = planWorkoutTypeLabel(workout.type),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                workout.distanceKm?.let { dist ->
                    DetailBadgePill(text = "${formatPlanNumber(dist)} ${units.distance}")
                }
                workout.durationHours?.let { hrs ->
                    DetailBadgePill(
                        text = stringResource(R.string.plan_duration_hours_format, formatPlanNumber(hrs))
                    )
                }
                workout.durationMin?.let { mins ->
                    DetailBadgePill(
                        text = stringResource(R.string.plan_duration_minutes_format, formatPlanNumber(mins))
                    )
                }
                workout.heartRate?.let { hr ->
                    formatHeartRateTarget(hr, units.heartRate)?.let { hrText ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                        ) {
                            Text(
                                text = hrText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                if (workout.exercises.isNotEmpty()) {
                    DetailBadgePill(
                        text = pluralStringResource(
                            R.plurals.strength_exercise_count,
                            workout.exercises.size,
                            workout.exercises.size
                        )
                    )
                }
            }

            if (!workout.description.isNullOrBlank()) {
                Text(
                    text = workout.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun FootGuidanceCard(
    restGuidance: String?,
    progressionGuidance: String?,
    accentColor: Color
) {
    var expanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        shape = RoundedCornerShape(14.dp),
        color = accentColor.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.plan_guidance_card_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor
                    )
                    if (!expanded) {
                        Text(
                            text = stringResource(R.string.plan_guidance_card_collapsed_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = stringResource(R.string.cd_toggle_plan_guidance),
                    tint = accentColor
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!restGuidance.isNullOrBlank()) {
                        Text(
                            text = restGuidance,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (!progressionGuidance.isNullOrBlank()) {
                        Text(
                            text = progressionGuidance,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlannedStepCard(
    stepNumber: Int,
    step: PlannedStep,
    units: PlanUnits
) {
    if (step.stepType == "repeat" && step.subSteps.isNotEmpty()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(
                        R.string.plan_step_repeat_header,
                        stepNumber,
                        step.repeatCount ?: 1
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                step.subSteps.forEach { sub ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = formatStepHeadline(sub, units),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val meta = formatStepSubline(sub, units)
                            if (meta.isNotBlank()) {
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    } else {
        OutlinedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "$stepNumber. ${formatStepHeadline(step, units)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val meta = formatStepSubline(step, units)
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun formatStepHeadline(step: PlannedStep, units: PlanUnits): String {
    val typeLabel = step.stepType.replaceFirstChar { it.titlecase(Locale.getDefault()) }
    val parts = ArrayList<String>()
    parts.add(typeLabel)
    step.distanceKm?.let { parts.add("${formatPlanNumber(it)} ${units.distance}") }
    step.durationSec?.let { secs ->
        val formatted = if (secs >= 60 && secs % 60 == 0) {
            stringResource(R.string.plan_duration_minutes_format, (secs / 60).toString())
        } else {
            stringResource(R.string.duration_seconds_format, secs)
        }
        parts.add(formatted)
    }
    return parts.joinToString(" · ")
}

private fun formatStepSubline(step: PlannedStep, units: PlanUnits): String {
    val parts = ArrayList<String>()
    step.intensity?.let { parts.add(it.replaceFirstChar { ch -> ch.titlecase(Locale.getDefault()) }) }
    step.heartRate?.let { hr ->
        formatHeartRateTarget(hr, units.heartRate)?.let { parts.add(it) }
    }
    step.description?.let { parts.add(it) }
    return parts.joinToString(" · ")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlannedExerciseCard(
    exercise: PlannedExercise,
    units: PlanUnits,
    accentColor: Color
) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Order badge + Name
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = exercise.order.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = exercise.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }

            // Structured quick-glance pills (sets × reps, weight/load, rest, dose)
            val setsRepsText = buildSetsRepsBadge(exercise)
            val weightText = exercise.weightKg?.let { "${formatPlanNumber(it)} ${units.weight}" }
            val hasPills = setsRepsText != null ||
                weightText != null ||
                exercise.restSec != null ||
                !exercise.load.isNullOrBlank()

            if (hasPills) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (setsRepsText != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = setsRepsText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (weightText != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF2E7D32).copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = weightText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF2E7D32),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    } else if (!exercise.load.isNullOrBlank()) {
                        DetailBadgePill(text = exercise.load)
                    }
                    exercise.restSec?.let { rest ->
                        DetailBadgePill(text = stringResource(R.string.plan_rest_seconds_badge, rest))
                    }
                }
            }

            // Additional structured fields (load note when weightKg was also set, split, tempo, RIR)
            if (weightText != null && !exercise.load.isNullOrBlank()) {
                LabeledMetadataLine(
                    label = stringResource(R.string.plan_field_load),
                    value = exercise.load
                )
            }
            if (!exercise.split.isNullOrBlank()) {
                LabeledMetadataLine(
                    label = stringResource(R.string.plan_field_split),
                    value = exercise.split
                )
            }
            if (!exercise.tempo.isNullOrBlank()) {
                LabeledMetadataLine(
                    label = stringResource(R.string.plan_field_tempo),
                    value = exercise.tempo
                )
            }
            if (!exercise.repsInReserve.isNullOrBlank()) {
                LabeledMetadataLine(
                    label = stringResource(R.string.plan_field_rir),
                    value = exercise.repsInReserve
                )
            }
            if (!exercise.dose.isNullOrBlank()) {
                LabeledMetadataLine(
                    label = stringResource(R.string.plan_field_dose),
                    value = exercise.dose
                )
            }

            if (!exercise.prescription.isNullOrBlank()) {
                Text(
                    text = exercise.prescription,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (!exercise.how.isNullOrBlank()) {
                Text(
                    text = exercise.how,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!exercise.cue.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ) {
                    Text(
                        text = stringResource(R.string.plan_field_cue_format, exercise.cue),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            if (exercise.levels.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        exercise.levels.forEach { level ->
                            val line = if (!level.label.isNullOrBlank()) {
                                "${level.label}: ${level.text}"
                            } else {
                                level.text
                            }
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailBadgePill(text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun LabeledMetadataLine(label: String, value: String) {
    Text(
        text = "$label: $value",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun buildSetsRepsBadge(exercise: PlannedExercise): String? {
    val sets = exercise.sets
    val reps = exercise.repsText
    val base = when {
        sets != null && reps != null -> "$sets × $reps"
        sets != null -> pluralStringResource(R.plurals.set_count, sets, sets)
        reps != null -> stringResource(R.string.plan_reps_badge_format, reps)
        else -> null
    } ?: return null

    return if (!exercise.repsPer.isNullOrBlank()) {
        "$base ${exercise.repsPer}"
    } else {
        base
    }
}
