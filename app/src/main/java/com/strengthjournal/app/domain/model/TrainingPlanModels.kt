package com.strengthjournal.app.domain.model

data class PlanUnits(
    val distance: String = "km",
    val weight: String = "kg",
    val heartRate: String = "bpm",
    val time: String = "seconds"
)

data class PlanHeartRateTarget(
    val minBpm: Int? = null,
    val maxBpm: Int? = null,
    val note: String? = null
)

data class PlanHeartRateZone(
    val key: String,
    val label: String,
    val target: PlanHeartRateTarget
)

data class PlanHeartRateConfig(
    val maxEstimate: Int? = null,
    val zones: List<PlanHeartRateZone> = emptyList()
)

data class PlannedStep(
    val stepType: String,
    val distanceKm: Double? = null,
    val durationSec: Int? = null,
    val intensity: String? = null,
    val heartRate: PlanHeartRateTarget? = null,
    val description: String? = null,
    val repeatCount: Int? = null,
    val subSteps: List<PlannedStep> = emptyList()
)

data class PlannedExerciseLevel(
    val label: String? = null,
    val text: String
)

data class PlannedExercise(
    val order: Int,
    val name: String,
    val sets: Int? = null,
    val repsText: String? = null,
    val repsPer: String? = null,
    val weightKg: Double? = null,
    val load: String? = null,
    val tempo: String? = null,
    val split: String? = null,
    val repsInReserve: String? = null,
    val restSec: Int? = null,
    val prescription: String? = null,
    val cue: String? = null,
    val how: String? = null,
    val dose: String? = null,
    val levels: List<PlannedExerciseLevel> = emptyList()
)

data class PlannedWorkout(
    val id: String,
    val dayDate: String,
    val indexInDay: Int,
    val type: String,
    val session: String? = null,
    val name: String,
    val description: String? = null,
    val distanceKm: Double? = null,
    val durationMin: Double? = null,
    val durationHours: Double? = null,
    val heartRate: PlanHeartRateTarget? = null,
    val restGuidance: String? = null,
    val progressionGuidance: String? = null,
    val steps: List<PlannedStep> = emptyList(),
    val exercises: List<PlannedExercise> = emptyList()
)

data class PlanDay(
    val date: String,
    val weekday: String,
    val workouts: List<PlannedWorkout>
)

data class TrainingPlanWeek(
    val weekKey: String,
    val planName: String,
    val title: String,
    val phase: String? = null,
    val startDate: String,
    val endDate: String,
    val focus: String? = null,
    val plannedRunningKm: Double? = null,
    val longestRunKm: Double? = null,
    val hikeHours: Double? = null,
    val units: PlanUnits = PlanUnits(),
    val notes: List<String> = emptyList(),
    val heartRate: PlanHeartRateConfig? = null,
    val days: List<PlanDay> = emptyList(),
    val completedWorkoutIds: Set<String> = emptySet(),
    val importedAtEpochMs: Long = 0L
) {
    val totalWorkoutCount: Int
        get() = days.sumOf { it.workouts.size }

    val completedWorkoutCount: Int
        get() = days.sumOf { day -> day.workouts.count { it.id in completedWorkoutIds } }
}

data class TrainingPlanWeekSummary(
    val weekKey: String,
    val planName: String,
    val title: String,
    val phase: String?,
    val startDate: String,
    val endDate: String,
    val completedCount: Int,
    val totalWorkoutCount: Int,
    val importedAtEpochMs: Long
)
