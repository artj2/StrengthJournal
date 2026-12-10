package com.strengthjournal.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class ExerciseNameFormatterTest {

    @Test
    fun buildExerciseKey_combinesCategoryAndNameAndIgnoresUnknown() {
        assertEquals(
            "BENCH_PRESS:BARBELL_BENCH_PRESS",
            ExerciseNameFormatter.buildExerciseKey("bench_press", "barbell_bench_press")
        )
        assertEquals(
            "BARBELL_BENCH_PRESS",
            ExerciseNameFormatter.buildExerciseKey("UNKNOWN", "barbell_bench_press")
        )
        assertEquals(
            "SQUAT",
            ExerciseNameFormatter.buildExerciseKey("squat", null)
        )
        assertEquals(
            "UNKNOWN",
            ExerciseNameFormatter.buildExerciseKey("unknown", " ")
        )
    }

    @Test
    fun formatDisplayName_formatsGarminConstantsAndPreservesAcronyms() {
        assertEquals(
            "EZ Bar Curl",
            ExerciseNameFormatter.formatDisplayName("CURL", "EZ_BAR_CURL", "Fallback")
        )
        assertEquals(
            "TRX Row",
            ExerciseNameFormatter.formatDisplayName("ROW", "TRX_ROW", "Fallback")
        )
        assertEquals(
            "DB RDL",
            ExerciseNameFormatter.formatDisplayName("DEADLIFT", "DB_RDL", "Fallback")
        )
        assertEquals(
            "Bench Press",
            ExerciseNameFormatter.formatDisplayName("BENCH_PRESS", null, "Fallback")
        )
    }

    @Test
    fun formatDisplayName_preservesCustomHumanReadableNames() {
        assertEquals(
            "My Custom Incline DB Press",
            ExerciseNameFormatter.formatDisplayName("BENCH_PRESS", "  My Custom Incline DB Press  ", "Fallback")
        )
        assertEquals(
            "Unnamed Exercise",
            ExerciseNameFormatter.formatDisplayName(null, "UNKNOWN", "Unnamed Exercise")
        )
    }
}
