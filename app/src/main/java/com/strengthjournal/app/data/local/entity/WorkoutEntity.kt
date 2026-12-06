package com.strengthjournal.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "workouts")
data class WorkoutEntity(
    @PrimaryKey val garminActivityId: Long,
    val routineName: String,
    val startTimeEpochMs: Long,
    val durationSeconds: Double,
    val isHidden: Boolean = false,
    val syncedAtEpochMs: Long
)
