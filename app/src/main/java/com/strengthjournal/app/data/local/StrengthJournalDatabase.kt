package com.strengthjournal.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.strengthjournal.app.data.local.dao.StrengthJournalDao
import com.strengthjournal.app.data.local.entity.ExerciseMuscleOverrideEntity
import com.strengthjournal.app.data.local.entity.ExerciseNoteEntity
import com.strengthjournal.app.data.local.entity.ExerciseSetEntity
import com.strengthjournal.app.data.local.entity.WorkoutEntity
import com.strengthjournal.app.data.local.entity.WorkoutNoteEntity

@Database(
    entities = [
        WorkoutEntity::class,
        ExerciseSetEntity::class,
        WorkoutNoteEntity::class,
        ExerciseNoteEntity::class,
        ExerciseMuscleOverrideEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class StrengthJournalDatabase : RoomDatabase() {
    abstract fun strengthJournalDao(): StrengthJournalDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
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

        @Volatile
        private var instance: StrengthJournalDatabase? = null

        fun getInstance(context: Context): StrengthJournalDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    StrengthJournalDatabase::class.java,
                    "strength_journal.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
