package com.strengthjournal.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.strengthjournal.app.R
import com.strengthjournal.app.StrengthJournalApplication
import com.strengthjournal.app.data.repository.SyncResult
import com.strengthjournal.app.domain.model.ApiKeyExpiryState
import com.strengthjournal.app.domain.model.WorkoutSummary
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class WorkoutsUiState(
    val workouts: List<WorkoutSummary> = emptyList(),
    val totalWorkoutCount: Int = 0,
    val availableRoutines: List<String> = emptyList(),
    val selectedRoutine: String? = null,
    val searchQuery: String = "",
    val isSyncing: Boolean = false,
    val hasApiKey: Boolean = false,
    val apiKeyExpiryState: ApiKeyExpiryState = ApiKeyExpiryState.NotConfigured
)

class WorkoutsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as StrengthJournalApplication).repository

    private val searchQuery = MutableStateFlow("")
    private val selectedRoutine = MutableStateFlow<String?>(null)
    private val isSyncing = MutableStateFlow(false)

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    val uiState: StateFlow<WorkoutsUiState> = combine(
        repository.observeVisibleWorkouts(),
        repository.userPreferences,
        searchQuery,
        selectedRoutine,
        isSyncing
    ) { allWorkouts, prefs, query, routine, syncing ->
        val routines = allWorkouts
            .map { it.routineName }
            .distinct()
            .sortedWith(String.CASE_INSENSITIVE_ORDER)

        val effectiveRoutine = routine?.takeIf { it in routines }
        val normalizedQuery = query.trim().lowercase()

        val filtered = allWorkouts.filter { workout ->
            val matchesRoutine = effectiveRoutine == null || workout.routineName == effectiveRoutine
            val matchesQuery = normalizedQuery.isEmpty() ||
                workout.routineName.lowercase().contains(normalizedQuery) ||
                workout.exerciseNames.any { it.lowercase().contains(normalizedQuery) }
            matchesRoutine && matchesQuery
        }

        WorkoutsUiState(
            workouts = filtered,
            totalWorkoutCount = allWorkouts.size,
            availableRoutines = routines,
            selectedRoutine = effectiveRoutine,
            searchQuery = query,
            isSyncing = syncing,
            hasApiKey = prefs.hasApiKey,
            apiKeyExpiryState = prefs.expiryState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WorkoutsUiState()
    )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onRoutineSelected(routine: String?) {
        selectedRoutine.value = routine
    }

    fun clearFilters() {
        searchQuery.value = ""
        selectedRoutine.value = null
    }

    fun synchronise() {
        if (isSyncing.value) return
        viewModelScope.launch {
            isSyncing.value = true
            try {
                val app = getApplication<Application>()
                val message = when (val result = repository.synchroniseNewWorkouts()) {
                    is SyncResult.Success -> when {
                        result.addedCount > 0 -> app.resources.getQuantityString(
                            R.plurals.sync_result_added,
                            result.addedCount,
                            result.addedCount
                        )
                        result.totalInRange == 0 -> app.getString(R.string.sync_result_none_in_range)
                        else -> app.getString(R.string.sync_result_up_to_date)
                    }
                    SyncResult.NoApiKey -> app.getString(R.string.sync_error_no_api_key)
                    SyncResult.KeyExpiredOrInvalid -> app.getString(R.string.sync_error_key_expired)
                    is SyncResult.NetworkError -> app.getString(R.string.sync_error_network, result.detail)
                    is SyncResult.Failure -> app.getString(R.string.sync_error_generic, result.detail)
                }
                _snackbarMessages.tryEmit(message)
            } finally {
                isSyncing.value = false
            }
        }
    }
}
