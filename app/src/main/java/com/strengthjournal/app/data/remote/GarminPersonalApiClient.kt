package com.strengthjournal.app.data.remote

import android.util.Base64
import com.strengthjournal.app.data.local.PreferencesRepository
import com.strengthjournal.app.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

data class RemoteWorkoutSummary(
    val activityId: Long,
    val routineName: String,
    val startTimeEpochMs: Long,
    val durationSeconds: Double
)

data class RemoteGarminActivity(
    val activityId: Long,
    val activityName: String,
    val activityTypeKey: String,
    val isStrength: Boolean,
    val startTimeEpochMs: Long,
    val durationSeconds: Double,
    val distanceMeters: Double?,
    val averageSpeedMps: Double?,
    val averageHr: Int?,
    val maxHr: Int?,
    val elevationGainMeters: Double?,
    val calories: Int?
)

data class RemoteExerciseSet(
    val isRest: Boolean,
    val category: String?,
    val name: String?,
    val reps: Int?,
    val weightGrams: Double?,
    val durationSeconds: Double?
)

sealed interface ExerciseSetsFetchResult {
    data class Success(val sets: List<RemoteExerciseSet>) : ExerciseSetsFetchResult
    data class Unavailable(val reason: String) : ExerciseSetsFetchResult
}

sealed class GarminApiException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class Unauthorized(message: String) : GarminApiException(message)
    class Forbidden(message: String) : GarminApiException(message)
    class Network(message: String, cause: Throwable? = null) : GarminApiException(message, cause)
    class Server(val code: Int, message: String) : GarminApiException(message)
}

class GarminPersonalApiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    private class CachedToken(
        val apiKeyDigest: ByteArray,
        val bearerToken: String,
        val expiresAtEpochMs: Long
    )

    @Volatile
    private var cachedToken: CachedToken? = null

    fun invalidateCachedToken() {
        cachedToken = null
    }

    suspend fun testConnection(apiKey: String) = withContext(Dispatchers.IO) {
        invalidateCachedToken()
        exchangeToken(apiKey)
    }

    suspend fun fetchAllActivitiesSince(
        apiKey: String,
        sinceEpochMs: Long,
        defaultRoutineName: String,
        defaultActivityName: String,
        knownActivityIds: Set<Long> = emptySet(),
        stopOnAllKnownPage: Boolean = false
    ): List<RemoteGarminActivity> = withContext(Dispatchers.IO) {
        val results = ArrayList<RemoteGarminActivity>()
        val seenAcrossPages = HashSet<Long>()
        var start = 0
        val pageSize = 20
        val maxPages = 500 // 10,000 activities safety guard

        for (page in 0 until maxPages) {
            val url = "$BASE_URL/activitylist-service/activities/search/activities" +
                "?start=$start&limit=$pageSize"
            val body = executeAuthorizedGetString(apiKey, url)
            val activitiesArray = parseActivitiesArray(body)
            AppLog.d(TAG, "Fetched activities page=$page start=$start count=${activitiesArray.length()}")
            if (activitiesArray.length() == 0) break

            var reachedBeforeStartDate = false
            var newIdsOnThisPage = 0
            var parsedValidCount = 0
            var allKnownOnThisPage = true

            for (i in 0 until activitiesArray.length()) {
                val obj = activitiesArray.optJSONObject(i) ?: continue
                val parsed = parseRemoteGarminActivity(obj, defaultRoutineName, defaultActivityName) ?: continue
                parsedValidCount++

                if (seenAcrossPages.add(parsed.activityId)) {
                    newIdsOnThisPage++
                }
                if (parsed.activityId !in knownActivityIds) {
                    allKnownOnThisPage = false
                }
                if (parsed.startTimeEpochMs < sinceEpochMs) {
                    reachedBeforeStartDate = true
                    continue
                }
                results.add(parsed)
            }

            if (newIdsOnThisPage == 0) {
                AppLog.w(TAG, "Stopping activity paging at page=$page: duplicate page detected")
                break
            }
            if (stopOnAllKnownPage && parsedValidCount > 0 && allKnownOnThisPage) {
                AppLog.d(TAG, "Stopping activity paging at page=$page: all activities on page already known")
                break
            }
            if (reachedBeforeStartDate || activitiesArray.length() < pageSize) break
            start += pageSize
        }

        AppLog.d(
            TAG,
            "Found ${results.size} total activities (${results.count { it.isStrength }} strength) since $sinceEpochMs"
        )
        results
    }

    suspend fun fetchActivitySummary(
        apiKey: String,
        activityId: Long,
        defaultRoutineName: String
    ): RemoteWorkoutSummary? = withContext(Dispatchers.IO) {
        val url = "$BASE_URL/activity-service/activity/$activityId"
        val body = executeAuthorizedGetString(apiKey, url)
        val obj = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext null
        parseActivityDetailAsSummary(obj, activityId, defaultRoutineName)
    }

    suspend fun fetchExerciseSets(
        apiKey: String,
        activityId: Long
    ): ExerciseSetsFetchResult = withContext(Dispatchers.IO) {
        // 1. Primary on Garmin Personal API: Raw .FIT (or zipped .FIT) via /download-service/files/activity/{id}
        val fitEndpoint = "$BASE_URL/download-service/files/activity/$activityId"
        val fitBytes = executeAuthorizedGetBytesOrNull(apiKey, fitEndpoint)
        var fitConfirmedEmpty = false
        var failureReason = "FIT file not available"

        if (fitBytes != null && fitBytes.isNotEmpty()) {
            when (val fitResult = FitStrengthParser.parseSetsFromActivityFile(fitBytes)) {
                is FitParseResult.Success -> {
                    AppLog.d(
                        TAG,
                        "Activity $activityId: parsed ${fitResult.sets.size} active sets from .FIT (${fitBytes.size} bytes)"
                    )
                    if (fitResult.sets.isNotEmpty()) {
                        return@withContext ExerciseSetsFetchResult.Success(fitResult.sets)
                    }
                    fitConfirmedEmpty = true
                }
                is FitParseResult.Failure -> {
                    failureReason = fitResult.reason
                    AppLog.w(TAG, "Activity $activityId: FIT parse failed (${fitResult.reason})")
                }
            }
        }

        // 2. Fallback (or manual-edit check when FIT had 0 sets): Embedded exerciseSets inside /activity-service/activity/{id}
        val detailEndpoint = "$BASE_URL/activity-service/activity/$activityId"
        val detailResponse = executeAuthorizedGetStringOrNull(apiKey, detailEndpoint)
        if (!detailResponse.isNullOrBlank()) {
            val parsedFromJson = parseExerciseSetsJsonIfPresent(detailResponse)
            if (parsedFromJson != null) {
                AppLog.d(TAG, "Activity $activityId: parsed ${parsedFromJson.size} sets from /activity detail JSON")
                return@withContext ExerciseSetsFetchResult.Success(parsedFromJson)
            }
        }

        if (fitConfirmedEmpty) {
            return@withContext ExerciseSetsFetchResult.Success(emptyList())
        }

        AppLog.w(TAG, "Activity $activityId: exercise sets unavailable ($failureReason)")
        ExerciseSetsFetchResult.Unavailable(failureReason)
    }

    private fun getValidBearerToken(apiKey: String): String {
        val now = System.currentTimeMillis()
        val keyDigest = sha256(apiKey)
        val current = cachedToken
        if (current != null &&
            current.apiKeyDigest.contentEquals(keyDigest) &&
            now < current.expiresAtEpochMs - 60_000L
        ) {
            return current.bearerToken
        }
        return exchangeToken(apiKey)
    }

    private fun exchangeToken(apiKey: String): String {
        val cleanKey = PreferencesRepository.sanitizeAndValidateApiKey(apiKey)
            ?: throw GarminApiException.Unauthorized("Invalid API key characters")

        val request = Request.Builder()
            .url("$BASE_URL/personalapitoken-service/personal-api/personal-api-key/token")
            .header("Authorization", "ApiKey $cleanKey")
            .header("Accept", "application/json, text/plain")
            .post("".toRequestBody(null))
            .build()

        val response = try {
            httpClient.newCall(request).execute()
        } catch (e: IOException) {
            throw GarminApiException.Network("Network error", e)
        }

        response.use { resp ->
            val rawBody = resp.body?.string().orEmpty().trim()
            if (resp.code == 401 || resp.code == 403) {
                throw GarminApiException.Unauthorized("HTTP ${resp.code}")
            }
            if (!resp.isSuccessful) {
                AppLog.w(TAG, "POST token -> HTTP ${resp.code}: ${rawBody.take(200)}")
                throw GarminApiException.Server(resp.code, "HTTP ${resp.code}")
            }

            val token = extractTokenString(rawBody)
            if (token.isBlank()) {
                throw GarminApiException.Server(resp.code, "Empty token returned")
            }

            val expiryMs = extractJwtExpiryEpochMs(token)
                ?: (System.currentTimeMillis() + TimeUnit.HOURS.toMillis(12))

            cachedToken = CachedToken(
                apiKeyDigest = sha256(cleanKey),
                bearerToken = token,
                expiresAtEpochMs = expiryMs
            )
            return token
        }
    }

    private fun executeAuthorizedGetString(apiKey: String, url: String): String {
        return executeAuthorized(apiKey, url, acceptHeader = "application/json, */*") { bodyBytes ->
            bodyBytes.toString(Charsets.UTF_8)
        }
    }

    private fun executeAuthorizedGetStringOrNull(apiKey: String, url: String): String? {
        return try {
            executeAuthorizedGetString(apiKey, url)
        } catch (e: GarminApiException.Server) {
            if (e.code in setOf(204, 400, 404)) {
                AppLog.d(TAG, "Optional endpoint returned HTTP ${e.code} for $url")
                null
            } else {
                throw e
            }
        }
    }

    private fun executeAuthorizedGetBytesOrNull(apiKey: String, url: String): ByteArray? {
        return try {
            executeAuthorized(apiKey, url, acceptHeader = "*/*") { it }
        } catch (e: GarminApiException.Server) {
            if (e.code in setOf(204, 400, 404)) {
                AppLog.d(TAG, "Optional binary endpoint returned HTTP ${e.code} for $url")
                null
            } else {
                throw e
            }
        }
    }

    private fun <T> executeAuthorized(
        apiKey: String,
        url: String,
        acceptHeader: String,
        mapper: (ByteArray) -> T
    ): T {
        var token = getValidBearerToken(apiKey)
        repeat(2) { attempt ->
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .header("Accept", acceptHeader)
                .get()
                .build()

            val response = try {
                httpClient.newCall(request).execute()
            } catch (e: IOException) {
                throw GarminApiException.Network("Network error", e)
            }

            response.use { resp ->
                if (resp.code == 401 && attempt == 0) {
                    invalidateCachedToken()
                    token = exchangeToken(apiKey)
                    return@use
                }
                if (resp.code == 401) {
                    val errPreview = resp.body?.string().orEmpty().take(200)
                    AppLog.w(TAG, "GET $url -> HTTP 401: $errPreview")
                    throw GarminApiException.Unauthorized("HTTP 401")
                }
                if (resp.code == 403) {
                    val errPreview = resp.body?.string().orEmpty().take(200)
                    AppLog.w(TAG, "GET $url -> HTTP 403: $errPreview")
                    throw GarminApiException.Forbidden("HTTP 403")
                }
                if (!resp.isSuccessful) {
                    val errPreview = resp.body?.string().orEmpty().take(200)
                    AppLog.w(TAG, "GET $url -> HTTP ${resp.code}: $errPreview")
                    throw GarminApiException.Server(resp.code, "HTTP ${resp.code}")
                }
                val bytes = resp.body?.bytes() ?: ByteArray(0)
                return mapper(bytes)
            }
        }
        throw GarminApiException.Unauthorized("Authentication failed")
    }

    private fun extractTokenString(rawBody: String): String {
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

    private fun extractJwtExpiryEpochMs(jwt: String): Long? {
        return try {
            val parts = jwt.split(".")
            if (parts.size < 2) return null
            val payloadBytes = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
            val payloadJson = JSONObject(String(payloadBytes, Charsets.UTF_8))
            val expSeconds = payloadJson.optLong("exp", -1L)
            if (expSeconds > 0L) expSeconds * 1000L else null
        } catch (_: Exception) {
            null
        }
    }

    private fun parseActivitiesArray(rawBody: String): JSONArray {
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

    private fun extractActivityTypeKey(obj: JSONObject): String {
        val typeObj = obj.optJSONObject("activityType")
        return typeObj?.optString("typeKey", "")
            ?.ifBlank { obj.optString("activityTypeKey", "") }
            ?.trim()
            ?.lowercase()
            .orEmpty()
    }

    private fun isStrengthTypeKey(typeKey: String): Boolean {
        if (typeKey.isEmpty()) return false
        return typeKey == "strength_training" || typeKey.contains("strength")
    }

    private fun parseRemoteGarminActivity(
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

    private fun parseActivityDetailAsSummary(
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

    private fun parseTimestampEpochMs(obj: JSONObject): Long? {
        val beginTs = obj.optLong("beginTimestamp", -1L)
        if (beginTs > 0L) return beginTs

        for (key in listOf("startTimeGMT", "startTimeUtc", "startTime")) {
            val raw = obj.optString(key, "").trim()
            if (raw.isEmpty()) continue
            parseIsoOrGarminGmt(raw)?.let { return it }
        }
        return null
    }

    private fun parseIsoOrGarminGmt(raw: String): Long? {
        runCatching { return Instant.parse(raw).toEpochMilli() }
        val normalized = raw.replace(' ', 'T')
        runCatching { return Instant.parse(if (normalized.endsWith("Z")) normalized else "${normalized}Z").toEpochMilli() }
        for (formatter in GARMIN_GMT_FORMATTERS) {
            runCatching {
                return LocalDateTime.parse(normalized.removeSuffix("Z"), formatter)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()
            }
        }
        return null
    }

    private fun parseExerciseSetsJsonIfPresent(rawBody: String): List<RemoteExerciseSet>? {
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

    private fun sha256(value: String): ByteArray {
        return MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
    }

    companion object {
        private const val TAG = "GarminApi"
        private const val BASE_URL = "https://personal.connectapi.garmin.com"
        private val GARMIN_GMT_FORMATTERS = listOf(
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.S"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS")
        )
    }
}
