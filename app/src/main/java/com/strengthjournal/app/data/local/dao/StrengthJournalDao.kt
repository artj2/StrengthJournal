package com.strengthjournal.app.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import com.strengthjournal.app.data.local.entity.ExerciseMuscleOverrideEntity
import com.strengthjournal.app.data.local.entity.ExerciseNoteEntity
import com.strengthjournal.app.data.local.entity.ExerciseSetEntity
import com.strengthjournal.app.data.local.entity.WorkoutEntity
import com.strengthjournal.app.data.local.entity.WorkoutNoteEntity
import kotlinx.coroutines.flow.Flow

data class WorkoutWithSetsAndNote(
    @Embedded val workout: WorkoutEntity,
    @Relation(
        parentColumn = "garminActivityId",
        entityColumn = "workoutId"
    )
    val sets: List<ExerciseSetEntity>,
    @Relation(
        parentColumn = "garminActivityId",
        entityColumn = "workoutId"
    )
    val note: WorkoutNoteEntity?
)

data class ExerciseHistoryRow(
    val workoutId: Long,
    val routineName: String,
    val startTimeEpochMs: Long,
    val setId: Long,
    val setOrder: Int,
    val blockIndex: Int,
    val exerciseKey: String,
    val exerciseName: String,
    val reps: Int?,
    val weightGrams: Double?,
    val durationSeconds: Double?
)

data class ExerciseDirectoryRow(
    val exerciseKey: String,
    val exerciseName: String,
    val sessionCount: Int,
    val lastPerformedEpochMs: Long,
    val hasNote: Boolean
)

@Dao
interface StrengthJournalDao {

    @Transaction
    @Query("SELECT * FROM workouts WHERE isHidden = 0 ORDER BY startTimeEpochMs DESC")
    fun observeVisibleWorkouts(): Flow<List<WorkoutWithSetsAndNote>>

    @Transaction
    @Query("SELECT * FROM workouts WHERE garminActivityId = :workoutId LIMIT 1")
    fun observeWorkoutDetail(workoutId: Long): Flow<WorkoutWithSetsAndNote?>

    @Query("SELECT * FROM workouts WHERE garminActivityId = :workoutId LIMIT 1")
    suspend fun getWorkoutById(workoutId: Long): WorkoutEntity?

    @Query("SELECT garminActivityId FROM workouts")
    suspend fun getAllKnownWorkoutIds(): List<Long>

    @Query("SELECT * FROM workouts WHERE isHidden = 1 ORDER BY startTimeEpochMs DESC")
    fun observeHiddenWorkouts(): Flow<List<WorkoutEntity>>

    @Query(
        """
        SELECT
            w.garminActivityId AS workoutId,
            w.routineName AS routineName,
            w.startTimeEpochMs AS startTimeEpochMs,
            s.id AS setId,
            s.setOrder AS setOrder,
            s.blockIndex AS blockIndex,
            s.exerciseKey AS exerciseKey,
            s.exerciseName AS exerciseName,
            s.reps AS reps,
            s.weightGrams AS weightGrams,
            s.durationSeconds AS durationSeconds
        FROM exercise_sets s
        INNER JOIN workouts w ON w.garminActivityId = s.workoutId
        WHERE w.isHidden = 0 AND s.exerciseKey = :exerciseKey
        ORDER BY w.startTimeEpochMs DESC, s.setOrder ASC
        """
    )
    fun observeExerciseHistory(exerciseKey: String): Flow<List<ExerciseHistoryRow>>

    @Query(
        """
        SELECT
            s.exerciseKey AS exerciseKey,
            MAX(s.exerciseName) AS exerciseName,
            COUNT(DISTINCT s.workoutId) AS sessionCount,
            MAX(w.startTimeEpochMs) AS lastPerformedEpochMs,
            CASE WHEN n.exerciseKey IS NOT NULL AND LENGTH(TRIM(n.noteText)) > 0 THEN 1 ELSE 0 END AS hasNote
        FROM exercise_sets s
        INNER JOIN workouts w ON w.garminActivityId = s.workoutId
        LEFT JOIN exercise_notes n ON n.exerciseKey = s.exerciseKey
        WHERE w.isHidden = 0
        GROUP BY s.exerciseKey
        ORDER BY MAX(s.exerciseName) COLLATE NOCASE ASC
        """
    )
    fun observeExerciseDirectory(): Flow<List<ExerciseDirectoryRow>>

    @Query("SELECT exerciseKey FROM exercise_notes WHERE LENGTH(TRIM(noteText)) > 0")
    fun observeExerciseNoteKeys(): Flow<List<String>>

    @Query("SELECT * FROM exercise_notes WHERE exerciseKey = :exerciseKey LIMIT 1")
    fun observeExerciseNote(exerciseKey: String): Flow<ExerciseNoteEntity?>

    @Query("SELECT * FROM exercise_muscle_overrides")
    fun observeAllExerciseMuscleOverrides(): Flow<List<ExerciseMuscleOverrideEntity>>

    @Query("SELECT * FROM exercise_muscle_overrides WHERE exerciseKey = :exerciseKey LIMIT 1")
    fun observeExerciseMuscleOverride(exerciseKey: String): Flow<ExerciseMuscleOverrideEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExerciseMuscleOverride(override: ExerciseMuscleOverrideEntity)

    @Query("DELETE FROM exercise_muscle_overrides WHERE exerciseKey = :exerciseKey")
    suspend fun deleteExerciseMuscleOverride(exerciseKey: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertWorkoutIgnore(workout: WorkoutEntity): Long

    @Query(
        """
        UPDATE workouts
        SET routineName = :routineName,
            startTimeEpochMs = :startTimeEpochMs,
            durationSeconds = :durationSeconds,
            syncedAtEpochMs = :syncedAtEpochMs
        WHERE garminActivityId = :workoutId
        """
    )
    suspend fun updateWorkoutMetadata(
        workoutId: Long,
        routineName: String,
        startTimeEpochMs: Long,
        durationSeconds: Double,
        syncedAtEpochMs: Long
    )

    @Query("DELETE FROM exercise_sets WHERE workoutId = :workoutId")
    suspend fun deleteSetsForWorkout(workoutId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSets(sets: List<ExerciseSetEntity>)

    @Transaction
    suspend fun saveNewWorkout(workout: WorkoutEntity, sets: List<ExerciseSetEntity>) {
        val insertedId = insertWorkoutIgnore(workout)
        if (insertedId != -1L) {
            if (sets.isNotEmpty()) {
                insertSets(sets)
            }
        }
    }

    @Transaction
    suspend fun resyncWorkout(workout: WorkoutEntity, sets: List<ExerciseSetEntity>) {
        val insertedId = insertWorkoutIgnore(workout)
        if (insertedId == -1L) {
            updateWorkoutMetadata(
                workoutId = workout.garminActivityId,
                routineName = workout.routineName,
                startTimeEpochMs = workout.startTimeEpochMs,
                durationSeconds = workout.durationSeconds,
                syncedAtEpochMs = workout.syncedAtEpochMs
            )
            deleteSetsForWorkout(workout.garminActivityId)
        }
        if (sets.isNotEmpty()) {
            insertSets(sets)
        }
    }

    @Query("UPDATE workouts SET isHidden = :hidden WHERE garminActivityId = :workoutId")
    suspend fun setWorkoutHidden(workoutId: Long, hidden: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkoutNote(note: WorkoutNoteEntity)

    @Query("DELETE FROM workout_notes WHERE workoutId = :workoutId")
    suspend fun deleteWorkoutNote(workoutId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExerciseNote(note: ExerciseNoteEntity)

    @Query("DELETE FROM exercise_notes WHERE exerciseKey = :exerciseKey")
    suspend fun deleteExerciseNote(exerciseKey: String)
}
