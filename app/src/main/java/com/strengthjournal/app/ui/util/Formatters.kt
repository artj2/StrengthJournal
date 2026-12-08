package com.strengthjournal.app.ui.util

import android.content.Context
import com.strengthjournal.app.R
import com.strengthjournal.app.domain.model.ExerciseSetItem
import com.strengthjournal.app.domain.model.LastExerciseSessionStats
import com.strengthjournal.app.domain.model.WeightUnit
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object Formatters {
    private const val GRAMS_PER_KG = 1000.0
    private const val GRAMS_PER_LB = 453.59237

    private val shortDateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())
    private val monthDayFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    private val yearOnlyFormatter = DateTimeFormatter.ofPattern("yyyy", Locale.getDefault())
    private val workoutHeaderDateFormatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy · HH:mm", Locale.getDefault())

    fun formatShortDate(epochMs: Long): String {
        return Instant.ofEpochMilli(epochMs)
            .atZone(ZoneId.systemDefault())
            .format(shortDateFormatter)
    }

    fun formatWorkoutDate(epochMs: Long): String {
        return Instant.ofEpochMilli(epochMs)
            .atZone(ZoneId.systemDefault())
            .format(workoutHeaderDateFormatter)
    }

    fun formatDateTime(epochMs: Long): String {
        return Instant.ofEpochMilli(epochMs)
            .atZone(ZoneId.systemDefault())
            .format(dateTimeFormatter)
    }

    fun formatExerciseDirectoryDate(
        epochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val date = Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate()
        val twelveMonthsAgo = LocalDate.now(zoneId).minusMonths(12)
        return if (date.isBefore(twelveMonthsAgo)) {
            date.format(yearOnlyFormatter)
        } else {
            date.format(monthDayFormatter)
        }
    }

    fun formatLastSessionSummary(
        context: Context,
        lastPerformedEpochMs: Long,
        stats: LastExerciseSessionStats,
        unit: WeightUnit
    ): String {
        val datePart = formatExerciseDirectoryDate(lastPerformedEpochMs)

        val repOrDurationRaw = when {
            stats.repsValue != null -> stats.repsValue.toString()
            stats.durationSeconds != null -> formatSetDuration(context, stats.durationSeconds)
            else -> "0"
        }
        val repOrDurationPart = if (stats.repsAreAveraged || stats.durationIsAveraged) {
            context.getString(R.string.approx_prefix_format, repOrDurationRaw)
        } else {
            repOrDurationRaw
        }

        val weightBase = formatWeight(context, stats.averageWeightGrams, unit)
        val weightWithApprox = if (stats.averageWeightGrams != null && stats.weightIsAveraged) {
            context.getString(R.string.approx_prefix_format, weightBase)
        } else {
            weightBase
        }
        val weightPart = if (stats.averageWeightGrams != null && stats.includesBodyweightSets) {
            context.getString(
                R.string.weight_with_bw_suffix_format,
                weightWithApprox,
                context.getString(R.string.bodyweight_label)
            )
        } else {
            weightWithApprox
        }

        return context.getString(
            R.string.last_session_summary_format,
            datePart,
            stats.setCount,
            repOrDurationPart,
            weightPart
        )
    }

    fun formatWorkoutDuration(context: Context, durationSeconds: Double): String? {
        val totalMinutes = (durationSeconds / 60.0).roundToInt()
        if (totalMinutes <= 0) return null
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return if (hours > 0) {
            context.getString(R.string.workout_duration_hours_minutes_format, hours, mins)
        } else {
            context.getString(R.string.workout_duration_minutes_format, mins)
        }
    }

    fun formatSetDuration(context: Context, durationSeconds: Double): String {
        val totalSec = durationSeconds.roundToInt().coerceAtLeast(1)
        val mins = totalSec / 60
        val secs = totalSec % 60
        return if (mins > 0) {
            context.getString(R.string.duration_minutes_seconds_format, mins, secs)
        } else {
            context.getString(R.string.duration_seconds_format, secs)
        }
    }

    fun formatWeight(context: Context, weightGrams: Double?, unit: WeightUnit): String {
        if (weightGrams == null || weightGrams <= 0.0) {
            return context.getString(R.string.bodyweight_label)
        }
        val value = when (unit) {
            WeightUnit.KG -> weightGrams / GRAMS_PER_KG
            WeightUnit.LBS -> weightGrams / GRAMS_PER_LB
        }
        val formattedNumber = formatCompactDecimal(value)
        val unitLabel = when (unit) {
            WeightUnit.KG -> context.getString(R.string.unit_kg)
            WeightUnit.LBS -> context.getString(R.string.unit_lbs)
        }
        return "$formattedNumber $unitLabel"
    }

    fun formatSetPrimaryMetric(context: Context, set: ExerciseSetItem): String {
        val reps = set.reps
        if (reps != null && reps > 0) {
            return context.getString(R.string.reps_format, reps)
        }
        val dur = set.durationSeconds
        if (dur != null && dur > 0.0) {
            return formatSetDuration(context, dur)
        }
        return context.getString(R.string.reps_format, 0)
    }

    fun formatSetSecondaryMetric(context: Context, set: ExerciseSetItem, unit: WeightUnit): String {
        val isTimedOnly = (set.reps == null || set.reps <= 0) &&
            set.durationSeconds != null && set.durationSeconds > 0.0
        if (isTimedOnly && (set.weightGrams == null || set.weightGrams <= 0.0)) {
            return context.getString(R.string.bodyweight_label)
        }
        return formatWeight(context, set.weightGrams, unit)
    }

    private fun formatCompactDecimal(value: Double): String {
        val rounded = (value * 10.0).roundToInt() / 10.0
        return if (abs(rounded - rounded.roundToInt()) < 0.05) {
            rounded.roundToInt().toString()
        } else {
            String.format(Locale.getDefault(), "%.1f", rounded)
        }
    }
}
