package com.strengthjournal.app.data.repository

import android.content.Context
import com.strengthjournal.app.R
import com.strengthjournal.app.data.local.ApiKeyLoadResult
import com.strengthjournal.app.data.local.PreferencesRepository
import com.strengthjournal.app.data.local.dao.StrengthJournalDao
import com.strengthjournal.app.data.local.entity.ExerciseMuscleOverrideEntity
import com.strengthjournal.app.data.local.entity.ExerciseNoteEntity
import com.strengthjournal.app.data.local.entity.ExerciseSetEntity
import com.strengthjournal.app.data.local.entity.GarminActivityEntity
import com.strengthjournal.app.data.local.entity.WorkoutEntity
import com.strengthjournal.app.data.local.entity.WorkoutNoteEntity
import com.strengthjournal.app.data.remote.ExerciseNameFormatter
import com.strengthjournal.app.data.remote.ExerciseSetsFetchResult
import com.strengthjournal.app.data.remote.GarminApiException
import com.strengthjournal.app.data.remote.GarminPersonalApiClient
import com.strengthjournal.app.data.remote.RemoteExerciseSet
import com.strengthjournal.app.domain.ActivityTypeVisuals
import com.strengthjournal.app.domain.ExerciseMuscleClassifier
import com.strengthjournal.app.domain.model.ApiKeyDuration
import com.strengthjournal.app.domain.model.DistanceUnit
import com.strengthjournal.app.domain.model.ExerciseBlock
import com.strengthjournal.app.domain.model.ExerciseDirectoryItem
import com.strengthjournal.app.domain.model.ExerciseHistorySession
import com.strengthjournal.app.domain.model.ExerciseSetItem
import com.strengthjournal.app.domain.model.HiddenWorkoutItem
import com.strengthjournal.app.domain.model.LastExerciseSessionStats
import com.strengthjournal.app.domain.model.MuscleGroup
import com.strengthjournal.app.domain.model.SyncRangePreset
import com.strengthjournal.app.domain.model.TrainingLogActivity
import com.strengthjournal.app.domain.model.UserPreferences
import com.strengthjournal.app.domain.model.WeightUnit
import com.strengthjournal.app.domain.model.WorkoutDetail
import com.strengthjournal.app.domain.model.WorkoutSummary
import com.strengthjournal.app.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

sealed interface SyncResult {
    data class Success(val addedCount: Int, val totalInRange: Int) : SyncResult
    data object AlreadyInProgress : SyncResult
    data object NoApiKey : SyncResult
    data object KeyInvalidated : SyncResult
    data object KeyTemporarilyLocked : SyncResult
    data object KeyExpiredOrInvalid : SyncResult
    data object AccessDenied : SyncResult
    data object RateLimited : SyncResult
    data class ServerError(val statusCode: Int) : SyncResult
    data object NetworkError : SyncResult
    data object UnexpectedError : SyncResult
}

sealed interface SingleActionResult {
    data object Success : SingleActionResult
    data object NoApiKey : SingleActionResult
    data object KeyInvalidated : SingleActionResult
    data object KeyTemporarilyLocked : SingleActionResult
    data object KeyExpiredOrInvalid : SingleActionResult
    data object AccessDenied : SingleActionResult
    data object SetsUnavailable : SingleActionResult
    data object SyncInProgress : SingleActionResult
    data object RateLimited : SingleActionResult
    data class ServerError(val statusCode: Int) : SingleActionResult
    data object NetworkError : SingleActionResult
    data object UnexpectedError : SingleActionResult
}

class StrengthJournalRepository(
    private val context: Context,
    private val dao: StrengthJournalDao,
    private val preferencesRepository: PreferencesRepository,
    private val apiClient: GarminPersonalApiClient
) {
    val userPreferences: Flow<UserPreferences> = preferencesRepository.userPreferencesFlow

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    fun observeTrainingLogActivities(): Flow<List<TrainingLogActivity>> {
        return combine(
            dao.observeVisibleWorkouts(),
            dao.observeGarminActivities()
        ) { visibleWorkouts, garminActivities ->
            val zone = ZoneId.systemDefault()
            val strengthItems = visibleWorkouts.map { item ->
                val distinctExerciseCount = item.sets.map { it.exerciseKey }.distinct().size
                TrainingLogActivity(
                    activityId = item.workout.garminActivityId,
                    name = item.workout.routineName,
                    rawTypeKey = "strength_training",
                    canonicalTypeKey = ActivityTypeVisuals.TYPE_STRENGTH,
                    isStrength = true,
                    startTimeEpochMs = item.workout.startTimeEpochMs,
                    localDate = Instant.ofEpochMilli(item.workout.startTimeEpochMs)
                        .atZone(zone)
                        .toLocalDate(),
                    durationSeconds = item.workout.durationSeconds,
                    exerciseCount = distinctExerciseCount
                )
            }
            val otherItems = garminActivities.map { act ->
                TrainingLogActivity(
                    activityId = act.garminActivityId,
                    name = act.activityName,
                    rawTypeKey = act.activityTypeKey,
                    canonicalTypeKey = ActivityTypeVisuals.canonicalize(act.activityTypeKey),
                    isStrength = false,
                    startTimeEpochMs = act.startTimeEpochMs,
                    localDate = Instant.ofEpochMilli(act.startTimeEpochMs)
                        .atZone(zone)
                        .toLocalDate(),
                    durationSeconds = act.durationSeconds,
                    distanceMeters = act.distanceMeters,
                    averageSpeedMps = act.averageSpeedMps,
                    averageHr = act.averageHr,
                    maxHr = act.maxHr,
                    elevationGainMeters = act.elevationGainMeters,
                    calories = act.calories
                )
            }
            (strengthItems + otherItems).sortedByDescending { it.startTimeEpochMs }
        }.flowOn(Dispatchers.Default)
    }

    fun observeVisibleWorkouts(): Flow<List<WorkoutSummary>> {
        return dao.observeVisibleWorkouts().map { list ->
            list.map { item ->
                val orderedSets = item.sets.sortedBy { it.setOrder }
                // Distinct exercise names in order of first appearance so every exercise is listed cleanly
                val seenKeys = LinkedHashSet<String>()
                val exerciseNames = ArrayList<String>()
                for (set in orderedSets) {
                    if (seenKeys.add(set.exerciseKey)) {
                        exerciseNames.add(set.exerciseName)
                    }
                }
                WorkoutSummary(
                    workoutId = item.workout.garminActivityId,
                    routineName = item.workout.routineName,
                    startTimeEpochMs = item.workout.startTimeEpochMs,
                    durationSeconds = item.workout.durationSeconds,
                    exerciseNames = exerciseNames,
                    hasNote = !item.note?.noteText.isNullOrBlank()
                )
            }
        }.flowOn(Dispatchers.Default)
    }

    fun observeWorkoutDetail(workoutId: Long): Flow<WorkoutDetail?> {
        return combine(
            dao.observeWorkoutDetail(workoutId),
            dao.observeExerciseNoteKeys()
        ) { detail, notedKeys ->
            if (detail == null) return@combine null
            val notedKeySet = notedKeys.toHashSet()
            val orderedSets = detail.sets.sortedBy { it.setOrder }
            val blocks = orderedSets
                .groupBy { it.blockIndex }
                .entries
                .sortedBy { it.key }
                .map { (blockIdx, sets) ->
                    val first = sets.first()
                    ExerciseBlock(
                        blockIndex = blockIdx,
                        exerciseKey = first.exerciseKey,
                        exerciseName = first.exerciseName,
                        sets = sets.map { it.toDomain() },
                        hasExerciseNote = first.exerciseKey in notedKeySet
                    )
                }

            WorkoutDetail(
                workoutId = detail.workout.garminActivityId,
                routineName = detail.workout.routineName,
                startTimeEpochMs = detail.workout.startTimeEpochMs,
                durationSeconds = detail.workout.durationSeconds,
                noteText = detail.note?.noteText?.takeIf { it.isNotBlank() },
                blocks = blocks
            )
        }.flowOn(Dispatchers.Default)
    }

    fun observeExerciseHistory(exerciseKey: String): Flow<List<ExerciseHistorySession>> {
        return dao.observeExerciseHistory(exerciseKey).map { rows ->
            val byWorkout = LinkedHashMap<Long, MutableList<com.strengthjournal.app.data.local.dao.ExerciseHistoryRow>>()
            for (row in rows) {
                byWorkout.getOrPut(row.workoutId) { ArrayList() }.add(row)
            }
            byWorkout.values.map { sessionRows ->
                val first = sessionRows.first()
                ExerciseHistorySession(
                    workoutId = first.workoutId,
                    routineName = first.routineName,
                    startTimeEpochMs = first.startTimeEpochMs,
                    sets = sessionRows.map { r ->
                        ExerciseSetItem(
                            id = r.setId,
                            setOrder = r.setOrder,
                            blockIndex = r.blockIndex,
                            exerciseKey = r.exerciseKey,
                            exerciseName = r.exerciseName,
                            reps = r.reps,
                            weightGrams = r.weightGrams,
                            durationSeconds = r.durationSeconds
                        )
                    }
                )
            }
        }.flowOn(Dispatchers.Default)
    }

    fun observeExerciseNote(exerciseKey: String): Flow<String?> {
        return dao.observeExerciseNote(exerciseKey).map { it?.noteText?.takeIf { text -> text.isNotBlank() } }
    }

    fun observeExerciseDirectory(): Flow<List<ExerciseDirectoryItem>> {
        return combine(
            dao.observeVisibleExerciseSets(),
            dao.observeExerciseNoteKeys(),
            dao.observeAllExerciseMuscleOverrides()
        ) { allRows, noteKeys, overrides ->
            val noteKeySet = noteKeys.toHashSet()
            val overrideMap = overrides.associate {
                it.exerciseKey to MuscleGroup.decodeList(it.muscleGroupsCsv)
            }

            // Rows arrive ordered by startTimeEpochMs DESC, setOrder ASC.
            // For each exerciseKey, capture all sets belonging to its most recent visible workout.
            val latestWorkoutIdByKey = LinkedHashMap<String, Long>()
            val latestSetsByKey = LinkedHashMap<String, MutableList<com.strengthjournal.app.data.local.dao.VisibleExerciseSetRow>>()

            for (row in allRows) {
                val latestWorkoutId = latestWorkoutIdByKey.getOrPut(row.exerciseKey) { row.workoutId }
                if (row.workoutId == latestWorkoutId) {
                    latestSetsByKey.getOrPut(row.exerciseKey) { ArrayList() }.add(row)
                }
            }

            latestSetsByKey.entries
                .map { (exerciseKey, latestSets) ->
                    val newest = latestSets.first()
                    val customGroups = overrideMap[exerciseKey]?.takeIf { it.isNotEmpty() }
                    val effectiveGroups = customGroups
                        ?: ExerciseMuscleClassifier.classify(exerciseKey, newest.exerciseName)

                    ExerciseDirectoryItem(
                        exerciseKey = exerciseKey,
                        exerciseName = newest.exerciseName,
                        lastPerformedEpochMs = newest.startTimeEpochMs,
                        lastSessionStats = computeLastSessionStats(latestSets),
                        hasNote = exerciseKey in noteKeySet,
                        muscleGroups = effectiveGroups,
                        hasCustomMuscleGroups = customGroups != null
                    )
                }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.exerciseName })
        }.flowOn(Dispatchers.Default)
    }

    private fun computeLastSessionStats(
        sets: List<com.strengthjournal.app.data.local.dao.VisibleExerciseSetRow>
    ): LastExerciseSessionStats = Companion.computeLastSessionStats(sets)

    fun observeExerciseMuscleOverride(exerciseKey: String): Flow<List<MuscleGroup>?> {
        return dao.observeExerciseMuscleOverride(exerciseKey).map { entity ->
            entity?.let { MuscleGroup.decodeList(it.muscleGroupsCsv).takeIf { list -> list.isNotEmpty() } }
        }
    }

    suspend fun saveExerciseMuscleGroups(exerciseKey: String, groups: List<MuscleGroup>) {
        val cleaned = groups.distinct()
        if (cleaned.isEmpty()) {
            dao.deleteExerciseMuscleOverride(exerciseKey)
        } else {
            dao.upsertExerciseMuscleOverride(
                ExerciseMuscleOverrideEntity(
                    exerciseKey = exerciseKey,
                    muscleGroupsCsv = MuscleGroup.encodeList(cleaned),
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun resetExerciseMuscleGroups(exerciseKey: String) {
        dao.deleteExerciseMuscleOverride(exerciseKey)
    }

    fun observeHiddenWorkouts(): Flow<List<HiddenWorkoutItem>> {
        return dao.observeHiddenWorkouts().map { list ->
            list.map { w ->
                HiddenWorkoutItem(
                    workoutId = w.garminActivityId,
                    routineName = w.routineName,
                    startTimeEpochMs = w.startTimeEpochMs
                )
            }
        }.flowOn(Dispatchers.Default)
    }

    suspend fun synchroniseNewWorkouts(): SyncResult {
        if (!_isSyncing.compareAndSet(false, true)) {
            return SyncResult.AlreadyInProgress
        }
        try {
            val apiKey = when (val keyResult = preferencesRepository.getDecryptedApiKeyResult()) {
                is ApiKeyLoadResult.Valid -> keyResult.apiKey
                ApiKeyLoadResult.NotConfigured -> return SyncResult.NoApiKey
                ApiKeyLoadResult.PermanentlyInvalidated -> return SyncResult.KeyInvalidated
                ApiKeyLoadResult.TemporarilyUnavailable -> return SyncResult.KeyTemporarilyLocked
            }

            val prefs = preferencesRepository.userPreferencesFlow.first()
            val defaultRoutineName = context.getString(R.string.default_routine_name)
            val defaultActivityName = context.getString(R.string.activity_type_other)
            val fallbackExerciseName = context.getString(R.string.unknown_exercise_name)

            return try {
                val knownStrengthIds = dao.getAllKnownWorkoutIds().toHashSet()
                val knownOtherIds = dao.getAllKnownGarminActivityIds().toHashSet()
                val knownActivityIds = HashSet<Long>(knownStrengthIds.size + knownOtherIds.size).apply {
                    addAll(knownStrengthIds)
                    addAll(knownOtherIds)
                }

                val earliestSynced = preferencesRepository.getEarliestSyncedRangeStartMs()
                val stopOnAllKnownPage = earliestSynced != null && prefs.syncStartEpochMs >= earliestSynced

                val remoteActivities = apiClient.fetchAllActivitiesSince(
                    apiKey = apiKey,
                    sinceEpochMs = prefs.syncStartEpochMs,
                    defaultRoutineName = defaultRoutineName,
                    defaultActivityName = defaultActivityName,
                    knownActivityIds = knownActivityIds,
                    stopOnAllKnownPage = stopOnAllKnownPage
                )

                val newStrength = remoteActivities.filter { it.isStrength && it.activityId !in knownStrengthIds }
                val newOther = remoteActivities.filter { !it.isStrength && it.activityId !in knownOtherIds }

                val nowMs = System.currentTimeMillis()
                var addedCount = 0

                if (newOther.isNotEmpty()) {
                    val otherEntities = newOther.map { act ->
                        GarminActivityEntity(
                            garminActivityId = act.activityId,
                            activityName = act.activityName,
                            activityTypeKey = act.activityTypeKey,
                            startTimeEpochMs = act.startTimeEpochMs,
                            durationSeconds = act.durationSeconds,
                            distanceMeters = act.distanceMeters,
                            averageSpeedMps = act.averageSpeedMps,
                            averageHr = act.averageHr,
                            maxHr = act.maxHr,
                            elevationGainMeters = act.elevationGainMeters,
                            calories = act.calories,
                            syncedAtEpochMs = nowMs
                        )
                    }
                    dao.insertGarminActivitiesIgnore(otherEntities)
                    addedCount += otherEntities.size
                }

                for (summary in newStrength) {
                    val remoteSets = when (val setsResult = apiClient.fetchExerciseSets(apiKey, summary.activityId)) {
                        is ExerciseSetsFetchResult.Success -> setsResult.sets
                        is ExerciseSetsFetchResult.Unavailable -> emptyList()
                    }
                    val setEntities = buildChronologicalSetEntities(
                        workoutId = summary.activityId,
                        remoteSets = remoteSets,
                        fallbackExerciseName = fallbackExerciseName
                    )
                    val workoutEntity = WorkoutEntity(
                        garminActivityId = summary.activityId,
                        routineName = summary.activityName,
                        startTimeEpochMs = summary.startTimeEpochMs,
                        durationSeconds = summary.durationSeconds,
                        isHidden = false,
                        syncedAtEpochMs = nowMs
                    )
                    dao.saveNewWorkout(workoutEntity, setEntities)
                    addedCount++
                }
                preferencesRepository.setLastSyncedEpochMs(nowMs)
                preferencesRepository.recordSyncedRangeStartMs(prefs.syncStartEpochMs)
                SyncResult.Success(addedCount = addedCount, totalInRange = remoteActivities.size)
            } catch (e: CancellationException) {
                throw e
            } catch (_: GarminApiException.Unauthorized) {
                SyncResult.KeyExpiredOrInvalid
            } catch (_: GarminApiException.Forbidden) {
                SyncResult.AccessDenied
            } catch (e: GarminApiException.Server) {
                if (e.code == 429) SyncResult.RateLimited else SyncResult.ServerError(e.code)
            } catch (e: GarminApiException.Network) {
                AppLog.w(TAG, "Sync network error", e)
                SyncResult.NetworkError
            } catch (e: Exception) {
                AppLog.w(TAG, "Unexpected sync error: ${e::class.java.simpleName}", e)
                SyncResult.UnexpectedError
            }
        } finally {
            _isSyncing.value = false
        }
    }

    suspend fun resyncSingleWorkout(workoutId: Long): SingleActionResult {
        if (!_isSyncing.compareAndSet(false, true)) {
            return SingleActionResult.SyncInProgress
        }
        try {
            val apiKey = when (val keyResult = preferencesRepository.getDecryptedApiKeyResult()) {
                is ApiKeyLoadResult.Valid -> keyResult.apiKey
                ApiKeyLoadResult.NotConfigured -> return SingleActionResult.NoApiKey
                ApiKeyLoadResult.PermanentlyInvalidated -> return SingleActionResult.KeyInvalidated
                ApiKeyLoadResult.TemporarilyUnavailable -> return SingleActionResult.KeyTemporarilyLocked
            }
            val existing = dao.getWorkoutById(workoutId)
            val defaultRoutineName = context.getString(R.string.default_routine_name)
            val fallbackExerciseName = context.getString(R.string.unknown_exercise_name)

            return try {
                val remoteSummary = apiClient.fetchActivitySummary(apiKey, workoutId, defaultRoutineName)
                val remoteSets = when (val setsResult = apiClient.fetchExerciseSets(apiKey, workoutId)) {
                    is ExerciseSetsFetchResult.Success -> setsResult.sets
                    is ExerciseSetsFetchResult.Unavailable -> return SingleActionResult.SetsUnavailable
                }
                val setEntities = buildChronologicalSetEntities(
                    workoutId = workoutId,
                    remoteSets = remoteSets,
                    fallbackExerciseName = fallbackExerciseName
                )
                val nowMs = System.currentTimeMillis()
                val updatedWorkout = WorkoutEntity(
                    garminActivityId = workoutId,
                    routineName = remoteSummary?.routineName ?: existing?.routineName ?: defaultRoutineName,
                    startTimeEpochMs = remoteSummary?.startTimeEpochMs ?: existing?.startTimeEpochMs ?: nowMs,
                    durationSeconds = remoteSummary?.durationSeconds ?: existing?.durationSeconds ?: 0.0,
                    isHidden = existing?.isHidden ?: false,
                    syncedAtEpochMs = nowMs
                )
                dao.resyncWorkout(updatedWorkout, setEntities)
                SingleActionResult.Success
            } catch (e: CancellationException) {
                throw e
            } catch (_: GarminApiException.Unauthorized) {
                SingleActionResult.KeyExpiredOrInvalid
            } catch (_: GarminApiException.Forbidden) {
                SingleActionResult.AccessDenied
            } catch (e: GarminApiException.Server) {
                if (e.code == 429) SingleActionResult.RateLimited else SingleActionResult.ServerError(e.code)
            } catch (e: GarminApiException.Network) {
                AppLog.w(TAG, "Re-sync network error", e)
                SingleActionResult.NetworkError
            } catch (e: Exception) {
                AppLog.w(TAG, "Unexpected re-sync error: ${e::class.java.simpleName}", e)
                SingleActionResult.UnexpectedError
            }
        } finally {
            _isSyncing.value = false
        }
    }

    suspend fun testConnection(): SingleActionResult {
        val apiKey = when (val keyResult = preferencesRepository.getDecryptedApiKeyResult()) {
            is ApiKeyLoadResult.Valid -> keyResult.apiKey
            ApiKeyLoadResult.NotConfigured -> return SingleActionResult.NoApiKey
            ApiKeyLoadResult.PermanentlyInvalidated -> return SingleActionResult.KeyInvalidated
            ApiKeyLoadResult.TemporarilyUnavailable -> return SingleActionResult.KeyTemporarilyLocked
        }
        return try {
            apiClient.testConnection(apiKey)
            SingleActionResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (_: GarminApiException.Unauthorized) {
            SingleActionResult.KeyExpiredOrInvalid
        } catch (_: GarminApiException.Forbidden) {
            SingleActionResult.AccessDenied
        } catch (e: GarminApiException.Server) {
            if (e.code == 429) SingleActionResult.RateLimited else SingleActionResult.ServerError(e.code)
        } catch (e: GarminApiException.Network) {
            AppLog.w(TAG, "Test connection network error", e)
            SingleActionResult.NetworkError
        } catch (e: Exception) {
            AppLog.w(TAG, "Unexpected test connection error: ${e::class.java.simpleName}", e)
            SingleActionResult.UnexpectedError
        }
    }

    suspend fun saveWorkoutNote(workoutId: Long, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            dao.deleteWorkoutNote(workoutId)
        } else {
            dao.upsertWorkoutNote(
                WorkoutNoteEntity(
                    workoutId = workoutId,
                    noteText = trimmed,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun saveExerciseNote(exerciseKey: String, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            dao.deleteExerciseNote(exerciseKey)
        } else {
            dao.upsertExerciseNote(
                ExerciseNoteEntity(
                    exerciseKey = exerciseKey,
                    noteText = trimmed,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun hideWorkout(workoutId: Long) {
        dao.setWorkoutHidden(workoutId, true)
    }

    suspend fun restoreWorkout(workoutId: Long) {
        dao.setWorkoutHidden(workoutId, false)
    }

    suspend fun saveApiKey(rawKey: String, duration: ApiKeyDuration): Boolean {
        apiClient.invalidateCachedToken()
        return preferencesRepository.saveApiKey(rawKey, duration)
    }

    suspend fun clearApiKey() {
        apiClient.invalidateCachedToken()
        preferencesRepository.clearApiKey()
    }

    suspend fun setWeightUnit(unit: WeightUnit) {
        preferencesRepository.setWeightUnit(unit)
    }

    suspend fun setDistanceUnit(unit: DistanceUnit) {
        preferencesRepository.setDistanceUnit(unit)
    }

    suspend fun setIncludeRunningInWeeklyDistance(include: Boolean) {
        preferencesRepository.setIncludeRunningInWeeklyDistance(include)
    }

    suspend fun setIncludeHikingInWeeklyDistance(include: Boolean) {
        preferencesRepository.setIncludeHikingInWeeklyDistance(include)
    }

    suspend fun setIncludeWalkingInWeeklyDistance(include: Boolean) {
        preferencesRepository.setIncludeWalkingInWeeklyDistance(include)
    }

    suspend fun setSyncRangePreset(preset: SyncRangePreset) {
        preferencesRepository.setSyncRangePreset(preset)
    }

    suspend fun setCustomSyncStartDate(startOfDayEpochMs: Long) {
        preferencesRepository.setCustomSyncStartDate(startOfDayEpochMs)
    }

    private fun buildChronologicalSetEntities(
        workoutId: Long,
        remoteSets: List<RemoteExerciseSet>,
        fallbackExerciseName: String
    ): List<ExerciseSetEntity> = Companion.buildChronologicalSetEntities(
        workoutId = workoutId,
        remoteSets = remoteSets,
        fallbackExerciseName = fallbackExerciseName
    )

    private fun ExerciseSetEntity.toDomain() = ExerciseSetItem(
        id = id,
        setOrder = setOrder,
        blockIndex = blockIndex,
        exerciseKey = exerciseKey,
        exerciseName = exerciseName,
        reps = reps,
        weightGrams = weightGrams,
        durationSeconds = durationSeconds
    )

    companion object {
        private const val TAG = "StrengthJournalRepo"

        internal fun buildChronologicalSetEntities(
            workoutId: Long,
            remoteSets: List<RemoteExerciseSet>,
            fallbackExerciseName: String
        ): List<ExerciseSetEntity> {
            val activeSets = remoteSets.filter { !it.isRest }
            val entities = ArrayList<ExerciseSetEntity>(activeSets.size)
            var blockIndex = 0
            var previousKey: String? = null

            activeSets.forEachIndexed { index, set ->
                val key = ExerciseNameFormatter.buildExerciseKey(set.category, set.name)
                val displayName = ExerciseNameFormatter.formatDisplayName(
                    category = set.category,
                    name = set.name,
                    fallbackName = fallbackExerciseName
                )
                if (previousKey != null && previousKey != key) {
                    blockIndex++
                }
                previousKey = key

                entities.add(
                    ExerciseSetEntity(
                        workoutId = workoutId,
                        setOrder = index,
                        blockIndex = blockIndex,
                        exerciseKey = key,
                        exerciseName = displayName,
                        reps = set.reps,
                        weightGrams = set.weightGrams,
                        durationSeconds = set.durationSeconds
                    )
                )
            }
            return entities
        }

        internal fun computeLastSessionStats(
            sets: List<com.strengthjournal.app.data.local.dao.VisibleExerciseSetRow>
        ): LastExerciseSessionStats {
            val repValues = sets.mapNotNull { it.reps?.takeIf { r -> r > 0 } }
            val repsValue: Int?
            val repsAreAveraged: Boolean
            val durationSeconds: Double?
            val durationIsAveraged: Boolean

            if (repValues.isNotEmpty()) {
                repsValue = repValues.average().roundToInt()
                repsAreAveraged = repValues.distinct().size > 1
                durationSeconds = null
                durationIsAveraged = false
            } else {
                val durValues = sets.mapNotNull { it.durationSeconds?.takeIf { d -> d > 0.0 } }
                repsValue = null
                repsAreAveraged = false
                if (durValues.isNotEmpty()) {
                    durationSeconds = durValues.average()
                    durationIsAveraged = durValues.map { it.roundToInt() }.distinct().size > 1
                } else {
                    durationSeconds = null
                    durationIsAveraged = false
                }
            }

            val weightedValues = sets.mapNotNull { it.weightGrams?.takeIf { w -> w > 0.0 } }
            val bodyweightSetCount = sets.size - weightedValues.size
            val averageWeightGrams: Double?
            val weightIsAveraged: Boolean
            val includesBodyweightSets: Boolean

            if (weightedValues.isNotEmpty()) {
                averageWeightGrams = weightedValues.average()
                weightIsAveraged = (weightedValues.max() - weightedValues.min()) > 1.0
                includesBodyweightSets = bodyweightSetCount > 0
            } else {
                averageWeightGrams = null
                weightIsAveraged = false
                includesBodyweightSets = false
            }

            return LastExerciseSessionStats(
                setCount = sets.size,
                repsValue = repsValue,
                repsAreAveraged = repsAreAveraged,
                durationSeconds = durationSeconds,
                durationIsAveraged = durationIsAveraged,
                averageWeightGrams = averageWeightGrams,
                weightIsAveraged = weightIsAveraged,
                includesBodyweightSets = includesBodyweightSets
            )
        }
    }
}
