package com.strengthjournal.app.data.repository

import com.strengthjournal.app.data.local.dao.TrainingPlanDao
import com.strengthjournal.app.data.local.entity.TrainingPlanWeekEntity
import com.strengthjournal.app.data.plan.PlanParseError
import com.strengthjournal.app.data.plan.PlanParseResult
import com.strengthjournal.app.data.plan.TrainingPlanParser
import com.strengthjournal.app.domain.model.TrainingPlanWeek
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

sealed interface PlanImportCheckResult {
    data class ReadyNew(val week: TrainingPlanWeek, val normalizedJson: String) : PlanImportCheckResult
    data class NeedsReplaceConfirmation(
        val existingTitle: String,
        val week: TrainingPlanWeek,
        val normalizedJson: String
    ) : PlanImportCheckResult
    data class Invalid(val error: PlanParseError) : PlanImportCheckResult
}

/**
 * Dedicated repository for locally imported weekly training plans.
 * Completely independent from Garmin Connect workouts and activities.
 */
class TrainingPlanRepository(
    private val dao: TrainingPlanDao
) {
    fun observeAllWeeks(): Flow<List<TrainingPlanWeek>> {
        return dao.observeAllWeeks()
            .map { entities ->
                entities.mapNotNull { entity -> entity.toDomainOrNull() }
            }
            .flowOn(Dispatchers.Default)
    }

    fun observeWeek(weekKey: String): Flow<TrainingPlanWeek?> {
        return dao.observeWeek(weekKey)
            .map { entity -> entity?.toDomainOrNull() }
            .flowOn(Dispatchers.Default)
    }

    suspend fun inspectClipboardImport(rawClipboardText: String): PlanImportCheckResult {
        return when (val parsed = TrainingPlanParser.parse(rawClipboardText)) {
            is PlanParseResult.Error -> PlanImportCheckResult.Invalid(parsed.reason)
            is PlanParseResult.Success -> {
                val existing = dao.getWeekByKey(parsed.week.weekKey)
                if (existing != null) {
                    PlanImportCheckResult.NeedsReplaceConfirmation(
                        existingTitle = existing.weekTitle,
                        week = parsed.week,
                        normalizedJson = parsed.normalizedJson
                    )
                } else {
                    PlanImportCheckResult.ReadyNew(
                        week = parsed.week,
                        normalizedJson = parsed.normalizedJson
                    )
                }
            }
        }
    }

    suspend fun saveImportedWeek(
        week: TrainingPlanWeek,
        normalizedJson: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        dao.upsertWeek(
            TrainingPlanWeekEntity(
                weekKey = week.weekKey,
                planName = week.planName,
                weekTitle = week.title,
                phase = week.phase,
                startDate = week.startDate,
                endDate = week.endDate,
                rawJson = normalizedJson,
                completedWorkoutKeysCsv = "",
                importedAtEpochMs = nowEpochMs
            )
        )
    }

    suspend fun toggleWorkoutCompleted(weekKey: String, workoutId: String) {
        val existing = dao.getWeekByKey(weekKey) ?: return
        val current = TrainingPlanParser.decodeCompletedIds(existing.completedWorkoutKeysCsv).toMutableSet()
        if (!current.add(workoutId)) {
            current.remove(workoutId)
        }
        dao.updateCompletedWorkoutKeys(
            weekKey = weekKey,
            completedCsv = TrainingPlanParser.encodeCompletedIds(current)
        )
    }

    suspend fun deleteWeek(weekKey: String) {
        dao.deleteWeek(weekKey)
    }

    private fun TrainingPlanWeekEntity.toDomainOrNull(): TrainingPlanWeek? {
        val completedIds = TrainingPlanParser.decodeCompletedIds(completedWorkoutKeysCsv)
        return when (
            val parsed = TrainingPlanParser.parse(
                rawInput = rawJson,
                completedWorkoutIds = completedIds,
                importedAtEpochMs = importedAtEpochMs
            )
        ) {
            is PlanParseResult.Success -> parsed.week
            is PlanParseResult.Error -> null
        }
    }
}
