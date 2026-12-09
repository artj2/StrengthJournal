package com.strengthjournal.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.strengthjournal.app.R
import com.strengthjournal.app.StrengthJournalApplication
import com.strengthjournal.app.data.repository.SingleActionResult
import com.strengthjournal.app.domain.model.WeightUnit
import com.strengthjournal.app.domain.model.WorkoutDetail
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class WorkoutDetailUiState(
    val detail: WorkoutDetail? = null,
    val isLoading: Boolean = true,
    val isResyncing: Boolean = false,
    val weightUnit: WeightUnit = WeightUnit.KG
)

class WorkoutDetailViewModel(
    application: Application,
    private val workoutId: Long
) : AndroidViewModel(application) {

    private val repository = (application as StrengthJournalApplication).repository
    private val isResyncing = MutableStateFlow(false)

    private val _snackbarMessages = Channel<String>(Channel.BUFFERED)
    val snackbarMessages: Flow<String> = _snackbarMessages.receiveAsFlow()

    val uiState: StateFlow<WorkoutDetailUiState> = combine(
        repository.observeWorkoutDetail(workoutId),
        repository.userPreferences,
        isResyncing,
        repository.isSyncing
    ) { detail, prefs, resyncing, globalSyncing ->
        WorkoutDetailUiState(
            detail = detail,
            isLoading = false,
            isResyncing = resyncing || globalSyncing,
            weightUnit = prefs.weightUnit
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WorkoutDetailUiState()
    )

    fun saveWorkoutNote(text: String) {
        viewModelScope.launch {
            repository.saveWorkoutNote(workoutId, text)
        }
    }

    fun hideWorkout(onHidden: () -> Unit) {
        viewModelScope.launch {
            repository.hideWorkout(workoutId)
            onHidden()
        }
    }

    fun resyncWorkout() {
        if (isResyncing.value) return
        viewModelScope.launch {
            isResyncing.value = true
            try {
                val app = getApplication<Application>()
                val msg = when (val result = repository.resyncSingleWorkout(workoutId)) {
                    SingleActionResult.Success -> app.getString(R.string.resync_success)
                    SingleActionResult.NoApiKey -> app.getString(R.string.sync_error_no_api_key)
                    SingleActionResult.KeyExpiredOrInvalid -> app.getString(R.string.sync_error_key_expired)
                    SingleActionResult.AccessDenied -> app.getString(R.string.resync_access_denied)
                    SingleActionResult.SetsUnavailable -> app.getString(R.string.resync_sets_unavailable)
                    SingleActionResult.SyncInProgress -> app.getString(R.string.resync_sync_in_progress)
                    is SingleActionResult.Failure -> app.getString(R.string.resync_failed, result.detail)
                }
                _snackbarMessages.trySend(msg)
            } finally {
                isResyncing.value = false
            }
        }
    }

    class Factory(
        private val application: Application,
        private val workoutId: Long
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WorkoutDetailViewModel(application, workoutId) as T
        }
    }
}
