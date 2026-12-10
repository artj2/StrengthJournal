package com.strengthjournal.app.data.remote

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.Base64

class GarminJsonParserTest {

    @Test
    fun parseExerciseSets_explicitGramsAndNestedHighestProbability() {
        val json = """
            {
              "exerciseSets": [
                {
                  "setType": "ACTIVE",
                  "repetitionCount": 8,
                  "weight": 80000.0,
                  "weightUnit": "gram",
                  "exercises": [
                    { "category": "BENCH_PRESS", "name": "INCLINE_BENCH_PRESS", "probability": 30.0 },
                    { "category": "BENCH_PRESS", "name": "BARBELL_BENCH_PRESS", "probability": 95.0 }
                  ]
                },
                {
                  "setType": "REST",
                  "duration": 90.0
                }
              ]
            }
        """.trimIndent()

        val sets = GarminJsonParser.parseExerciseSetsJsonIfPresent(json)
        assertNotNull(sets)
        assertEquals(2, sets!!.size)

        val active = sets[0]
        assertFalse(active.isRest)
        assertEquals("BENCH_PRESS", active.category)
        assertEquals("BARBELL_BENCH_PRESS", active.name)
        assertEquals(8, active.reps)
        assertEquals(80_000.0, active.weightGrams!!, 0.01)

        val rest = sets[1]
        assertTrue(rest.isRest)
        assertEquals(90.0, rest.durationSeconds!!, 0.01)
    }

    @Test
    fun parseExerciseSets_infersKilogramsFromVolumeRatio() {
        val json = """
            [
              {
                "setType": "ACTIVE",
                "reps": 10,
                "weight": 60.0,
                "volume": 600.0,
                "exerciseCategory": "SQUAT",
                "exerciseName": "BARBELL_BACK_SQUAT"
              }
            ]
        """.trimIndent()

        val sets = GarminJsonParser.parseExerciseSetsJsonIfPresent(json)!!
        assertEquals(1, sets.size)
        assertEquals("SQUAT", sets[0].category)
        assertEquals("BARBELL_BACK_SQUAT", sets[0].name)
        assertEquals(60_000.0, sets[0].weightGrams!!, 0.01)
    }

    @Test
    fun parseExerciseSets_infersGramsFromVolumeRatio() {
        val json = """
            [
              {
                "setType": "ACTIVE",
                "reps": 5,
                "weight": 100000.0,
                "volume": 500.0,
                "category": "DEADLIFT",
                "name": "BARBELL_DEADLIFT"
              }
            ]
        """.trimIndent()

        val sets = GarminJsonParser.parseExerciseSetsJsonIfPresent(json)!!
        assertEquals(1, sets.size)
        assertEquals(100_000.0, sets[0].weightGrams!!, 0.01)
    }

    @Test
    fun parseExerciseSets_convertsExplicitPoundsToGrams() {
        val json = """
            [
              {
                "setType": "ACTIVE",
                "repetitions": 5,
                "weight": 100.0,
                "unitKey": "lbs",
                "exerciseCategory": "ROW",
                "exerciseName": "BENT_OVER_ROW"
              }
            ]
        """.trimIndent()

        val sets = GarminJsonParser.parseExerciseSetsJsonIfPresent(json)!!
        assertEquals(1, sets.size)
        assertEquals(45_359.237, sets[0].weightGrams!!, 0.01)
    }

    @Test
    fun parseExerciseSets_distinguishesEmptyArrayFromMissingKey() {
        assertEquals(emptyList<RemoteExerciseSet>(), GarminJsonParser.parseExerciseSetsJsonIfPresent("""{"exerciseSets":[]}"""))
        assertNull(GarminJsonParser.parseExerciseSetsJsonIfPresent("""{"activityId":123}"""))
    }

    @Test
    fun parseIsoOrGarminGmt_supportsMultipleFormats() {
        val expected = Instant.parse("2026-03-15T14:30:00Z").toEpochMilli()
        assertEquals(expected, GarminJsonParser.parseIsoOrGarminGmt("2026-03-15T14:30:00Z"))
        assertEquals(expected, GarminJsonParser.parseIsoOrGarminGmt("2026-03-15 14:30:00"))
        assertEquals(expected, GarminJsonParser.parseIsoOrGarminGmt("2026-03-15 14:30:00.0"))
        assertEquals(expected, GarminJsonParser.parseIsoOrGarminGmt("2026-03-15T14:30:00.000"))
        assertNull(GarminJsonParser.parseIsoOrGarminGmt("not-a-timestamp"))
    }

    @Test
    fun parseRemoteGarminActivity_parsesStrengthAndComputesFallbackSpeed() {
        val runJson = JSONObject(
            """
            {
              "activityId": 5001,
              "activityName": "Evening Run",
              "activityType": { "typeKey": "running" },
              "beginTimestamp": 1735689600000,
              "duration": 1000.0,
              "distance": 3000.0,
              "averageHR": 150.0,
              "maxHR": 175.0,
              "elevationGain": 42.5,
              "calories": 310.0
            }
            """.trimIndent()
        )
        val run = GarminJsonParser.parseRemoteGarminActivity(runJson, "Strength", "Activity")!!
        assertFalse(run.isStrength)
        assertEquals("running", run.activityTypeKey)
        assertEquals(3.0, run.averageSpeedMps!!, 0.001)
        assertEquals(150, run.averageHr)
        assertEquals(175, run.maxHr)
        assertEquals(42.5, run.elevationGainMeters!!, 0.001)
        assertEquals(310, run.calories)

        val strengthJson = JSONObject(
            """
            {
              "activityId": 5002,
              "activityName": "",
              "activityType": { "typeKey": "strength_training" },
              "startTimeGMT": "2026-01-01 10:00:00",
              "duration": 2400.0
            }
            """.trimIndent()
        )
        val strength = GarminJsonParser.parseRemoteGarminActivity(strengthJson, "Strength Training", "Activity")!!
        assertTrue(strength.isStrength)
        assertEquals("Strength Training", strength.activityName)
        assertNull(strength.distanceMeters)
    }

    @Test
    fun extractJwtExpiryEpochMs_parsesExpClaim() {
        val header = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"alg":"RS256"}""".toByteArray())
        val payload = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"exp":1800000000}""".toByteArray())
        val token = "$header.$payload.sig"
        assertEquals(1_800_000_000_000L, GarminJsonParser.extractJwtExpiryEpochMs(token))
        assertNull(GarminJsonParser.extractJwtExpiryEpochMs("not-a-jwt"))
    }
}
