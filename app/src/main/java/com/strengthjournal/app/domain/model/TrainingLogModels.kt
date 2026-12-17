package com.strengthjournal.app.domain.model

import java.time.LocalDate

data class TrainingLogActivity(
    val activityId: Long,
    val name: String,
    val rawTypeKey: String,
    val canonicalTypeKey: String,
    val isStrength: Boolean,
    val startTimeEpochMs: Long,
    val localDate: LocalDate,
    val durationSeconds: Double,
    val exerciseCount: Int = 0,
    val distanceMeters: Double? = null,
    val averageSpeedMps: Double? = null,
    val averageHr: Int? = null,
    val maxHr: Int? = null,
    val elevationGainMeters: Double? = null,
    val calories: Int? = null
)

data class TrainingLogDay(
    val date: LocalDate,
    val isToday: Boolean,
    val activities: List<TrainingLogActivity>
)

data class TrainingLogWeek(
    val weekStartMonday: LocalDate,
    val weekEndSunday: LocalDate,
    val totalDurationSeconds: Double,
    val totalDistanceMeters: Double = 0.0,
    val days: List<TrainingLogDay>
)

data class ActivityTypeFilterOption(
    val canonicalTypeKey: String,
    val sampleRawTypeKey: String,
    val count: Int
)
