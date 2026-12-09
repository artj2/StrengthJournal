package com.strengthjournal.app.data.backup

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.os.ParcelFileDescriptor
import com.strengthjournal.app.util.AppLog
import java.io.File

/**
 * Controls Android Auto Backup participation dynamically based on the user's in-app
 * Cloud Backup toggle (default OFF), while always preserving device-to-device transfer
 * and always excluding encrypted Garmin API key storage via XML rules.
 */
class StrengthJournalBackupAgent : BackupAgent() {

    override fun onBackup(
        oldState: ParcelFileDescriptor?,
        data: BackupDataOutput?,
        newState: ParcelFileDescriptor?
    ) {
        // Key-value backup unused; full-file Auto Backup is handled via onFullBackup.
    }

    override fun onRestore(
        data: BackupDataInput?,
        appVersionCode: Int,
        newState: ParcelFileDescriptor?
    ) {
        // Key-value restore unused; full-file restore is handled automatically by BackupAgent.
    }

    override fun onFullBackup(data: FullBackupDataOutput) {
        val isDeviceToDevice = (data.transportFlags and FLAG_DEVICE_TO_DEVICE_TRANSFER) != 0
        val cloudBackupEnabled = BackupSettingsStore.isCloudBackupEnabled(this)

        if (isDeviceToDevice || cloudBackupEnabled) {
            AppLog.d(
                TAG,
                "Running full backup (d2d=$isDeviceToDevice, cloudEnabled=$cloudBackupEnabled)"
            )
            BackupStorageHelper.checkpointWalSync(this)
            deleteDisabledMarker()
            super.onFullBackup(data)
            if (!isDeviceToDevice) {
                BackupSettingsStore.clearQuotaExceededFlag(this)
            }
        } else {
            // Cloud backup is disabled: upload only a 1-byte marker so the OS transport
            // replaces any previous cloud DB snapshot on this backup pass.
            AppLog.d(TAG, "Cloud backup disabled; uploading minimal marker only")
            val marker = ensureDisabledMarker()
            fullBackupFile(marker, data)
        }
    }

    override fun onQuotaExceeded(backupDataBytes: Long, quotaBytes: Long) {
        super.onQuotaExceeded(backupDataBytes, quotaBytes)
        AppLog.w(TAG, "Cloud backup quota exceeded: $backupDataBytes / $quotaBytes bytes")
        BackupSettingsStore.recordQuotaExceeded(this, backupDataBytes, quotaBytes)
    }

    override fun onRestoreFinished() {
        super.onRestoreFinished()
        deleteDisabledMarker()
    }

    private fun ensureDisabledMarker(): File {
        val marker = File(filesDir, DISABLED_MARKER_NAME)
        if (!marker.exists() || marker.length() == 0L) {
            marker.writeBytes(byteArrayOf(0))
        }
        return marker
    }

    private fun deleteDisabledMarker() {
        val marker = File(filesDir, DISABLED_MARKER_NAME)
        if (marker.exists()) {
            marker.delete()
        }
    }

    companion object {
        private const val TAG = "SJBackupAgent"
        private const val DISABLED_MARKER_NAME = "backup_disabled.marker"
    }
}
