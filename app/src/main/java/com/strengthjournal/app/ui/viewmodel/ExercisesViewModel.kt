package com.strengthjournal.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.strengthjournal.app.StrengthJournalApplication
import com.strengthjournal.app.domain.model.ExerciseDirectoryItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ExercisesUiState(
    val exercises: List<ExerciseDirectoryItem> = emptyList(),
    val totalExerciseCount: Int = 0,
    val searchQuery: String = ""
)

class ExercisesViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as StrengthJournalApplication).repository
    private val searchQuery = MutableStateFlow("")

    val uiState: StateFlow<ExercisesUiState> = combine(
        repository.observeExerciseDirectory(),
        searchQuery
    ) { allExercises, query ->
        val normalized = query.trim().lowercase()
        val filtered = if (normalized.isEmpty()) {
            allExercises
        } else {
            allExercises.filter { it.exerciseName.lowercase().contains(normalized) }
        }
        ExercisesUiState(
            exercises = filtered,
            totalExerciseCount = allExercises.size,
            searchQuery = query
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ExercisesUiState()
    )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }
}
