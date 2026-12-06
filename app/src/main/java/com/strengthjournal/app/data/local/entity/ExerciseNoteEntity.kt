package com.strengthjournal.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "exercise_notes")
data class ExerciseNoteEntity(
    @PrimaryKey val exerciseKey: String,
    val noteText: String,
    val updatedAtEpochMs: Long
)
