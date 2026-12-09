package com.strengthjournal.app.ui.util

import android.content.Context
import com.strengthjournal.app.R
import com.strengthjournal.app.data.repository.SingleActionResult
import com.strengthjournal.app.data.repository.SyncResult

object ErrorMessageMapper {

    fun formatSyncResult(context: Context, result: SyncResult): String {
        return when (result) {
            is SyncResult.Success -> when {
                result.addedCount > 0 -> context.resources.getQuantityString(
                    R.plurals.sync_result_added,
                    result.addedCount,
                    result.addedCount
                )
                result.totalInRange == 0 -> context.getString(R.string.sync_result_none_in_range)
                else -> context.getString(R.string.sync_result_up_to_date)
            }
            SyncResult.AlreadyInProgress -> context.getString(R.string.sync_error_already_in_progress)
            SyncResult.NoApiKey -> context.getString(R.string.sync_error_no_api_key)
            SyncResult.KeyInvalidated -> context.getString(R.string.sync_error_key_invalidated)
            SyncResult.KeyTemporarilyLocked -> context.getString(R.string.sync_error_device_locked)
            SyncResult.KeyExpiredOrInvalid -> context.getString(R.string.sync_error_key_expired)
            SyncResult.AccessDenied -> context.getString(R.string.sync_error_access_denied)
            SyncResult.RateLimited -> context.getString(R.string.sync_error_rate_limited)
            is SyncResult.ServerError -> formatHttpError(context, result.statusCode)
            SyncResult.NetworkError -> context.getString(R.string.sync_error_network_clean)
            SyncResult.UnexpectedError -> context.getString(R.string.sync_error_unexpected)
        }
    }

    fun formatResyncResult(context: Context, result: SingleActionResult): String {
        return when (result) {
            SingleActionResult.Success -> context.getString(R.string.resync_success)
            SingleActionResult.NoApiKey -> context.getString(R.string.sync_error_no_api_key)
            SingleActionResult.KeyInvalidated -> context.getString(R.string.sync_error_key_invalidated)
            SingleActionResult.KeyTemporarilyLocked -> context.getString(R.string.sync_error_device_locked)
            SingleActionResult.KeyExpiredOrInvalid -> context.getString(R.string.sync_error_key_expired)
            SingleActionResult.AccessDenied -> context.getString(R.string.resync_access_denied)
            SingleActionResult.SetsUnavailable -> context.getString(R.string.resync_sets_unavailable)
            SingleActionResult.SyncInProgress -> context.getString(R.string.resync_sync_in_progress)
            SingleActionResult.RateLimited -> context.getString(R.string.sync_error_rate_limited)
            is SingleActionResult.ServerError -> formatHttpError(context, result.statusCode)
            SingleActionResult.NetworkError -> context.getString(R.string.sync_error_network_clean)
            SingleActionResult.UnexpectedError -> context.getString(R.string.resync_failed_unexpected)
        }
    }

    fun formatTestConnectionResult(context: Context, result: SingleActionResult): String {
        return when (result) {
            SingleActionResult.Success -> context.getString(R.string.test_connection_success)
            SingleActionResult.NoApiKey -> context.getString(R.string.sync_error_no_api_key)
            SingleActionResult.KeyInvalidated -> context.getString(R.string.sync_error_key_invalidated)
            SingleActionResult.KeyTemporarilyLocked -> context.getString(R.string.sync_error_device_locked)
            SingleActionResult.KeyExpiredOrInvalid -> context.getString(R.string.sync_error_key_expired)
            SingleActionResult.AccessDenied -> context.getString(R.string.sync_error_access_denied)
            SingleActionResult.SetsUnavailable -> context.getString(R.string.resync_sets_unavailable)
            SingleActionResult.SyncInProgress -> context.getString(R.string.resync_sync_in_progress)
            SingleActionResult.RateLimited -> context.getString(R.string.sync_error_rate_limited)
            is SingleActionResult.ServerError -> formatHttpError(context, result.statusCode)
            SingleActionResult.NetworkError -> context.getString(R.string.sync_error_network_clean)
            SingleActionResult.UnexpectedError -> context.getString(R.string.test_connection_failed_unexpected)
        }
    }

    private fun formatHttpError(context: Context, statusCode: Int): String {
        return if (statusCode in 500..599) {
            context.getString(R.string.sync_error_server_unavailable, statusCode)
        } else {
            context.getString(R.string.sync_error_http_rejected, statusCode)
        }
    }
}
