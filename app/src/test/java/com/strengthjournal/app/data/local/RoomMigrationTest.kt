package com.strengthjournal.app.data.local

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoomMigrationTest {

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        StrengthJournalDatabase::class.java
    )

    @Test
    fun migrate1To2_preservesWorkoutsAndCreatesMuscleOverridesTable() {
        val dbName = "migration_test_1_2.db"
        helper.createDatabase(dbName, 1).apply {
            execSQL(
                """
                INSERT INTO workouts (garminActivityId, routineName, startTimeEpochMs, durationSeconds, isHidden, syncedAtEpochMs)
                VALUES (1001, 'Push Day', 1735689600000, 3600.0, 0, 1735693200000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO exercise_sets (workoutId, setOrder, blockIndex, exerciseKey, exerciseName, reps, weightGrams, durationSeconds)
                VALUES (1001, 0, 0, 'BENCH_PRESS:BARBELL_BENCH_PRESS', 'Barbell Bench Press', 8, 80000.0, NULL)
                """.trimIndent()
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            2,
            true,
            StrengthJournalDatabase.MIGRATION_1_2
        )

        migrated.query("SELECT routineName FROM workouts WHERE garminActivityId = 1001").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Push Day", cursor.getString(0))
        }

        // Verify the new table is writable with expected columns
        migrated.execSQL(
            """
            INSERT INTO exercise_muscle_overrides (exerciseKey, muscleGroupsCsv, updatedAtEpochMs)
            VALUES ('BENCH_PRESS:BARBELL_BENCH_PRESS', 'CHEST,TRICEPS', 1735693300000)
            """.trimIndent()
        )
        migrated.query("SELECT muscleGroupsCsv FROM exercise_muscle_overrides WHERE exerciseKey = 'BENCH_PRESS:BARBELL_BENCH_PRESS'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("CHEST,TRICEPS", cursor.getString(0))
        }
        migrated.close()
    }

    @Test
    fun migrate2To3_preservesOverridesAndCreatesGarminActivitiesTable() {
        val dbName = "migration_test_2_3.db"
        helper.createDatabase(dbName, 2).apply {
            execSQL(
                """
                INSERT INTO exercise_muscle_overrides (exerciseKey, muscleGroupsCsv, updatedAtEpochMs)
                VALUES ('SQUAT:BARBELL_BACK_SQUAT', 'QUADS,GLUTES', 1735693300000)
                """.trimIndent()
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            3,
            true,
            StrengthJournalDatabase.MIGRATION_2_3
        )

        migrated.query("SELECT muscleGroupsCsv FROM exercise_muscle_overrides WHERE exerciseKey = 'SQUAT:BARBELL_BACK_SQUAT'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("QUADS,GLUTES", cursor.getString(0))
        }

        migrated.execSQL(
            """
            INSERT INTO garmin_activities (
                garminActivityId, activityName, activityTypeKey, startTimeEpochMs,
                durationSeconds, distanceMeters, averageSpeedMps, averageHr, maxHr,
                elevationGainMeters, calories, syncedAtEpochMs
            ) VALUES (
                2002, 'Morning Run', 'running', 1735776000000,
                1800.0, 5000.0, 2.77, 152, 174, 45.0, 380, 1735779600000
            )
            """.trimIndent()
        )
        migrated.query("SELECT activityName, distanceMeters FROM garmin_activities WHERE garminActivityId = 2002").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Morning Run", cursor.getString(0))
            assertEquals(5000.0, cursor.getDouble(1), 0.001)
        }
        migrated.close()
    }

    @Test
    fun migrate3To4_preservesActivitiesAndCreatesTrainingPlanWeeksTable() {
        val dbName = "migration_test_3_4.db"
        helper.createDatabase(dbName, 3).apply {
            execSQL(
                """
                INSERT INTO garmin_activities (
                    garminActivityId, activityName, activityTypeKey, startTimeEpochMs,
                    durationSeconds, distanceMeters, averageSpeedMps, averageHr, maxHr,
                    elevationGainMeters, calories, syncedAtEpochMs
                ) VALUES (
                    4004, 'Trail Run', 'running', 1735776000000,
                    2400.0, 6000.0, 2.5, 148, 168, 80.0, 420, 1735779600000
                )
                """.trimIndent()
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            4,
            true,
            StrengthJournalDatabase.MIGRATION_3_4
        )

        migrated.query("SELECT activityName FROM garmin_activities WHERE garminActivityId = 4004").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Trail Run", cursor.getString(0))
        }

        migrated.execSQL(
            """
            INSERT INTO training_plan_weeks (
                weekKey, planName, weekTitle, phase, startDate, endDate,
                rawJson, completedWorkoutKeysCsv, importedAtEpochMs
            ) VALUES (
                '2026-12-14_2026-12-20', 'Backyard Ultra', 'Rebuild 2', 'Rebuild',
                '2026-12-14', '2026-12-20', '{}', '2026-12-14#0', 1735866000000
            )
            """.trimIndent()
        )
        migrated.query("SELECT weekTitle, completedWorkoutKeysCsv FROM training_plan_weeks WHERE weekKey = '2026-12-14_2026-12-20'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Rebuild 2", cursor.getString(0))
            assertEquals("2026-12-14#0", cursor.getString(1))
        }
        migrated.close()
    }

    @Test
    fun migrate1To4_opensCleanlyWithRoomDatabaseBuilder() {
        val dbName = "migration_test_1_4.db"
        helper.createDatabase(dbName, 1).apply {
            execSQL(
                """
                INSERT INTO workouts (garminActivityId, routineName, startTimeEpochMs, durationSeconds, isHidden, syncedAtEpochMs)
                VALUES (3003, 'Leg Day', 1735862400000, 2700.0, 0, 1735866000000)
                """.trimIndent()
            )
            close()
        }

        val db = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext(),
            StrengthJournalDatabase::class.java,
            dbName
        )
            .addMigrations(
                StrengthJournalDatabase.MIGRATION_1_2,
                StrengthJournalDatabase.MIGRATION_2_3,
                StrengthJournalDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()

        try {
            db.openHelper.writableDatabase.query("SELECT routineName FROM workouts WHERE garminActivityId = 3003").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Leg Day", cursor.getString(0))
            }
        } finally {
            db.close()
        }
    }
}
