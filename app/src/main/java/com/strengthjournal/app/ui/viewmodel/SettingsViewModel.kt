package com.strengthjournal.app.ui.viewmodel

import android.app.Application
import android.app.backup.BackupManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.strengthjournal.app.R
import com.strengthjournal.app.StrengthJournalApplication
import com.strengthjournal.app.data.backup.BackupStorageHelper
import com.strengthjournal.app.data.backup.CloudBackupSettings
import com.strengthjournal.app.data.local.PreferencesRepository
import com.strengthjournal.app.domain.model.ApiKeyDuration
import com.strengthjournal.app.domain.model.DistanceUnit
import com.strengthjournal.app.domain.model.HiddenWorkoutItem
import com.strengthjournal.app.domain.model.SyncRangePreset
import com.strengthjournal.app.domain.model.UserPreferences
import com.strengthjournal.app.domain.model.WeightUnit
import com.strengthjournal.app.ui.util.ErrorMessageMapper
import com.strengthjournal.app.ui.util.Formatters
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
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
    val isTestingConnection: Boolean = false,
    val cloudBackupSettings: CloudBackupSettings = CloudBackupSettings(),
    val estimatedBackupBytes: Long? = null,
    val isCompactingDatabase: Boolean = false
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val appInstance = application as StrengthJournalApplication
    private val repository = appInstance.repository
    private val backupSettingsStore = appInstance.backupSettingsStore
    private val isTestingConnection = MutableStateFlow(false)
    private val estimatedBackupBytes = MutableStateFlow<Long?>(null)
    private val isCompactingDatabase = MutableStateFlow(false)

    private val _snackbarMessages = Channel<String>(Channel.BUFFERED)
    val snackbarMessages: Flow<String> = _snackbarMessages.receiveAsFlow()

    private val backupUiFlow = combine(
        backupSettingsStore.state,
        estimatedBackupBytes,
        isCompactingDatabase
    ) { backupSettings, estimatedBytes, compacting ->
        Triple(backupSettings, estimatedBytes, compacting)
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        repository.userPreferences,
        repository.observeHiddenWorkouts(),
        isTestingConnection,
        backupUiFlow
    ) { prefs, hidden, testing, (backupSettings, estimatedBytes, compacting) ->
        SettingsUiState(
            preferences = prefs,
            hiddenWorkouts = hidden,
            isTestingConnection = testing,
            cloudBackupSettings = backupSettings,
            estimatedBackupBytes = estimatedBytes,
            isCompactingDatabase = compacting
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState()
    )

    init {
        refreshBackupInfo()
    }

    fun refreshBackupInfo() {
        backupSettingsStore.refresh()
        viewModelScope.launch {
            estimatedBackupBytes.value = BackupStorageHelper.measureBackupSizeBytes(appInstance)
        }
    }

    fun setCloudBackupEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                val measuredBytes = BackupStorageHelper.measureBackupSizeBytes(appInstance)
                estimatedBackupBytes.value = measuredBytes
                if (measuredBytes > BackupStorageHelper.ANDROID_AUTO_BACKUP_QUOTA_BYTES) {
                    val sizeText = Formatters.formatStorageSize(appInstance, measuredBytes)
                    val limitText = Formatters.formatStorageSize(
                        appInstance,
                        BackupStorageHelper.ANDROID_AUTO_BACKUP_QUOTA_BYTES
                    )
                    _snackbarMessages.trySend(
                        appInstance.getString(
                            R.string.cloud_backup_over_quota_snackbar,
                            sizeText,
                            limitText
                        )
                    )
                    return@launch
                }
                backupSettingsStore.setCloudBackupEnabled(true)
                runCatching { BackupManager.dataChanged(appInstance.packageName) }
            } else {
                backupSettingsStore.setCloudBackupEnabled(false)
                runCatching { BackupManager.dataChanged(appInstance.packageName) }
            }
        }
    }

    fun compactDatabase() {
        if (isCompactingDatabase.value) return
        viewModelScope.launch {
            isCompactingDatabase.value = true
            try {
                val newSize = BackupStorageHelper.checkpointAndCompactDatabase(
                    database = appInstance.database,
                    context = appInstance
                )
                estimatedBackupBytes.value = newSize
                if (newSize <= BackupStorageHelper.ANDROID_AUTO_BACKUP_QUOTA_BYTES) {
                    backupSettingsStore.clearQuotaExceeded()
                }
                val sizeText = Formatters.formatStorageSize(appInstance, newSize)
                _snackbarMessages.trySend(
                    appInstance.getString(R.string.cloud_backup_compacted_snackbar, sizeText)
                )
            } finally {
                isCompactingDatabase.value = false
            }
        }
    }

    fun saveApiKey(rawKey: String, duration: ApiKeyDuration) {
        viewModelScope.launch {
            val saved = repository.saveApiKey(rawKey, duration)
            if (!saved) {
                _snackbarMessages.trySend(appInstance.getString(R.string.api_key_invalid_characters_error))
            }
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
                val msg = ErrorMessageMapper.formatTestConnectionResult(
                    appInstance,
                    repository.testConnection()
                )
                _snackbarMessages.trySend(msg)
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
            _snackbarMessages.trySend(appInstance.getString(R.string.workout_restored_snackbar))
        }
    }
}
