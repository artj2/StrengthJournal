package com.strengthjournal.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "training_plan_weeks")
data class TrainingPlanWeekEntity(
    @PrimaryKey
    val weekKey: String,
    val planName: String,
    val weekTitle: String,
    val phase: String?,
    val startDate: String,
    val endDate: String,
    val rawJson: String,
    val completedWorkoutKeysCsv: String,
    val importedAtEpochMs: Long
)
