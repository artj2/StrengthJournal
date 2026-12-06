package com.strengthjournal.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.strengthjournal.app.StrengthJournalApplication
import com.strengthjournal.app.domain.model.ExerciseHistorySession
import com.strengthjournal.app.domain.model.WeightUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ExerciseHistoryUiState(
    val exerciseKey: String = "",
    val exerciseName: String = "",
    val sessions: List<ExerciseHistorySession> = emptyList(),
    val availableRoutines: List<String> = emptyList(),
    val selectedRoutine: String? = null,
    val highlightedWorkoutId: Long? = null,
    val exerciseNote: String? = null,
    val weightUnit: WeightUnit = WeightUnit.KG
)

class ExerciseHistoryViewModel(
    application: Application,
    private val exerciseKey: String,
    private val initialExerciseName: String,
    private val highlightedWorkoutId: Long?
) : AndroidViewModel(application) {

    private val repository = (application as StrengthJournalApplication).repository
    private val selectedRoutine = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ExerciseHistoryUiState> = combine(
        repository.observeExerciseHistory(exerciseKey),
        repository.observeExerciseNote(exerciseKey),
        repository.userPreferences,
        selectedRoutine
    ) { allSessions, note, prefs, routine ->
        val routines = allSessions
            .map { it.routineName }
            .distinct()
            .sortedWith(String.CASE_INSENSITIVE_ORDER)

        val effectiveRoutine = routine?.takeIf { it in routines }
        val filtered = if (effectiveRoutine == null) {
            allSessions
        } else {
            allSessions.filter { it.routineName == effectiveRoutine }
        }
        val resolvedName = allSessions.firstOrNull()?.sets?.firstOrNull()?.exerciseName
            ?: initialExerciseName

        ExerciseHistoryUiState(
            exerciseKey = exerciseKey,
            exerciseName = resolvedName,
            sessions = filtered,
            availableRoutines = routines,
            selectedRoutine = effectiveRoutine,
            highlightedWorkoutId = highlightedWorkoutId,
            exerciseNote = note,
            weightUnit = prefs.weightUnit
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ExerciseHistoryUiState(
            exerciseKey = exerciseKey,
            exerciseName = initialExerciseName,
            highlightedWorkoutId = highlightedWorkoutId
        )
    )

    fun onRoutineSelected(routine: String?) {
        selectedRoutine.value = routine
    }

    fun saveExerciseNote(text: String) {
        viewModelScope.launch {
            repository.saveExerciseNote(exerciseKey, text)
        }
    }

    class Factory(
        private val application: Application,
        private val exerciseKey: String,
        private val initialExerciseName: String,
        private val highlightedWorkoutId: Long?
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ExerciseHistoryViewModel(
                application = application,
                exerciseKey = exerciseKey,
                initialExerciseName = initialExerciseName,
                highlightedWorkoutId = highlightedWorkoutId
            ) as T
        }
    }
}
