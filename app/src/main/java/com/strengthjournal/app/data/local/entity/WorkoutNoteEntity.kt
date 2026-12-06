package com.strengthjournal.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "workout_notes")
data class WorkoutNoteEntity(
    @PrimaryKey val workoutId: Long,
    val noteText: String,
    val updatedAtEpochMs: Long
)
