package com.strengthjournal.app.data.remote

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Base64

/**
 * Pure-Kotlin JSON and timestamp parser for Garmin Connect Personal API responses.
 * Kept free of Android/OkHttp dependencies so all parsing logic is directly JVM unit-testable.
 */
object GarminJsonParser {

    private val GARMIN_GMT_FORMATTERS = listOf(
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.S"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS")
    )

    fun extractTokenString(rawBody: String): String {
        if (rawBody.startsWith("{")) {
            val json = runCatching { JSONObject(rawBody) }.getOrNull()
            if (json != null) {
                for (key in listOf("token", "access_token", "accessToken", "jwt")) {
                    val value = json.optString(key, "").trim()
                    if (value.isNotEmpty()) return value
                }
            }
        }
        return rawBody.trim().removeSurrounding("\"")
    }

    fun extractJwtExpiryEpochMs(jwt: String): Long? {
        return try {
            val parts = jwt.split(".")
            if (parts.size < 2) return null
            val payloadBytes = Base64.getUrlDecoder().decode(parts[1])
            val payloadJson = JSONObject(String(payloadBytes, Charsets.UTF_8))
            val expSeconds = payloadJson.optLong("exp", -1L)
            if (expSeconds > 0L) expSeconds * 1000L else null
        } catch (_: Exception) {
            null
        }
    }

    fun parseActivitiesArray(rawBody: String): JSONArray {
        val trimmed = rawBody.trim()
        if (trimmed.startsWith("[")) {
            return JSONArray(trimmed)
        }
        if (trimmed.startsWith("{")) {
            val obj = JSONObject(trimmed)
            obj.optJSONArray("activities")?.let { return it }
            obj.optJSONArray("activityList")?.let { return it }
            obj.optJSONArray("items")?.let { return it }
        }
        return JSONArray()
    }

    fun extractActivityTypeKey(obj: JSONObject): String {
        val typeObj = obj.optJSONObject("activityType")
        return typeObj?.optString("typeKey", "")
            ?.ifBlank { obj.optString("activityTypeKey", "") }
            ?.trim()
            ?.lowercase()
            .orEmpty()
    }

    fun isStrengthTypeKey(typeKey: String): Boolean {
        if (typeKey.isEmpty()) return false
        return typeKey == "strength_training" || typeKey.contains("strength")
    }

    fun parseRemoteGarminActivity(
        obj: JSONObject,
        defaultRoutineName: String,
        defaultActivityName: String
    ): RemoteGarminActivity? {
        val activityId = obj.optLong("activityId", -1L)
        if (activityId <= 0L) return null

        val typeKey = extractActivityTypeKey(obj).ifBlank { "other" }
        val isStrength = isStrengthTypeKey(typeKey)
        val fallbackName = if (isStrength) defaultRoutineName else defaultActivityName
        val name = obj.optString("activityName", "")
            .trim()
            .ifBlank { fallbackName }

        val startTimeEpochMs = parseTimestampEpochMs(obj) ?: return null
        val durationSeconds = obj.optDouble("duration", 0.0)
            .takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0

        val distanceMeters = obj.optDouble("distance", Double.NaN)
            .takeIf { !it.isNaN() && it > 0.0 }

        val rawAvgSpeed = obj.optDouble("averageSpeed", Double.NaN)
            .takeIf { !it.isNaN() && it > 0.0 }
        val averageSpeedMps = rawAvgSpeed ?: if (distanceMeters != null && durationSeconds > 0.0) {
            distanceMeters / durationSeconds
        } else {
            null
        }

        val averageHr = obj.optDouble("averageHR", Double.NaN)
            .takeIf { !it.isNaN() && it > 0.0 }
            ?.toInt()
        val maxHr = obj.optDouble("maxHR", Double.NaN)
            .takeIf { !it.isNaN() && it > 0.0 }
            ?.toInt()
        val elevationGainMeters = obj.optDouble("elevationGain", Double.NaN)
            .takeIf { !it.isNaN() && it > 0.0 }
        val calories = obj.optDouble("calories", Double.NaN)
            .takeIf { !it.isNaN() && it > 0.0 }
            ?.toInt()

        return RemoteGarminActivity(
            activityId = activityId,
            activityName = name,
            activityTypeKey = typeKey,
            isStrength = isStrength,
            startTimeEpochMs = startTimeEpochMs,
            durationSeconds = durationSeconds,
            distanceMeters = distanceMeters,
            averageSpeedMps = averageSpeedMps,
            averageHr = averageHr,
            maxHr = maxHr,
            elevationGainMeters = elevationGainMeters,
            calories = calories
        )
    }

    fun parseActivityDetailAsSummary(
        obj: JSONObject,
        fallbackActivityId: Long,
        defaultRoutineName: String
    ): RemoteWorkoutSummary? {
        val activityId = obj.optLong("activityId", fallbackActivityId)
        val summaryDto = obj.optJSONObject("summaryDTO")

        val routineName = obj.optString("activityName", "")
            .trim()
            .ifBlank { summaryDto?.optString("activityName", "")?.trim().orEmpty() }
            .ifBlank { defaultRoutineName }

        val startTimeEpochMs = parseTimestampEpochMs(obj)
            ?: summaryDto?.let { parseTimestampEpochMs(it) }
            ?: return null

        val durationSeconds = obj.optDouble("duration", Double.NaN)
            .takeIf { !it.isNaN() && it >= 0.0 }
            ?: summaryDto?.optDouble("duration", 0.0)?.takeIf { !it.isNaN() && it >= 0.0 }
            ?: 0.0

        return RemoteWorkoutSummary(
            activityId = activityId,
            routineName = routineName,
            startTimeEpochMs = startTimeEpochMs,
            durationSeconds = durationSeconds
        )
    }

    fun parseTimestampEpochMs(obj: JSONObject): Long? {
        val beginTs = obj.optLong("beginTimestamp", -1L)
        if (beginTs > 0L) return beginTs

        for (key in listOf("startTimeGMT", "startTimeUtc", "startTime")) {
            val raw = obj.optString(key, "").trim()
            if (raw.isEmpty()) continue
            parseIsoOrGarminGmt(raw)?.let { return it }
        }
        return null
    }

    fun parseIsoOrGarminGmt(raw: String): Long? {
        runCatching { return Instant.parse(raw).toEpochMilli() }
        val normalized = raw.replace(' ', 'T')
        runCatching {
            return Instant.parse(if (normalized.endsWith("Z")) normalized else "${normalized}Z").toEpochMilli()
        }
        for (formatter in GARMIN_GMT_FORMATTERS) {
            runCatching {
                return LocalDateTime.parse(normalized.removeSuffix("Z"), formatter)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()
            }
        }
        return null
    }

    fun parseExerciseSetsJsonIfPresent(rawBody: String): List<RemoteExerciseSet>? {
        val trimmed = rawBody.trim()
        val setsArray = when {
            trimmed.startsWith("[") -> runCatching { JSONArray(trimmed) }.getOrNull()
            trimmed.startsWith("{") -> {
                val root = runCatching { JSONObject(trimmed) }.getOrNull()
                if (root != null && root.has("exerciseSets") && !root.isNull("exerciseSets")) {
                    root.optJSONArray("exerciseSets")
                } else {
                    null
                }
            }
            else -> null
        } ?: return null

        if (setsArray.length() == 0) return emptyList()

        // Inspect all raw positive weights to distinguish Garmin's grams (e.g. 80000.0) vs kg (e.g. 80.0).
        val rawPositiveWeights = ArrayList<Double>()
        var explicitUnit: String? = null
        var inferredGramsFromVolume: Boolean? = null

        for (i in 0 until setsArray.length()) {
            val item = setsArray.optJSONObject(i) ?: continue
            val unitStr = item.optString("weightUnit", "")
                .ifBlank { item.optString("unitKey", "") }
                .lowercase()
            if (unitStr.isNotBlank()) explicitUnit = unitStr

            val w = item.optDouble("weight", Double.NaN)
            if (!w.isNaN() && w > 0.0) {
                rawPositiveWeights.add(w)
                val vol = item.optDouble("volume", Double.NaN)
                val reps = extractReps(item)
                if (!vol.isNaN() && vol > 0.0 && reps != null && reps > 0) {
                    val perRep = vol / reps
                    if (perRep > 0.0) {
                        val ratio = w / perRep
                        if (ratio in 800.0..1200.0) inferredGramsFromVolume = true
                        else if (ratio in 0.8..1.2) inferredGramsFromVolume = false
                    }
                }
            }
        }

        val weightsAreInGrams = when {
            explicitUnit?.contains("gram") == true && explicitUnit?.contains("kilo") != true -> true
            explicitUnit?.contains("kilo") == true -> false
            explicitUnit?.contains("pound") == true || explicitUnit == "lb" || explicitUnit == "lbs" -> false
            inferredGramsFromVolume != null -> inferredGramsFromVolume
            rawPositiveWeights.isEmpty() -> true
            else -> rawPositiveWeights.any { it >= 500.0 }
        }
        val weightsAreInPounds = explicitUnit?.contains("pound") == true ||
            explicitUnit == "lb" || explicitUnit == "lbs"

        val parsed = ArrayList<RemoteExerciseSet>(setsArray.length())
        for (i in 0 until setsArray.length()) {
            val item = setsArray.optJSONObject(i) ?: continue
            val setType = item.optString("setType", "ACTIVE").uppercase()
            val isRest = setType == "REST"

            val (category, name) = extractExerciseIdentity(item)
            val reps = extractReps(item)
            val rawWeight = item.optDouble("weight", Double.NaN)
            val weightGrams = if (!rawWeight.isNaN() && rawWeight > 0.0) {
                when {
                    weightsAreInPounds -> rawWeight * 453.59237
                    weightsAreInGrams -> rawWeight
                    else -> rawWeight * 1000.0
                }
            } else {
                null
            }

            val durationSec = item.optDouble("duration", Double.NaN)
                .takeIf { !it.isNaN() && it > 0.0 }

            parsed.add(
                RemoteExerciseSet(
                    isRest = isRest,
                    category = category,
                    name = name,
                    reps = reps,
                    weightGrams = weightGrams,
                    durationSeconds = durationSec
                )
            )
        }
        return parsed
    }

    private fun extractExerciseIdentity(item: JSONObject): Pair<String?, String?> {
        // Garmin Connect standard shape: exercises: [{ category, name, probability }]
        val exercises = item.optJSONArray("exercises")
        if (exercises != null && exercises.length() > 0) {
            var bestObj: JSONObject? = null
            var bestProb = -1.0
            for (j in 0 until exercises.length()) {
                val ex = exercises.optJSONObject(j) ?: continue
                val prob = ex.optDouble("probability", 100.0)
                if (bestObj == null || prob > bestProb) {
                    bestObj = ex
                    bestProb = prob
                }
            }
            if (bestObj != null) {
                val cat = bestObj.optString("category", "").ifBlank { null }
                val name = bestObj.optString("name", "").ifBlank { null }
                if (cat != null || name != null) {
                    return cat to name
                }
            }
        }

        // Flat JSON shape: exerciseCategory / exerciseName
        val flatCat = item.optString("exerciseCategory", "")
            .ifBlank { item.optString("category", "") }
            .ifBlank { null }
        val flatName = item.optString("exerciseName", "")
            .ifBlank { item.optString("name", "") }
            .ifBlank { null }
        return flatCat to flatName
    }

    private fun extractReps(item: JSONObject): Int? {
        for (key in listOf("repetitionCount", "reps", "repetitions")) {
            if (item.has(key) && !item.isNull(key)) {
                val value = item.optInt(key, -1)
                if (value > 0) return value
            }
        }
        return null
    }
}
