package com.strengthjournal.app.domain.model

data class WorkoutSummary(
    val workoutId: Long,
    val routineName: String,
    val startTimeEpochMs: Long,
    val durationSeconds: Double,
    val exerciseNames: List<String>,
    val hasNote: Boolean
)

data class ExerciseSetItem(
    val id: Long,
    val setOrder: Int,
    val blockIndex: Int,
    val exerciseKey: String,
    val exerciseName: String,
    val reps: Int?,
    val weightGrams: Double?,
    val durationSeconds: Double?
)

data class ExerciseBlock(
    val blockIndex: Int,
    val exerciseKey: String,
    val exerciseName: String,
    val sets: List<ExerciseSetItem>,
    val hasExerciseNote: Boolean
)

data class WorkoutDetail(
    val workoutId: Long,
    val routineName: String,
    val startTimeEpochMs: Long,
    val durationSeconds: Double,
    val noteText: String?,
    val blocks: List<ExerciseBlock>
)

data class ExerciseHistorySession(
    val workoutId: Long,
    val routineName: String,
    val startTimeEpochMs: Long,
    val sets: List<ExerciseSetItem>
)

data class LastExerciseSessionStats(
    val setCount: Int,
    val repsValue: Int?,
    val repsAreAveraged: Boolean,
    val durationSeconds: Double?,
    val durationIsAveraged: Boolean,
    val averageWeightGrams: Double?,
    val weightIsAveraged: Boolean,
    val includesBodyweightSets: Boolean
)

data class ExerciseDirectoryItem(
    val exerciseKey: String,
    val exerciseName: String,
    val lastPerformedEpochMs: Long,
    val lastSessionStats: LastExerciseSessionStats,
    val hasNote: Boolean,
    val muscleGroups: List<MuscleGroup> = emptyList(),
    val hasCustomMuscleGroups: Boolean = false
)

data class HiddenWorkoutItem(
    val workoutId: Long,
    val routineName: String,
    val startTimeEpochMs: Long
)

data class UserPreferences(
    val hasApiKey: Boolean,
    val apiKeyMaskedPreview: String?,
    val apiKeySetAtEpochMs: Long?,
    val apiKeyDurationDays: Int?,
    val apiKeyExpiresAtEpochMs: Long?,
    val weightUnit: WeightUnit,
    val distanceUnit: DistanceUnit = DistanceUnit.KM,
    val includeRunningInWeeklyDistance: Boolean = true,
    val includeHikingInWeeklyDistance: Boolean = false,
    val includeWalkingInWeeklyDistance: Boolean = false,
    val syncRangePreset: SyncRangePreset,
    val syncStartEpochMs: Long,
    val lastSyncedEpochMs: Long?
) {
    val expiryState: ApiKeyExpiryState
        get() = ApiKeyExpiryState.evaluate(hasApiKey, apiKeyExpiresAtEpochMs)
}
