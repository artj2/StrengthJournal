package com.strengthjournal.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.strengthjournal.app.data.local.entity.TrainingPlanWeekEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TrainingPlanDao {

    @Query("SELECT * FROM training_plan_weeks ORDER BY startDate DESC, importedAtEpochMs DESC")
    fun observeAllWeeks(): Flow<List<TrainingPlanWeekEntity>>

    @Query("SELECT * FROM training_plan_weeks WHERE weekKey = :weekKey LIMIT 1")
    fun observeWeek(weekKey: String): Flow<TrainingPlanWeekEntity?>

    @Query("SELECT * FROM training_plan_weeks WHERE weekKey = :weekKey LIMIT 1")
    suspend fun getWeekByKey(weekKey: String): TrainingPlanWeekEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWeek(entity: TrainingPlanWeekEntity)

    @Query("UPDATE training_plan_weeks SET completedWorkoutKeysCsv = :completedCsv WHERE weekKey = :weekKey")
    suspend fun updateCompletedWorkoutKeys(weekKey: String, completedCsv: String)

    @Query("DELETE FROM training_plan_weeks WHERE weekKey = :weekKey")
    suspend fun deleteWeek(weekKey: String)
}
