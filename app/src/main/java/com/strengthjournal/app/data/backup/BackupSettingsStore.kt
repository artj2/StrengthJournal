package com.strengthjournal.app.data.backup

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CloudBackupSettings(
    val enabled: Boolean = false,
    val hasEverBeenEnabled: Boolean = false,
    val quotaExceeded: Boolean = false,
    val lastExceededDataBytes: Long = 0L,
    val lastQuotaBytes: Long = BackupStorageHelper.ANDROID_AUTO_BACKUP_QUOTA_BYTES
)

/**
 * Lightweight SharedPreferences store (excluded from both cloud backup and device transfer)
 * so [StrengthJournalBackupAgent] can synchronously read the user's cloud-backup toggle and
 * persist [android.app.backup.BackupAgent.onQuotaExceeded] events without coroutine contention.
 */
class BackupSettingsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(readState())
    val state: StateFlow<CloudBackupSettings> = _state.asStateFlow()

    fun refresh() {
        _state.value = readState()
    }

    fun setCloudBackupEnabled(enabled: Boolean) {
        prefs.edit().apply {
            putBoolean(KEY_CLOUD_BACKUP_ENABLED, enabled)
            if (enabled) {
                putBoolean(KEY_HAS_EVER_BEEN_ENABLED, true)
                putBoolean(KEY_QUOTA_EXCEEDED, false)
            }
            apply()
        }
        _state.value = readState()
    }

    fun clearQuotaExceeded() {
        prefs.edit()
            .putBoolean(KEY_QUOTA_EXCEEDED, false)
            .apply()
        _state.value = readState()
    }

    private fun readState(): CloudBackupSettings {
        return CloudBackupSettings(
            enabled = prefs.getBoolean(KEY_CLOUD_BACKUP_ENABLED, false),
            hasEverBeenEnabled = prefs.getBoolean(KEY_HAS_EVER_BEEN_ENABLED, false),
            quotaExceeded = prefs.getBoolean(KEY_QUOTA_EXCEEDED, false),
            lastExceededDataBytes = prefs.getLong(KEY_LAST_EXCEEDED_DATA_BYTES, 0L),
            lastQuotaBytes = prefs.getLong(
                KEY_LAST_QUOTA_BYTES,
                BackupStorageHelper.ANDROID_AUTO_BACKUP_QUOTA_BYTES
            )
        )
    }

    companion object {
        const val PREFS_NAME = "cloud_backup_control_prefs"
        private const val KEY_CLOUD_BACKUP_ENABLED = "cloud_backup_enabled"
        private const val KEY_HAS_EVER_BEEN_ENABLED = "cloud_backup_ever_enabled"
        private const val KEY_QUOTA_EXCEEDED = "cloud_backup_quota_exceeded"
        private const val KEY_LAST_EXCEEDED_DATA_BYTES = "cloud_backup_last_exceeded_bytes"
        private const val KEY_LAST_QUOTA_BYTES = "cloud_backup_last_quota_bytes"

        fun isCloudBackupEnabled(context: Context): Boolean {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return prefs.getBoolean(KEY_CLOUD_BACKUP_ENABLED, false)
        }

        fun recordQuotaExceeded(context: Context, backupDataBytes: Long, quotaBytes: Long) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putBoolean(KEY_QUOTA_EXCEEDED, true)
                .putLong(KEY_LAST_EXCEEDED_DATA_BYTES, backupDataBytes)
                .putLong(KEY_LAST_QUOTA_BYTES, quotaBytes)
                .apply()
        }

        fun clearQuotaExceededFlag(context: Context) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (prefs.getBoolean(KEY_QUOTA_EXCEEDED, false)) {
                prefs.edit().putBoolean(KEY_QUOTA_EXCEEDED, false).apply()
            }
        }
    }
}
