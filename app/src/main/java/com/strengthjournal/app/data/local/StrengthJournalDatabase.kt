package com.strengthjournal.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.strengthjournal.app.data.local.dao.StrengthJournalDao
import com.strengthjournal.app.data.local.entity.ExerciseNoteEntity
import com.strengthjournal.app.data.local.entity.ExerciseSetEntity
import com.strengthjournal.app.data.local.entity.WorkoutEntity
import com.strengthjournal.app.data.local.entity.WorkoutNoteEntity

@Database(
    entities = [
        WorkoutEntity::class,
        ExerciseSetEntity::class,
        WorkoutNoteEntity::class,
        ExerciseNoteEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class StrengthJournalDatabase : RoomDatabase() {
    abstract fun strengthJournalDao(): StrengthJournalDao

    companion object {
        @Volatile
        private var instance: StrengthJournalDatabase? = null

        fun getInstance(context: Context): StrengthJournalDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    StrengthJournalDatabase::class.java,
                    "strength_journal.db"
                ).build().also { instance = it }
            }
        }
    }
}
