package com.strengthjournal.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.strengthjournal.app.R
import com.strengthjournal.app.StrengthJournalApplication
import com.strengthjournal.app.data.local.PreferencesRepository
import com.strengthjournal.app.data.repository.SingleActionResult
import com.strengthjournal.app.domain.model.ApiKeyDuration
import com.strengthjournal.app.domain.model.DistanceUnit
import com.strengthjournal.app.domain.model.HiddenWorkoutItem
import com.strengthjournal.app.domain.model.SyncRangePreset
import com.strengthjournal.app.domain.model.UserPreferences
import com.strengthjournal.app.domain.model.WeightUnit
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(
        hasApiKey = false,
        apiKeyMaskedPreview = null,
        apiKeySetAtEpochMs = null,
        apiKeyDurationDays = null,
        apiKeyExpiresAtEpochMs = null,
        weightUnit = WeightUnit.KG,
        syncRangePreset = SyncRangePreset.MONTHS_6,
        syncStartEpochMs = PreferencesRepository.computePresetStartEpochMs(SyncRangePreset.MONTHS_6),
        lastSyncedEpochMs = null
    ),
    val hiddenWorkouts: List<HiddenWorkoutItem> = emptyList(),
    val isTestingConnection: Boolean = false
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as StrengthJournalApplication).repository
    private val isTestingConnection = MutableStateFlow(false)

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    val uiState: StateFlow<SettingsUiState> = combine(
        repository.userPreferences,
        repository.observeHiddenWorkouts(),
        isTestingConnection
    ) { prefs, hidden, testing ->
        SettingsUiState(
            preferences = prefs,
            hiddenWorkouts = hidden,
            isTestingConnection = testing
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState()
    )

    fun saveApiKey(rawKey: String, duration: ApiKeyDuration) {
        viewModelScope.launch {
            repository.saveApiKey(rawKey, duration)
        }
    }

    fun removeApiKey() {
        viewModelScope.launch {
            repository.clearApiKey()
        }
    }

    fun testConnection() {
        if (isTestingConnection.value) return
        viewModelScope.launch {
            isTestingConnection.value = true
            try {
                val app = getApplication<Application>()
                val msg = when (val result = repository.testConnection()) {
                    SingleActionResult.Success -> app.getString(R.string.test_connection_success)
                    SingleActionResult.NoApiKey -> app.getString(R.string.sync_error_no_api_key)
                    SingleActionResult.KeyExpiredOrInvalid -> app.getString(R.string.sync_error_key_expired)
                    is SingleActionResult.Failure -> app.getString(R.string.test_connection_failed, result.detail)
                }
                _snackbarMessages.tryEmit(msg)
            } finally {
                isTestingConnection.value = false
            }
        }
    }

    fun setSyncRangePreset(preset: SyncRangePreset) {
        viewModelScope.launch {
            repository.setSyncRangePreset(preset)
        }
    }

    fun setCustomSyncStartDate(startOfDayEpochMs: Long) {
        viewModelScope.launch {
            repository.setCustomSyncStartDate(startOfDayEpochMs)
        }
    }

    fun setWeightUnit(unit: WeightUnit) {
        viewModelScope.launch {
            repository.setWeightUnit(unit)
        }
    }

    fun setDistanceUnit(unit: DistanceUnit) {
        viewModelScope.launch {
            repository.setDistanceUnit(unit)
        }
    }

    fun restoreWorkout(workoutId: Long) {
        viewModelScope.launch {
            repository.restoreWorkout(workoutId)
            val app = getApplication<Application>()
            _snackbarMessages.tryEmit(app.getString(R.string.workout_restored_snackbar))
        }
    }
}
