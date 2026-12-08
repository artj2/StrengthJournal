package com.strengthjournal.app.domain

import com.strengthjournal.app.domain.model.MuscleGroup
import java.util.Locale

/**
 * Deterministically assigns one or more granular [MuscleGroup]s (primary + key secondary)
 * from a Garmin FIT `exerciseKey` (`CATEGORY:NAME`) and display name.
 *
 * Strategy:
 * 1. Specific compound/movement overrides by name (e.g., RDL, face pull, close-grip bench, dips).
 * 2. Complete mapping of Garmin's official 51 `ExerciseCategory` values.
 * 3. Keyword fallback on exercise display name for future or unknown Garmin categories.
 * 4. Fallback to [MuscleGroup.OTHER] so no exercise is ever lost.
 */
object ExerciseMuscleClassifier {

    fun classify(exerciseKey: String, exerciseName: String): List<MuscleGroup> {
        val parts = exerciseKey.split(":", limit = 2)
        val category = if (parts.size == 2) {
            parts[0].trim().uppercase(Locale.US)
        } else {
            exerciseKey.trim().uppercase(Locale.US)
        }
        val combinedName = buildString {
            append(exerciseName.lowercase(Locale.US))
            if (parts.size == 2) {
                append(' ')
                append(parts[1].lowercase(Locale.US).replace('_', ' '))
            } else {
                append(' ')
                append(exerciseKey.lowercase(Locale.US).replace('_', ' '))
            }
        }

        // 1. Targeted movement-level rules (more specific than category alone)
        matchSpecificMovement(category, combinedName)?.let { return it }

        // 2. Official Garmin FIT ExerciseCategory mapping
        mapGarminCategory(category, combinedName)?.let { return it }

        // 3. Keyword fallback for brand-new or UNKNOWN Garmin categories
        val keywordMatches = matchByKeywords(combinedName)
        if (keywordMatches.isNotEmpty()) {
            return keywordMatches
        }

        // 4. Safe fallback
        return listOf(MuscleGroup.OTHER)
    }

    private fun matchSpecificMovement(category: String, text: String): List<MuscleGroup>? {
        return when {
            // Chest / Triceps / Shoulders nuances
            text.contains("close grip") && (text.contains("bench") || text.contains("press")) ->
                listOf(MuscleGroup.TRICEPS, MuscleGroup.CHEST)
            text.contains("incline") && (category == "BENCH_PRESS" || text.contains("bench") || text.contains("chest press")) ->
                listOf(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS)
            text.contains("dip") && text.contains("tricep") ->
                listOf(MuscleGroup.TRICEPS, MuscleGroup.CHEST)
            text.contains("bench dip") || text.contains("chair dip") ->
                listOf(MuscleGroup.TRICEPS)
            text.contains("chest dip") || text.contains("weighted dip") || (text.contains("dip") && category == "TRICEPS_EXTENSION") ->
                listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS)
            text.contains("face pull") || text.contains("rear delt") || text.contains("reverse fly") || text.contains("bent over lateral") ->
                listOf(MuscleGroup.SHOULDERS, MuscleGroup.BACK)
            text.contains("upright row") ->
                listOf(MuscleGroup.SHOULDERS, MuscleGroup.BACK)
            text.contains("pullover") ->
                if (text.contains("chest")) listOf(MuscleGroup.CHEST, MuscleGroup.BACK)
                else listOf(MuscleGroup.BACK, MuscleGroup.CHEST)

            // Arms isolation nuances
            text.contains("tricep") || text.contains("skull crusher") || text.contains("pushdown") || text.contains("pressdown") ->
                listOf(MuscleGroup.TRICEPS)
            text.contains("bicep") || text.contains("hammer curl") || text.contains("preacher curl") || text.contains("concentration curl") ->
                listOf(MuscleGroup.BICEPS)

            // Lower body nuances (splitting Quads, Hamstrings, Glutes, Calves cleanly)
            text.contains("leg extension") ->
                listOf(MuscleGroup.QUADS)
            text.contains("leg curl") || text.contains("hamstring curl") || text.contains("nordic") ->
                listOf(MuscleGroup.HAMSTRINGS)
            text.contains("romanian") || text.contains("stiff leg") || text.contains("straight leg deadlift") || text.contains("good morning") ->
                listOf(MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.BACK)
            text.contains("sumo deadlift") ->
                listOf(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.QUADS, MuscleGroup.BACK)
            text.contains("hip thrust") || text.contains("glute bridge") ->
                listOf(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS)
            text.contains("glute") || text.contains("clamshell") || text.contains("hip abduction") || text.contains("fire hydrant") ->
                listOf(MuscleGroup.GLUTES)
            text.contains("leg press") || text.contains("hack squat") || text.contains("sissy squat") ->
                listOf(MuscleGroup.QUADS, MuscleGroup.GLUTES)
            text.contains("bulgarian") || text.contains("split squat") || text.contains("step up") || text.contains("step-up") ->
                listOf(MuscleGroup.QUADS, MuscleGroup.GLUTES)
            text.contains("calf") || text.contains("calves") ->
                listOf(MuscleGroup.CALVES)
            text.contains("back extension") || text.contains("hyperextension") ->
                listOf(MuscleGroup.BACK, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS)
            text.contains("pull through") || text.contains("kettlebell swing") ->
                listOf(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS)

            else -> null
        }
    }

    private fun mapGarminCategory(category: String, text: String): List<MuscleGroup>? {
        return when (category) {
            "BENCH_PRESS" -> listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS)
            "FLYE" -> listOf(MuscleGroup.CHEST)
            "PUSH_UP" -> listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS)

            "ROW" -> listOf(MuscleGroup.BACK, MuscleGroup.BICEPS)
            "PULL_UP" -> listOf(MuscleGroup.BACK, MuscleGroup.BICEPS)
            "SHRUG" -> listOf(MuscleGroup.BACK, MuscleGroup.SHOULDERS)
            "HYPEREXTENSION" -> listOf(MuscleGroup.BACK, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS)

            "SHOULDER_PRESS" -> listOf(MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS)
            "LATERAL_RAISE" -> listOf(MuscleGroup.SHOULDERS)
            "SHOULDER_STABILITY" -> listOf(MuscleGroup.SHOULDERS)

            "CURL" -> listOf(MuscleGroup.BICEPS)
            "TRICEPS_EXTENSION" -> listOf(MuscleGroup.TRICEPS)

            "SQUAT" -> listOf(MuscleGroup.QUADS, MuscleGroup.GLUTES)
            "LUNGE" -> listOf(MuscleGroup.QUADS, MuscleGroup.GLUTES)
            "LEG_CURL" -> listOf(MuscleGroup.HAMSTRINGS)
            "DEADLIFT" -> listOf(MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.BACK)
            "HIP_RAISE" -> listOf(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS)
            "HIP_STABILITY" -> listOf(MuscleGroup.GLUTES)
            "HIP_SWING" -> listOf(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS)
            "CALF_RAISE" -> listOf(MuscleGroup.CALVES)

            "PLANK", "CRUNCH", "SIT_UP", "CORE", "CHOP", "LEG_RAISE" -> listOf(MuscleGroup.CORE)

            "CARRY" -> listOf(MuscleGroup.FULL_BODY, MuscleGroup.CORE)
            "OLYMPIC_LIFT", "TOTAL_BODY", "PLYO", "BATTLE_ROPE", "SANDBAG",
            "SLED", "SLEDGE_HAMMER", "TIRE", "LADDER", "CARDIO", "RUN",
            "RUN_INDOOR", "BIKE", "BIKE_OUTDOOR", "ELLIPTICAL", "INDOOR_ROW",
            "STAIR_STEPPER", "SWIM", "WARM_UP", "MOVE", "POSE",
            "FLOOR_CLIMB", "SKIING" -> listOf(MuscleGroup.FULL_BODY)

            "BANDED_EXERCISES", "SUSPENSION" -> {
                val matched = matchByKeywords(text)
                if (matched.isNotEmpty()) matched else listOf(MuscleGroup.FULL_BODY)
            }

            else -> null
        }
    }

    private fun matchByKeywords(text: String): List<MuscleGroup> {
        val result = LinkedHashSet<MuscleGroup>()

        if (text.contains("chest") || text.contains("bench") || text.contains("pec") ||
            text.contains("push up") || text.contains("push-up") || text.contains("pushup") ||
            text.contains("flye") || text.contains("fly ")
        ) {
            result.add(MuscleGroup.CHEST)
        }
        if (text.contains("back") || text.contains("lat ") || text.contains("lats") ||
            text.contains("row") || text.contains("pull up") || text.contains("pull-up") ||
            text.contains("pullup") || text.contains("pulldown") || text.contains("pull down") ||
            text.contains("chin up") || text.contains("chin-up") || text.contains("shrug")
        ) {
            result.add(MuscleGroup.BACK)
        }
        if (text.contains("shoulder") || text.contains("delt") || text.contains("overhead press") ||
            text.contains("military press") || text.contains("arnold press") || text.contains("lateral raise") ||
            text.contains("front raise")
        ) {
            result.add(MuscleGroup.SHOULDERS)
        }
        if (text.contains("bicep") || (text.contains("curl") && !text.contains("leg curl") && !text.contains("hamstring"))) {
            result.add(MuscleGroup.BICEPS)
        }
        if (text.contains("tricep") || text.contains("pushdown") || text.contains("pressdown") ||
            text.contains("skull") || text.contains("dip")
        ) {
            result.add(MuscleGroup.TRICEPS)
        }
        if (text.contains("quad") || text.contains("squat") || text.contains("lunge") ||
            text.contains("leg press") || text.contains("leg extension")
        ) {
            result.add(MuscleGroup.QUADS)
        }
        if (text.contains("hamstring") || text.contains("deadlift") || text.contains("rdl") ||
            text.contains("leg curl")
        ) {
            result.add(MuscleGroup.HAMSTRINGS)
        }
        if (text.contains("glute") || text.contains("hip thrust") || text.contains("bridge") ||
            text.contains("hip raise") || text.contains("squat") || text.contains("lunge") ||
            text.contains("deadlift")
        ) {
            result.add(MuscleGroup.GLUTES)
        }
        if (text.contains("calf") || text.contains("calves")) {
            result.add(MuscleGroup.CALVES)
        }
        if (text.contains("core") || text.contains("plank") || text.contains("crunch") ||
            text.contains("sit up") || text.contains("sit-up") || text.contains("ab ") ||
            text.contains("abs") || text.contains("pallof") || text.contains("russian twist") ||
            text.contains("dead bug") || text.contains("bird dog")
        ) {
            result.add(MuscleGroup.CORE)
        }
        if (result.isEmpty() && (
                text.contains("burpee") || text.contains("thruster") || text.contains("clean") ||
                    text.contains("snatch") || text.contains("carry") || text.contains("sled") ||
                    text.contains("rope") || text.contains("cardio") || text.contains("warm")
                )
        ) {
            result.add(MuscleGroup.FULL_BODY)
        }

        return result.toList()
    }
}
