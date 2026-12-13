package com.strengthjournal.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.strengthjournal.app.StrengthJournalApplication
import com.strengthjournal.app.domain.model.ApiKeyExpiryState
import com.strengthjournal.app.domain.model.WorkoutSummary
import com.strengthjournal.app.ui.util.ErrorMessageMapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RoutineOption(
    val name: String,
    val workoutCount: Int
)

data class WorkoutsUiState(
    val isLoading: Boolean = true,
    val workouts: List<WorkoutSummary> = emptyList(),
    val totalWorkoutCount: Int = 0,
    val filteredRoutineOptions: List<RoutineOption> = emptyList(),
    val selectedRoutines: Set<String> = emptySet(),
    val isRoutineFilterMode: Boolean = false,
    val searchQuery: String = "",
    val routineFilterQuery: String = "",
    val isSyncing: Boolean = false,
    val hasApiKey: Boolean = false,
    val apiKeyExpiryState: ApiKeyExpiryState = ApiKeyExpiryState.NotConfigured
)

private data class FilterInputs(
    val searchQuery: String,
    val routineFilterQuery: String,
    val selectedRoutines: Set<String>,
    val isRoutineFilterMode: Boolean
)

class WorkoutsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as StrengthJournalApplication).repository

    private val searchQuery = MutableStateFlow("")
    private val routineFilterQuery = MutableStateFlow("")
    private val selectedRoutines = MutableStateFlow<Set<String>>(emptySet())
    private val isRoutineFilterMode = MutableStateFlow(false)

    private val _snackbarMessages = Channel<String>(Channel.BUFFERED)
    val snackbarMessages: Flow<String> = _snackbarMessages.receiveAsFlow()

    private val filterInputsFlow = combine(
        searchQuery,
        routineFilterQuery,
        selectedRoutines,
        isRoutineFilterMode
    ) { query, filterQuery, routines, filterMode ->
        FilterInputs(
            searchQuery = query,
            routineFilterQuery = filterQuery,
            selectedRoutines = routines,
            isRoutineFilterMode = filterMode
        )
    }

    val uiState: StateFlow<WorkoutsUiState> = combine(
        repository.observeVisibleWorkouts(),
        repository.userPreferences,
        filterInputsFlow,
        repository.isSyncing
    ) { allWorkouts, prefs, filter, syncing ->
        val routineCounts = allWorkouts
            .groupingBy { it.routineName }
            .eachCount()

        val allRoutineOptions = routineCounts.entries
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.key })
            .map { (name, count) -> RoutineOption(name = name, workoutCount = count) }

        val validRoutineNames = routineCounts.keys
        val effectiveSelected = filter.selectedRoutines.filterTo(LinkedHashSet()) { it in validRoutineNames }

        val normalizedRoutineQuery = filter.routineFilterQuery.trim().lowercase()
        val matchingRoutineOptions = if (normalizedRoutineQuery.isEmpty()) {
            allRoutineOptions
        } else {
            allRoutineOptions.filter { it.name.lowercase().contains(normalizedRoutineQuery) }
        }

        val normalizedSearchQuery = filter.searchQuery.trim().lowercase()
        val filteredWorkouts = when {
            effectiveSelected.isNotEmpty() -> {
                allWorkouts.filter { it.routineName in effectiveSelected }
            }
            !filter.isRoutineFilterMode && normalizedSearchQuery.isNotEmpty() -> {
                allWorkouts.filter { workout ->
                    workout.routineName.lowercase().contains(normalizedSearchQuery) ||
                        workout.exerciseNames.any { it.lowercase().contains(normalizedSearchQuery) }
                }
            }
            else -> allWorkouts
        }

        WorkoutsUiState(
            isLoading = false,
            workouts = filteredWorkouts,
            totalWorkoutCount = allWorkouts.size,
            filteredRoutineOptions = matchingRoutineOptions,
            selectedRoutines = effectiveSelected,
            isRoutineFilterMode = filter.isRoutineFilterMode,
            searchQuery = filter.searchQuery,
            routineFilterQuery = filter.routineFilterQuery,
            isSyncing = syncing,
            hasApiKey = prefs.hasApiKey,
            apiKeyExpiryState = prefs.expiryState
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = WorkoutsUiState()
        )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onRoutineFilterQueryChange(query: String) {
        routineFilterQuery.value = query
    }

    fun openRoutineFilterMode() {
        searchQuery.value = ""
        routineFilterQuery.value = ""
        isRoutineFilterMode.value = true
    }

    fun closeRoutineFilterMode() {
        routineFilterQuery.value = ""
        isRoutineFilterMode.value = false
    }

    fun toggleRoutineFilterMode() {
        if (isRoutineFilterMode.value) {
            closeRoutineFilterMode()
        } else {
            openRoutineFilterMode()
        }
    }

    fun toggleRoutineSelection(routineName: String) {
        val current = selectedRoutines.value
        selectedRoutines.value = if (routineName in current) {
            current - routineName
        } else {
            current + routineName
        }
    }

    fun clearRoutineSelection() {
        selectedRoutines.value = emptySet()
        routineFilterQuery.value = ""
    }

    fun clearFilters() {
        searchQuery.value = ""
        routineFilterQuery.value = ""
        selectedRoutines.value = emptySet()
        isRoutineFilterMode.value = false
    }

    fun synchronise() {
        if (repository.isSyncing.value) return
        viewModelScope.launch {
            val app = getApplication<Application>()
            val message = ErrorMessageMapper.formatSyncResult(app, repository.synchroniseNewWorkouts())
            _snackbarMessages.trySend(message)
        }
    }
}
