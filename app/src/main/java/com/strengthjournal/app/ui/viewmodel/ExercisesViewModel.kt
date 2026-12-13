package com.strengthjournal.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.strengthjournal.app.StrengthJournalApplication
import com.strengthjournal.app.domain.model.ExerciseDirectoryItem
import com.strengthjournal.app.domain.model.MuscleGroup
import com.strengthjournal.app.domain.model.WeightUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

data class MuscleFilterOption(
    val group: MuscleGroup,
    val exerciseCount: Int
)

data class ExercisesUiState(
    val isLoading: Boolean = true,
    val exercises: List<ExerciseDirectoryItem> = emptyList(),
    val totalExerciseCount: Int = 0,
    val filteredMuscleOptions: List<MuscleFilterOption> = emptyList(),
    val selectedMuscles: Set<MuscleGroup> = emptySet(),
    val isMuscleFilterMode: Boolean = false,
    val searchQuery: String = "",
    val muscleFilterQuery: String = "",
    val weightUnit: WeightUnit = WeightUnit.KG
)

private data class ExerciseFilterInputs(
    val searchQuery: String,
    val muscleFilterQuery: String,
    val selectedMuscles: Set<MuscleGroup>,
    val isMuscleFilterMode: Boolean
)

class ExercisesViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as StrengthJournalApplication).repository

    private val searchQuery = MutableStateFlow("")
    private val muscleFilterQuery = MutableStateFlow("")
    private val selectedMuscles = MutableStateFlow<Set<MuscleGroup>>(emptySet())
    private val isMuscleFilterMode = MutableStateFlow(false)

    private val filterInputsFlow = combine(
        searchQuery,
        muscleFilterQuery,
        selectedMuscles,
        isMuscleFilterMode
    ) { query, filterQuery, muscles, filterMode ->
        ExerciseFilterInputs(
            searchQuery = query,
            muscleFilterQuery = filterQuery,
            selectedMuscles = muscles,
            isMuscleFilterMode = filterMode
        )
    }

    val uiState: StateFlow<ExercisesUiState> = combine(
        repository.observeExerciseDirectory(),
        repository.userPreferences,
        filterInputsFlow
    ) { allExercises, prefs, filter ->
        val app = getApplication<Application>()

        val countsByGroup = LinkedHashMap<MuscleGroup, Int>()
        for (group in MuscleGroup.entries) {
            val count = allExercises.count { group in it.muscleGroups }
            if (count > 0) {
                countsByGroup[group] = count
            }
        }

        val allOptions = countsByGroup.entries.map { (group, count) ->
            MuscleFilterOption(group = group, exerciseCount = count)
        }

        val validGroups = countsByGroup.keys
        val effectiveSelected = filter.selectedMuscles.filterTo(LinkedHashSet()) { it in validGroups }

        val normalizedMuscleQuery = filter.muscleFilterQuery.trim().lowercase()
        val matchingOptions = if (normalizedMuscleQuery.isEmpty()) {
            allOptions
        } else {
            allOptions.filter { option ->
                app.getString(option.group.labelRes).lowercase().contains(normalizedMuscleQuery)
            }
        }

        val normalizedSearch = filter.searchQuery.trim().lowercase()
        val filteredExercises = when {
            effectiveSelected.isNotEmpty() -> {
                allExercises.filter { exercise ->
                    exercise.muscleGroups.any { it in effectiveSelected }
                }
            }
            !filter.isMuscleFilterMode && normalizedSearch.isNotEmpty() -> {
                allExercises.filter { exercise ->
                    exercise.exerciseName.lowercase().contains(normalizedSearch) ||
                        exercise.muscleGroups.any { group ->
                            app.getString(group.labelRes).lowercase().contains(normalizedSearch)
                        }
                }
            }
            else -> allExercises
        }

        ExercisesUiState(
            isLoading = false,
            exercises = filteredExercises,
            totalExerciseCount = allExercises.size,
            filteredMuscleOptions = matchingOptions,
            selectedMuscles = effectiveSelected,
            isMuscleFilterMode = filter.isMuscleFilterMode,
            searchQuery = filter.searchQuery,
            muscleFilterQuery = filter.muscleFilterQuery,
            weightUnit = prefs.weightUnit
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ExercisesUiState()
        )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onMuscleFilterQueryChange(query: String) {
        muscleFilterQuery.value = query
    }

    fun openMuscleFilterMode() {
        searchQuery.value = ""
        muscleFilterQuery.value = ""
        isMuscleFilterMode.value = true
    }

    fun closeMuscleFilterMode() {
        muscleFilterQuery.value = ""
        isMuscleFilterMode.value = false
    }

    fun toggleMuscleFilterMode() {
        if (isMuscleFilterMode.value) {
            closeMuscleFilterMode()
        } else {
            openMuscleFilterMode()
        }
    }

    fun toggleMuscleSelection(group: MuscleGroup) {
        val current = selectedMuscles.value
        selectedMuscles.value = if (group in current) {
            current - group
        } else {
            current + group
        }
    }

    fun clearMuscleSelection() {
        selectedMuscles.value = emptySet()
        muscleFilterQuery.value = ""
    }

    fun clearFilters() {
        searchQuery.value = ""
        muscleFilterQuery.value = ""
        selectedMuscles.value = emptySet()
        isMuscleFilterMode.value = false
    }
}
