package com.strengthjournal.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "exercise_muscle_overrides")
data class ExerciseMuscleOverrideEntity(
    @PrimaryKey val exerciseKey: String,
    val muscleGroupsCsv: String,
    val updatedAtEpochMs: Long
)
