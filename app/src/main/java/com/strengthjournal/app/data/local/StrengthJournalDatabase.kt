package com.strengthjournal.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.strengthjournal.app.data.local.dao.StrengthJournalDao
import com.strengthjournal.app.data.local.dao.TrainingPlanDao
import com.strengthjournal.app.data.local.entity.ExerciseMuscleOverrideEntity
import com.strengthjournal.app.data.local.entity.ExerciseNoteEntity
import com.strengthjournal.app.data.local.entity.ExerciseSetEntity
import com.strengthjournal.app.data.local.entity.GarminActivityEntity
import com.strengthjournal.app.data.local.entity.TrainingPlanWeekEntity
import com.strengthjournal.app.data.local.entity.WorkoutEntity
import com.strengthjournal.app.data.local.entity.WorkoutNoteEntity

@Database(
    entities = [
        WorkoutEntity::class,
        ExerciseSetEntity::class,
        WorkoutNoteEntity::class,
        ExerciseNoteEntity::class,
        ExerciseMuscleOverrideEntity::class,
        GarminActivityEntity::class,
        TrainingPlanWeekEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class StrengthJournalDatabase : RoomDatabase() {
    abstract fun strengthJournalDao(): StrengthJournalDao
    abstract fun trainingPlanDao(): TrainingPlanDao

    companion object {
        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `exercise_muscle_overrides` (
                        `exerciseKey` TEXT NOT NULL,
                        `muscleGroupsCsv` TEXT NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`exerciseKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `garmin_activities` (
                        `garminActivityId` INTEGER NOT NULL,
                        `activityName` TEXT NOT NULL,
                        `activityTypeKey` TEXT NOT NULL,
                        `startTimeEpochMs` INTEGER NOT NULL,
                        `durationSeconds` REAL NOT NULL,
                        `distanceMeters` REAL,
                        `averageSpeedMps` REAL,
                        `averageHr` INTEGER,
                        `maxHr` INTEGER,
                        `elevationGainMeters` REAL,
                        `calories` INTEGER,
                        `syncedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`garminActivityId`)
                    )
                    """.trimIndent()
                )
            }
        }

        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `training_plan_weeks` (
                        `weekKey` TEXT NOT NULL,
                        `planName` TEXT NOT NULL,
                        `weekTitle` TEXT NOT NULL,
                        `phase` TEXT,
                        `startDate` TEXT NOT NULL,
                        `endDate` TEXT NOT NULL,
                        `rawJson` TEXT NOT NULL,
                        `completedWorkoutKeysCsv` TEXT NOT NULL,
                        `importedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`weekKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var instance: StrengthJournalDatabase? = null

        fun getInstance(context: Context): StrengthJournalDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    StrengthJournalDatabase::class.java,
                    "strength_journal.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
