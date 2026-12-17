package com.strengthjournal.app.data.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainingPlanParserTest {

    @Test
    fun parse_fullWeeklyPlanWithRunFootStrengthRestAndPolymorphicFields() {
        val sampleJson = """
            {
              "plan": "Beecraigs Backyard Ultra training plan",
              "week": {
                "title": "Rebuild 2",
                "phase": "Rebuild",
                "startDate": "2026-12-14",
                "endDate": "2026-12-20",
                "focus": "Strides start this week if the knee and shin are quiet.",
                "plannedRunningKm": 24.7,
                "longestRunKm": 7.7,
                "hikeHours": 0
              },
              "units": {
                "distance": "km",
                "weight": "kg",
                "heartRate": "bpm",
                "time": "seconds"
              },
              "notes": [
                "Barbell weights are plates on one side.",
                "restSec is a suggested rest between sets."
              ],
              "heartRate": {
                "maxEstimate": 196,
                "easy": { "maxBpm": 150 },
                "longRun": { "maxBpm": 150, "minBpm": 135 },
                "hills": { "maxBpm": 185, "minBpm": 170, "note": "by the end of each rep" }
              },
              "days": [
                {
                  "date": "2026-12-14",
                  "weekday": "Monday",
                  "workouts": [
                    {
                      "type": "run",
                      "name": "Easy 6 km",
                      "distanceKm": 6,
                      "heartRate": { "maxBpm": 150 },
                      "steps": [
                        {
                          "step": "run",
                          "distanceKm": 6,
                          "intensity": "easy",
                          "heartRate": { "maxBpm": 150 }
                        }
                      ],
                      "description": "Easy and conversational."
                    },
                    {
                      "type": "foot",
                      "name": "Weekly foot session, 20–30 minutes",
                      "rest": "Rest 30 seconds between sets.",
                      "progression": "Rate effort 0 to 10.",
                      "exercises": [
                        {
                          "order": 1,
                          "name": "Massage",
                          "how": "Massage the sole.",
                          "dose": "20 seconds each foot."
                        },
                        {
                          "order": 4,
                          "name": "Foot tapping",
                          "how": "Tap forefeet fast.",
                          "levels": [
                            "Level 1: 1 × 30",
                            "Level 2: 2 × 30"
                          ]
                        }
                      ]
                    }
                  ]
                },
                {
                  "date": "2026-12-15",
                  "weekday": "Tuesday",
                  "workouts": [
                    {
                      "type": "run",
                      "name": "Easy 5 km",
                      "distanceKm": 5,
                      "steps": [
                        { "step": "run", "distanceKm": 5, "intensity": "easy" },
                        {
                          "step": "repeat",
                          "count": 4,
                          "steps": [
                            { "step": "interval", "durationSec": 20, "description": "stride" },
                            { "step": "recovery", "description": "walk back" }
                          ]
                        }
                      ]
                    }
                  ]
                },
                {
                  "date": "2026-12-16",
                  "weekday": "Wednesday",
                  "workouts": [
                    { "type": "rest", "name": "Rest", "description": "Rest day. A walk is fine." }
                  ]
                },
                {
                  "date": "2026-12-20",
                  "weekday": "Sunday",
                  "workouts": [
                    {
                      "type": "strength",
                      "session": "B",
                      "name": "Strength B: running strength",
                      "exercises": [
                        {
                          "order": 1,
                          "name": "Jumps",
                          "load": "paused until 14 days of 0 shin pain",
                          "restSec": 90,
                          "prescription": "Not yet.",
                          "cue": "Do these first.",
                          "levels": [
                            { "level": "Level 1", "exercises": "Pogo hops 2 × 15." },
                            { "level": "Level 2", "exercises": "Pogo hops 3 × 20." }
                          ]
                        },
                        {
                          "order": 3,
                          "name": "Barbell split squat",
                          "sets": 3,
                          "reps": 6,
                          "repsPer": "each leg",
                          "repsInReserve": 2,
                          "weightKg": 25,
                          "restSec": 120
                        },
                        {
                          "order": 2,
                          "name": "Barbell reverse lunge",
                          "sets": 3,
                          "reps": 6,
                          "repsInReserve": "3 for the first two weeks, then 2",
                          "weightKg": 15
                        }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val result = TrainingPlanParser.parse(sampleJson, completedWorkoutIds = setOf("2026-12-14#0"))
        assertTrue(result is PlanParseResult.Success)
        val week = (result as PlanParseResult.Success).week

        assertEquals("2026-12-14_2026-12-20", week.weekKey)
        assertEquals("Beecraigs Backyard Ultra training plan", week.planName)
        assertEquals("Rebuild 2", week.title)
        assertEquals("Rebuild", week.phase)
        assertEquals(24.7, week.plannedRunningKm!!, 0.001)
        assertEquals(7.7, week.longestRunKm!!, 0.001)
        assertEquals(0.0, week.hikeHours!!, 0.001)
        assertEquals(2, week.notes.size)
        assertEquals(196, week.heartRate?.maxEstimate)
        assertEquals(3, week.heartRate?.zones?.size)
        assertEquals(5, week.totalWorkoutCount)
        assertEquals(1, week.completedWorkoutCount)

        // Foot levels (plain strings)
        val foot = week.days[0].workouts[1]
        assertEquals("foot", foot.type)
        assertEquals("Rest 30 seconds between sets.", foot.restGuidance)
        assertEquals(2, foot.exercises.size)
        assertEquals("20 seconds each foot.", foot.exercises[0].dose)
        assertNull(foot.exercises[1].levels[0].label)
        assertEquals("Level 1: 1 × 30", foot.exercises[1].levels[0].text)

        // Nested repeat steps on Tuesday
        val tuesdayRun = week.days[1].workouts[0]
        assertEquals(2, tuesdayRun.steps.size)
        val repeat = tuesdayRun.steps[1]
        assertEquals("repeat", repeat.stepType)
        assertEquals(4, repeat.repeatCount)
        assertEquals(2, repeat.subSteps.size)
        assertEquals(20, repeat.subSteps[0].durationSec)

        // Strength exercises sorted by order, polymorphic levels & repsInReserve (int + string)
        val strength = week.days[3].workouts[0]
        assertEquals("B", strength.session)
        assertEquals(listOf(1, 2, 3), strength.exercises.map { it.order })
        assertEquals("Level 1", strength.exercises[0].levels[0].label)
        assertEquals("Pogo hops 2 × 15.", strength.exercises[0].levels[0].text)
        assertEquals("3 for the first two weeks, then 2", strength.exercises[1].repsInReserve)
        assertEquals("2", strength.exercises[2].repsInReserve)
        assertNotNull(strength.exercises[2].weightKg)
        assertEquals(25.0, strength.exercises[2].weightKg!!, 0.001)
    }

    @Test
    fun parse_returnsExpectedErrorsForMalformedInputs() {
        assertEquals(
            PlanParseResult.Error(PlanParseError.EMPTY_INPUT),
            TrainingPlanParser.parse("   ")
        )
        assertEquals(
            PlanParseResult.Error(PlanParseError.INVALID_JSON),
            TrainingPlanParser.parse("not json at all")
        )
        assertEquals(
            PlanParseResult.Error(PlanParseError.MISSING_WEEK_OR_DATES),
            TrainingPlanParser.parse("""{"days": [{"date": "2026-12-14", "workouts": []}]}""")
        )
        assertEquals(
            PlanParseResult.Error(PlanParseError.NO_DAYS),
            TrainingPlanParser.parse("""{"week": {"startDate": "2026-12-14", "endDate": "2026-12-20"}, "days": []}""")
        )
    }

    @Test
    fun encodeAndDecodeCompletedIds_roundTripsCleanly() {
        val original = setOf("2026-12-14#1", "2026-12-14#0", "2026-12-17#0")
        val encoded = TrainingPlanParser.encodeCompletedIds(original)
        assertEquals("2026-12-14#0,2026-12-14#1,2026-12-17#0", encoded)
        assertEquals(original, TrainingPlanParser.decodeCompletedIds(encoded))
        assertEquals(emptySet<String>(), TrainingPlanParser.decodeCompletedIds(""))
    }
}
