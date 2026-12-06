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
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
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

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    val uiState: StateFlow<WorkoutDetailUiState> = combine(
        repository.observeWorkoutDetail(workoutId),
        repository.userPreferences,
        isResyncing
    ) { detail, prefs, resyncing ->
        WorkoutDetailUiState(
            detail = detail,
            isLoading = false,
            isResyncing = resyncing,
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
                    is SingleActionResult.Failure -> app.getString(R.string.resync_failed, result.detail)
                }
                _snackbarMessages.tryEmit(msg)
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
