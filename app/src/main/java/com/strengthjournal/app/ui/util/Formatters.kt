package com.strengthjournal.app.ui.util

import android.content.Context
import com.strengthjournal.app.R
import com.strengthjournal.app.domain.model.DistanceUnit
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
    private const val METERS_PER_KM = 1000.0
    private const val METERS_PER_MILE = 1609.344
    private const val FEET_PER_METER = 3.28084

    private class LocaleFormatters(val locale: Locale) {
        val shortDate: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", locale)
        val monthDay: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", locale)
        val shortMonth: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM", locale)
        val yearOnly: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy", locale)
        val workoutHeaderDate: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", locale)
        val dateTime: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy · HH:mm", locale)
    }

    @Volatile
    private var cachedLocaleFormatters: LocaleFormatters? = null

    private fun localeFormatters(): LocaleFormatters {
        val currentLocale = Locale.getDefault()
        val cached = cachedLocaleFormatters
        if (cached != null && cached.locale == currentLocale) {
            return cached
        }
        return LocaleFormatters(currentLocale).also { cachedLocaleFormatters = it }
    }

    fun formatShortDate(epochMs: Long): String {
        return Instant.ofEpochMilli(epochMs)
            .atZone(ZoneId.systemDefault())
            .format(localeFormatters().shortDate)
    }

    fun formatWorkoutDate(epochMs: Long): String {
        return Instant.ofEpochMilli(epochMs)
            .atZone(ZoneId.systemDefault())
            .format(localeFormatters().workoutHeaderDate)
    }

    fun formatLocalDateHeader(date: LocalDate): String {
        return date.format(localeFormatters().workoutHeaderDate)
    }

    fun formatWeekRange(monday: LocalDate, sunday: LocalDate, currentYear: Int): String {
        val formatters = localeFormatters()
        val locale = formatters.locale
        val monMonth = monday.format(formatters.shortMonth).uppercase(locale)
        val sunMonth = sunday.format(formatters.shortMonth).uppercase(locale)
        val sameMonth = monday.month == sunday.month && monday.year == sunday.year
        val includeYear = monday.year != currentYear || sunday.year != currentYear

        return when {
            sameMonth && !includeYear -> "${monday.dayOfMonth} - ${sunday.dayOfMonth} $sunMonth"
            sameMonth && includeYear -> "${monday.dayOfMonth} - ${sunday.dayOfMonth} $sunMonth ${sunday.year}"
            monday.year != sunday.year ->
                "${monday.dayOfMonth} $monMonth ${monday.year} - ${sunday.dayOfMonth} $sunMonth ${sunday.year}"
            includeYear ->
                "${monday.dayOfMonth} $monMonth - ${sunday.dayOfMonth} $sunMonth ${sunday.year}"
            else -> "${monday.dayOfMonth} $monMonth - ${sunday.dayOfMonth} $sunMonth"
        }
    }

    fun formatWeeklyDuration(context: Context, totalSeconds: Double): String {
        val totalMinutes = (totalSeconds / 60.0).roundToInt().coerceAtLeast(0)
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return context.getString(R.string.weekly_duration_format, hours, mins)
    }

    fun formatWeeklyDistance(
        context: Context,
        totalDistanceMeters: Double,
        unit: DistanceUnit
    ): String? {
        if (totalDistanceMeters <= 0.0) return null
        val value = when (unit) {
            DistanceUnit.KM -> totalDistanceMeters / METERS_PER_KM
            DistanceUnit.MI -> totalDistanceMeters / METERS_PER_MILE
        }
        val tenths = (value * 10.0).roundToInt()
        if (tenths <= 0) return null
        val formatted = String.format(Locale.getDefault(), "%.1f", tenths / 10.0)
        return when (unit) {
            DistanceUnit.KM -> context.getString(R.string.distance_km_format, formatted)
            DistanceUnit.MI -> context.getString(R.string.distance_mi_format, formatted)
        }
    }

    fun formatActivityDuration(context: Context, durationSeconds: Double): String {
        val totalSec = durationSeconds.roundToInt().coerceAtLeast(0)
        val hours = totalSec / 3600
        val mins = (totalSec % 3600) / 60
        val secs = totalSec % 60
        return when {
            hours > 0 -> context.getString(R.string.activity_duration_hms_format, hours, mins, secs)
            mins > 0 -> context.getString(R.string.activity_duration_ms_format, mins, secs)
            else -> context.getString(R.string.duration_seconds_format, secs.coerceAtLeast(1))
        }
    }

    fun formatDistance(context: Context, distanceMeters: Double, unit: DistanceUnit): String {
        val value = when (unit) {
            DistanceUnit.KM -> distanceMeters / METERS_PER_KM
            DistanceUnit.MI -> distanceMeters / METERS_PER_MILE
        }
        val formatted = if (value < 10.0) {
            String.format(Locale.getDefault(), "%.2f", value)
        } else {
            String.format(Locale.getDefault(), "%.1f", value)
        }
        return when (unit) {
            DistanceUnit.KM -> context.getString(R.string.distance_km_format, formatted)
            DistanceUnit.MI -> context.getString(R.string.distance_mi_format, formatted)
        }
    }

    fun formatPace(context: Context, averageSpeedMps: Double, unit: DistanceUnit): String? {
        if (averageSpeedMps <= 0.05) return null
        val metersPerUnit = when (unit) {
            DistanceUnit.KM -> METERS_PER_KM
            DistanceUnit.MI -> METERS_PER_MILE
        }
        val secondsPerUnit = (metersPerUnit / averageSpeedMps).roundToInt()
        if (secondsPerUnit <= 0 || secondsPerUnit > 3600 * 3) return null
        val mins = secondsPerUnit / 60
        val secs = secondsPerUnit % 60
        return when (unit) {
            DistanceUnit.KM -> context.getString(R.string.pace_km_format, mins, secs)
            DistanceUnit.MI -> context.getString(R.string.pace_mi_format, mins, secs)
        }
    }

    fun formatSpeed(context: Context, averageSpeedMps: Double, unit: DistanceUnit): String? {
        if (averageSpeedMps <= 0.05) return null
        val value = when (unit) {
            DistanceUnit.KM -> averageSpeedMps * 3.6
            DistanceUnit.MI -> averageSpeedMps * 2.23693629
        }
        val formatted = String.format(Locale.getDefault(), "%.1f", value)
        return when (unit) {
            DistanceUnit.KM -> context.getString(R.string.speed_kmh_format, formatted)
            DistanceUnit.MI -> context.getString(R.string.speed_mph_format, formatted)
        }
    }

    fun formatElevation(context: Context, elevationGainMeters: Double, unit: DistanceUnit): String {
        return when (unit) {
            DistanceUnit.KM -> context.getString(R.string.elevation_m_format, elevationGainMeters.roundToInt())
            DistanceUnit.MI -> context.getString(
                R.string.elevation_ft_format,
                (elevationGainMeters * FEET_PER_METER).roundToInt()
            )
        }
    }

    fun formatDateTime(epochMs: Long): String {
        return Instant.ofEpochMilli(epochMs)
            .atZone(ZoneId.systemDefault())
            .format(localeFormatters().dateTime)
    }

    fun formatExerciseDirectoryDate(
        epochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val formatters = localeFormatters()
        val date = Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate()
        val twelveMonthsAgo = LocalDate.now(zoneId).minusMonths(12)
        return if (date.isBefore(twelveMonthsAgo)) {
            date.format(formatters.yearOnly)
        } else {
            date.format(formatters.monthDay)
        }
    }

    fun formatStorageSize(context: Context, bytes: Long): String {
        val safeBytes = bytes.coerceAtLeast(0L)
        return when {
            safeBytes < 1024L -> context.getString(R.string.storage_size_kb_format, 1)
            safeBytes < 1024L * 1024L -> {
                val kb = ((safeBytes + 512L) / 1024L).coerceAtLeast(1L).toInt()
                context.getString(R.string.storage_size_kb_format, kb)
            }
            else -> {
                val mb = safeBytes.toDouble() / (1024.0 * 1024.0)
                val formatted = String.format(Locale.getDefault(), "%.1f", mb)
                context.getString(R.string.storage_size_mb_format, formatted)
            }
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
