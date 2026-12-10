package com.strengthjournal.app.data.remote

import com.strengthjournal.app.data.local.PreferencesRepository
import com.strengthjournal.app.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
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
            val activitiesArray = GarminJsonParser.parseActivitiesArray(body)
            AppLog.d(TAG, "Fetched activities page=$page start=$start count=${activitiesArray.length()}")
            if (activitiesArray.length() == 0) break

            var reachedBeforeStartDate = false
            var newIdsOnThisPage = 0
            var parsedValidCount = 0
            var allKnownOnThisPage = true

            for (i in 0 until activitiesArray.length()) {
                val obj = activitiesArray.optJSONObject(i) ?: continue
                val parsed = GarminJsonParser.parseRemoteGarminActivity(
                    obj = obj,
                    defaultRoutineName = defaultRoutineName,
                    defaultActivityName = defaultActivityName
                ) ?: continue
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
        GarminJsonParser.parseActivityDetailAsSummary(obj, activityId, defaultRoutineName)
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
            val parsedFromJson = GarminJsonParser.parseExerciseSetsJsonIfPresent(detailResponse)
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

            val token = GarminJsonParser.extractTokenString(rawBody)
            if (token.isBlank()) {
                throw GarminApiException.Server(resp.code, "Empty token returned")
            }

            val expiryMs = GarminJsonParser.extractJwtExpiryEpochMs(token)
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

    private fun sha256(value: String): ByteArray {
        return MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
    }

    companion object {
        private const val TAG = "GarminApi"
        private const val BASE_URL = "https://personal.connectapi.garmin.com"
    }
}
