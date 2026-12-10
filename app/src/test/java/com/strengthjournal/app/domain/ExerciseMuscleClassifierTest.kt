package com.strengthjournal.app.domain

import com.strengthjournal.app.domain.model.MuscleGroup
import org.junit.Assert.assertEquals
import org.junit.Test

class ExerciseMuscleClassifierTest {

    @Test
    fun classify_appliesSpecificMovementOverridesBeforeCategory() {
        assertEquals(
            listOf(MuscleGroup.TRICEPS, MuscleGroup.CHEST),
            ExerciseMuscleClassifier.classify("BENCH_PRESS:CLOSE_GRIP_BENCH_PRESS", "Close Grip Bench Press")
        )
        assertEquals(
            listOf(MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.BACK),
            ExerciseMuscleClassifier.classify("DEADLIFT:ROMANIAN_DEADLIFT", "Romanian Deadlift")
        )
        assertEquals(
            listOf(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS),
            ExerciseMuscleClassifier.classify("HIP_RAISE:BARBELL_HIP_THRUST", "Barbell Hip Thrust")
        )
    }

    @Test
    fun classify_mapsStandardGarminCategories() {
        assertEquals(
            listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS),
            ExerciseMuscleClassifier.classify("BENCH_PRESS:BARBELL_BENCH_PRESS", "Barbell Bench Press")
        )
        assertEquals(
            listOf(MuscleGroup.QUADS, MuscleGroup.GLUTES),
            ExerciseMuscleClassifier.classify("SQUAT:BARBELL_BACK_SQUAT", "Barbell Back Squat")
        )
        assertEquals(
            listOf(MuscleGroup.CALVES),
            ExerciseMuscleClassifier.classify("CALF_RAISE:STANDING_CALF_RAISE", "Standing Calf Raise")
        )
    }

    @Test
    fun classify_usesKeywordFallbackForUnknownCategoriesAndOtherFallbackWhenUnrecognized() {
        assertEquals(
            listOf(MuscleGroup.CORE),
            ExerciseMuscleClassifier.classify("FUTURE_CATEGORY:PALLOF_PRESS", "Cable Pallof Press")
        )
        assertEquals(
            listOf(MuscleGroup.OTHER),
            ExerciseMuscleClassifier.classify("UNKNOWN:MYSTERY_MOVEMENT", "Mystery Movement")
        )
    }
}
