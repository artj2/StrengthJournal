package com.strengthjournal.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "garmin_activities")
data class GarminActivityEntity(
    @PrimaryKey val garminActivityId: Long,
    val activityName: String,
    val activityTypeKey: String,
    val startTimeEpochMs: Long,
    val durationSeconds: Double,
    val distanceMeters: Double?,
    val averageSpeedMps: Double?,
    val averageHr: Int?,
    val maxHr: Int?,
    val elevationGainMeters: Double?,
    val calories: Int?,
    val syncedAtEpochMs: Long
)
