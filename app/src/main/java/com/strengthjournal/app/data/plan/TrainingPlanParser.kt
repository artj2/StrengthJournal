package com.strengthjournal.app.data.plan

import com.strengthjournal.app.domain.model.PlanDay
import com.strengthjournal.app.domain.model.PlanHeartRateConfig
import com.strengthjournal.app.domain.model.PlanHeartRateTarget
import com.strengthjournal.app.domain.model.PlanHeartRateZone
import com.strengthjournal.app.domain.model.PlanUnits
import com.strengthjournal.app.domain.model.PlannedExercise
import com.strengthjournal.app.domain.model.PlannedExerciseLevel
import com.strengthjournal.app.domain.model.PlannedStep
import com.strengthjournal.app.domain.model.PlannedWorkout
import com.strengthjournal.app.domain.model.TrainingPlanWeek
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale

sealed interface PlanParseResult {
    data class Success(val week: TrainingPlanWeek, val normalizedJson: String) : PlanParseResult
    data class Error(val reason: PlanParseError) : PlanParseResult
}

enum class PlanParseError {
    EMPTY_INPUT,
    INVALID_JSON,
    MISSING_WEEK_OR_DATES,
    NO_DAYS
}

/**
 * Pure-Kotlin parser for weekly training plan JSON pasted from the clipboard.
 * Handles polymorphic JSON fields (e.g. `levels` as strings or `{level, exercises}` objects,
 * `repsInReserve` as string or number, nested `repeat` workout steps, and arbitrary HR zones).
 */
object TrainingPlanParser {

    fun parse(
        rawInput: String,
        completedWorkoutIds: Set<String> = emptySet(),
        importedAtEpochMs: Long = 0L
    ): PlanParseResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return PlanParseResult.Error(PlanParseError.EMPTY_INPUT)
        }

        val root = try {
            JSONObject(trimmed)
        } catch (_: Exception) {
            return PlanParseResult.Error(PlanParseError.INVALID_JSON)
        }

        val weekObj = root.optJSONObject("week")
            ?: return PlanParseResult.Error(PlanParseError.MISSING_WEEK_OR_DATES)

        val daysArray = root.optJSONArray("days")
        if (daysArray == null || daysArray.length() == 0) {
            return PlanParseResult.Error(PlanParseError.NO_DAYS)
        }

        val days = ArrayList<PlanDay>(daysArray.length())
        for (i in 0 until daysArray.length()) {
            val dayObj = daysArray.optJSONObject(i) ?: continue
            parseDay(dayObj, i)?.let { days.add(it) }
        }
        if (days.isEmpty()) {
            return PlanParseResult.Error(PlanParseError.NO_DAYS)
        }

        val startDate = weekObj.optNonBlankString("startDate") ?: days.first().date
        val endDate = weekObj.optNonBlankString("endDate") ?: days.last().date
        if (startDate.isBlank() || endDate.isBlank()) {
            return PlanParseResult.Error(PlanParseError.MISSING_WEEK_OR_DATES)
        }

        val planName = root.optNonBlankString("plan") ?: ""
        val title = weekObj.optNonBlankString("title") ?: "$startDate – $endDate"
        val phase = weekObj.optNonBlankString("phase")
        val focus = weekObj.optNonBlankString("focus")
        val plannedRunningKm = weekObj.optNonNegativeDouble("plannedRunningKm")
        val longestRunKm = weekObj.optNonNegativeDouble("longestRunKm")
        val hikeHours = weekObj.optNonNegativeDouble("hikeHours")

        val unitsObj = root.optJSONObject("units")
        val units = PlanUnits(
            distance = unitsObj?.optNonBlankString("distance") ?: "km",
            weight = unitsObj?.optNonBlankString("weight") ?: "kg",
            heartRate = unitsObj?.optNonBlankString("heartRate") ?: "bpm",
            time = unitsObj?.optNonBlankString("time") ?: "seconds"
        )

        val notes = parseStringList(root.optJSONArray("notes"))
        val heartRate = root.optJSONObject("heartRate")?.let { parseHeartRateConfig(it) }

        val weekKey = buildWeekKey(startDate, endDate)
        val parsedWeek = TrainingPlanWeek(
            weekKey = weekKey,
            planName = planName,
            title = title,
            phase = phase,
            startDate = startDate,
            endDate = endDate,
            focus = focus,
            plannedRunningKm = plannedRunningKm,
            longestRunKm = longestRunKm,
            hikeHours = hikeHours,
            units = units,
            notes = notes,
            heartRate = heartRate,
            days = days,
            completedWorkoutIds = completedWorkoutIds,
            importedAtEpochMs = importedAtEpochMs
        )

        return PlanParseResult.Success(week = parsedWeek, normalizedJson = trimmed)
    }

    fun buildWeekKey(startDate: String, endDate: String): String = "${startDate.trim()}_${endDate.trim()}"

    fun buildWorkoutId(dayDate: String, indexInDay: Int): String = "$dayDate#$indexInDay"

    fun encodeCompletedIds(ids: Set<String>): String =
        ids.filter { it.isNotBlank() }.sorted().joinToString(",")

    fun decodeCompletedIds(csv: String): Set<String> =
        csv.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    fun parseLocalDateOrNull(isoDate: String): LocalDate? =
        runCatching { LocalDate.parse(isoDate.trim()) }.getOrNull()

    private fun parseDay(obj: JSONObject, fallbackIndex: Int): PlanDay? {
        val date = obj.optNonBlankString("date") ?: "day-${fallbackIndex + 1}"
        val weekday = obj.optNonBlankString("weekday")
            ?: parseLocalDateOrNull(date)?.dayOfWeek?.name
                ?.lowercase(Locale.US)
                ?.replaceFirstChar { it.titlecase(Locale.US) }
            ?: ""

        val workoutsArray = obj.optJSONArray("workouts")
        val workouts = ArrayList<PlannedWorkout>()
        if (workoutsArray != null) {
            for (i in 0 until workoutsArray.length()) {
                val wObj = workoutsArray.optJSONObject(i) ?: continue
                workouts.add(parseWorkout(wObj, date, i))
            }
        }
        return PlanDay(
            date = date,
            weekday = weekday,
            workouts = workouts
        )
    }

    private fun parseWorkout(obj: JSONObject, dayDate: String, indexInDay: Int): PlannedWorkout {
        val type = obj.optNonBlankString("type")?.lowercase(Locale.US) ?: "other"
        val session = obj.optNonBlankString("session")
        val name = obj.optNonBlankString("name")
            ?: type.replaceFirstChar { it.titlecase(Locale.US) }
        val description = obj.optNonBlankString("description")
        val distanceKm = obj.optPositiveDouble("distanceKm")
        val durationMin = obj.optPositiveDouble("durationMin")
        val durationHours = obj.optPositiveDouble("durationHours")
        val heartRate = obj.optJSONObject("heartRate")?.let { parseHeartRateTarget(it) }
        val restGuidance = obj.optNonBlankString("rest")
        val progressionGuidance = obj.optNonBlankString("progression")
        val steps = parseSteps(obj.optJSONArray("steps"))
        val exercises = parseExercises(obj.optJSONArray("exercises"))

        return PlannedWorkout(
            id = buildWorkoutId(dayDate, indexInDay),
            dayDate = dayDate,
            indexInDay = indexInDay,
            type = type,
            session = session,
            name = name,
            description = description,
            distanceKm = distanceKm,
            durationMin = durationMin,
            durationHours = durationHours,
            heartRate = heartRate,
            restGuidance = restGuidance,
            progressionGuidance = progressionGuidance,
            steps = steps,
            exercises = exercises
        )
    }

    private fun parseSteps(array: JSONArray?): List<PlannedStep> {
        if (array == null || array.length() == 0) return emptyList()
        val result = ArrayList<PlannedStep>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val stepType = obj.optNonBlankString("step")?.lowercase(Locale.US) ?: "step"
            result.add(
                PlannedStep(
                    stepType = stepType,
                    distanceKm = obj.optPositiveDouble("distanceKm"),
                    durationSec = obj.optPositiveInt("durationSec"),
                    intensity = obj.optNonBlankString("intensity"),
                    heartRate = obj.optJSONObject("heartRate")?.let { parseHeartRateTarget(it) },
                    description = obj.optNonBlankString("description"),
                    repeatCount = obj.optPositiveInt("count"),
                    subSteps = parseSteps(obj.optJSONArray("steps"))
                )
            )
        }
        return result
    }

    private fun parseExercises(array: JSONArray?): List<PlannedExercise> {
        if (array == null || array.length() == 0) return emptyList()
        val result = ArrayList<PlannedExercise>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val order = obj.optPositiveInt("order") ?: (i + 1)
            val name = obj.optNonBlankString("name") ?: continue

            result.add(
                PlannedExercise(
                    order = order,
                    name = name,
                    sets = obj.optPositiveInt("sets"),
                    repsText = obj.optAnyScalarAsString("reps"),
                    repsPer = obj.optNonBlankString("repsPer"),
                    weightKg = obj.optPositiveDouble("weightKg"),
                    load = obj.optNonBlankString("load"),
                    tempo = obj.optNonBlankString("tempo"),
                    split = obj.optNonBlankString("split"),
                    repsInReserve = obj.optAnyScalarAsString("repsInReserve"),
                    restSec = obj.optPositiveInt("restSec"),
                    prescription = obj.optNonBlankString("prescription"),
                    cue = obj.optNonBlankString("cue"),
                    how = obj.optNonBlankString("how"),
                    dose = obj.optNonBlankString("dose"),
                    levels = parseExerciseLevels(obj.optJSONArray("levels"))
                )
            )
        }
        return result.sortedBy { it.order }
    }

    private fun parseExerciseLevels(array: JSONArray?): List<PlannedExerciseLevel> {
        if (array == null || array.length() == 0) return emptyList()
        val result = ArrayList<PlannedExerciseLevel>(array.length())
        for (i in 0 until array.length()) {
            val raw = array.opt(i) ?: continue
            when (raw) {
                is String -> {
                    val cleaned = raw.trim()
                    if (cleaned.isNotEmpty()) {
                        result.add(PlannedExerciseLevel(label = null, text = cleaned))
                    }
                }
                is JSONObject -> {
                    val label = raw.optNonBlankString("level")
                    val text = raw.optNonBlankString("exercises")
                        ?: raw.optNonBlankString("description")
                        ?: raw.optNonBlankString("dose")
                    if (text != null) {
                        result.add(PlannedExerciseLevel(label = label, text = text))
                    }
                }
            }
        }
        return result
    }

    private fun parseHeartRateConfig(obj: JSONObject): PlanHeartRateConfig? {
        val maxEstimate = obj.optPositiveInt("maxEstimate")
        val zones = ArrayList<PlanHeartRateZone>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (key == "maxEstimate") continue
            val zoneObj = obj.optJSONObject(key) ?: continue
            val target = parseHeartRateTarget(zoneObj) ?: continue
            zones.add(
                PlanHeartRateZone(
                    key = key,
                    label = formatCamelCaseLabel(key),
                    target = target
                )
            )
        }
        if (maxEstimate == null && zones.isEmpty()) return null
        return PlanHeartRateConfig(maxEstimate = maxEstimate, zones = zones)
    }

    private fun parseHeartRateTarget(obj: JSONObject): PlanHeartRateTarget? {
        val minBpm = obj.optPositiveInt("minBpm")
        val maxBpm = obj.optPositiveInt("maxBpm")
        val note = obj.optNonBlankString("note")
        if (minBpm == null && maxBpm == null && note == null) return null
        return PlanHeartRateTarget(minBpm = minBpm, maxBpm = maxBpm, note = note)
    }

    private fun parseStringList(array: JSONArray?): List<String> {
        if (array == null || array.length() == 0) return emptyList()
        val list = ArrayList<String>(array.length())
        for (i in 0 until array.length()) {
            val value = array.optString(i, "").trim()
            if (value.isNotEmpty()) list.add(value)
        }
        return list
    }

    private fun formatCamelCaseLabel(key: String): String {
        val spaced = key.replace(Regex("([a-z])([A-Z])"), "$1 $2").replace('_', ' ').trim()
        return spaced.replaceFirstChar { it.titlecase(Locale.US) }
    }

    private fun JSONObject.optNonBlankString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val value = opt(key)
        if (value is JSONObject || value is JSONArray) return null
        return value?.toString()?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun JSONObject.optAnyScalarAsString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val value = opt(key)
        if (value is JSONObject || value is JSONArray) return null
        return value?.toString()?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun JSONObject.optPositiveInt(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        val v = optInt(key, -1)
        return if (v > 0) v else null
    }

    private fun JSONObject.optPositiveDouble(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val v = optDouble(key, Double.NaN)
        return if (!v.isNaN() && v > 0.0) v else null
    }

    private fun JSONObject.optNonNegativeDouble(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val v = optDouble(key, Double.NaN)
        return if (!v.isNaN() && v >= 0.0) v else null
    }
}
