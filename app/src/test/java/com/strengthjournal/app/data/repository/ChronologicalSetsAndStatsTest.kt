package com.strengthjournal.app.data.repository

import com.strengthjournal.app.data.local.dao.VisibleExerciseSetRow
import com.strengthjournal.app.data.remote.RemoteExerciseSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChronologicalSetsAndStatsTest {

    @Test
    fun buildChronologicalSetEntities_filtersRestAndSplitsReturnedExerciseIntoNewBlock() {
        val remoteSets = listOf(
            RemoteExerciseSet(isRest = false, category = "SQUAT", name = "BARBELL_BACK_SQUAT", reps = 5, weightGrams = 100_000.0, durationSeconds = null),
            RemoteExerciseSet(isRest = true, category = null, name = null, reps = null, weightGrams = null, durationSeconds = 120.0),
            RemoteExerciseSet(isRest = false, category = "SQUAT", name = "BARBELL_BACK_SQUAT", reps = 5, weightGrams = 100_000.0, durationSeconds = null),
            RemoteExerciseSet(isRest = false, category = "BENCH_PRESS", name = "BARBELL_BENCH_PRESS", reps = 8, weightGrams = 80_000.0, durationSeconds = null),
            RemoteExerciseSet(isRest = false, category = "SQUAT", name = "BARBELL_BACK_SQUAT", reps = 5, weightGrams = 90_000.0, durationSeconds = null)
        )

        val entities = StrengthJournalRepository.buildChronologicalSetEntities(
            workoutId = 42L,
            remoteSets = remoteSets,
            fallbackExerciseName = "Unnamed Exercise"
        )

        assertEquals(4, entities.size)
        assertEquals(listOf(0, 1, 2, 3), entities.map { it.setOrder })
        assertEquals(listOf(0, 0, 1, 2), entities.map { it.blockIndex })
        assertEquals("Barbell Back Squat", entities[0].exerciseName)
        assertEquals("Barbell Bench Press", entities[2].exerciseName)
    }

    @Test
    fun computeLastSessionStats_averagesWeightedSetsAndMarksBodyweightMix() {
        val rows = listOf(
            VisibleExerciseSetRow(
                exerciseKey = "PULL_UP:PULL_UP",
                exerciseName = "Pull Up",
                workoutId = 1L,
                startTimeEpochMs = 1000L,
                reps = 10,
                weightGrams = null,
                durationSeconds = null
            ),
            VisibleExerciseSetRow(
                exerciseKey = "PULL_UP:PULL_UP",
                exerciseName = "Pull Up",
                workoutId = 1L,
                startTimeEpochMs = 1000L,
                reps = 8,
                weightGrams = 10_000.0,
                durationSeconds = null
            ),
            VisibleExerciseSetRow(
                exerciseKey = "PULL_UP:PULL_UP",
                exerciseName = "Pull Up",
                workoutId = 1L,
                startTimeEpochMs = 1000L,
                reps = 6,
                weightGrams = 15_000.0,
                durationSeconds = null
            )
        )

        val stats = StrengthJournalRepository.computeLastSessionStats(rows)
        assertEquals(3, stats.setCount)
        assertEquals(8, stats.repsValue)
        assertTrue(stats.repsAreAveraged)
        assertEquals(12_500.0, stats.averageWeightGrams!!, 0.01)
        assertTrue(stats.weightIsAveraged)
        assertTrue(stats.includesBodyweightSets)
        assertNull(stats.durationSeconds)
    }

    @Test
    fun computeLastSessionStats_handlesTimedBodyweightSetsWithoutApproxWhenUniform() {
        val rows = listOf(
            VisibleExerciseSetRow(
                exerciseKey = "PLANK:PLANK",
                exerciseName = "Plank",
                workoutId = 2L,
                startTimeEpochMs = 2000L,
                reps = null,
                weightGrams = null,
                durationSeconds = 60.0
            ),
            VisibleExerciseSetRow(
                exerciseKey = "PLANK:PLANK",
                exerciseName = "Plank",
                workoutId = 2L,
                startTimeEpochMs = 2000L,
                reps = null,
                weightGrams = null,
                durationSeconds = 60.0
            )
        )

        val stats = StrengthJournalRepository.computeLastSessionStats(rows)
        assertEquals(2, stats.setCount)
        assertNull(stats.repsValue)
        assertEquals(60.0, stats.durationSeconds!!, 0.01)
        assertFalse(stats.durationIsAveraged)
        assertNull(stats.averageWeightGrams)
        assertFalse(stats.includesBodyweightSets)
    }
}
