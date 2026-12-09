package com.strengthjournal.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.strengthjournal.app.domain.model.ApiKeyDuration
import com.strengthjournal.app.domain.model.DistanceUnit
import com.strengthjournal.app.domain.model.SyncRangePreset
import com.strengthjournal.app.domain.model.UserPreferences
import com.strengthjournal.app.domain.model.WeightUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings_prefs"
)

private val Context.secureDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "garmin_secure_prefs"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val ENCRYPTED_API_KEY = stringPreferencesKey("encrypted_api_key")
        val API_KEY_MASKED_PREVIEW = stringPreferencesKey("api_key_masked_preview")
        val API_KEY_SET_AT_MS = longPreferencesKey("api_key_set_at_ms")
        val API_KEY_DURATION_DAYS = intPreferencesKey("api_key_duration_days")
        val API_KEY_EXPIRES_AT_MS = longPreferencesKey("api_key_expires_at_ms")
        val WEIGHT_UNIT = stringPreferencesKey("weight_unit")
        val DISTANCE_UNIT = stringPreferencesKey("distance_unit")
        val SYNC_RANGE_PRESET = stringPreferencesKey("sync_range_preset")
        val SYNC_START_EPOCH_MS = longPreferencesKey("sync_start_epoch_ms")
        val EARLIEST_SYNCED_RANGE_START_MS = longPreferencesKey("earliest_synced_range_start_ms")
        val LAST_SYNCED_EPOCH_MS = longPreferencesKey("last_synced_epoch_ms")
    }

    val userPreferencesFlow: Flow<UserPreferences> = combine(
        context.settingsDataStore.data,
        context.secureDataStore.data
    ) { settings, secure ->
        val encryptedKey = secure[Keys.ENCRYPTED_API_KEY]
        val hasValidKey = !encryptedKey.isNullOrBlank() && KeystoreCrypto.decrypt(encryptedKey) != null

        val unit = settings[Keys.WEIGHT_UNIT]
            ?.let { runCatching { WeightUnit.valueOf(it) }.getOrNull() }
            ?: WeightUnit.KG

        val distanceUnit = settings[Keys.DISTANCE_UNIT]
            ?.let { runCatching { DistanceUnit.valueOf(it) }.getOrNull() }
            ?: DistanceUnit.KM

        val preset = settings[Keys.SYNC_RANGE_PRESET]
            ?.let { runCatching { SyncRangePreset.valueOf(it) }.getOrNull() }
            ?: SyncRangePreset.MONTHS_6

        val syncStartMs = settings[Keys.SYNC_START_EPOCH_MS]
            ?: computePresetStartEpochMs(preset)

        UserPreferences(
            hasApiKey = hasValidKey,
            apiKeyMaskedPreview = if (hasValidKey) settings[Keys.API_KEY_MASKED_PREVIEW] else null,
            apiKeySetAtEpochMs = if (hasValidKey) settings[Keys.API_KEY_SET_AT_MS] else null,
            apiKeyDurationDays = if (hasValidKey) settings[Keys.API_KEY_DURATION_DAYS] else null,
            apiKeyExpiresAtEpochMs = if (hasValidKey) settings[Keys.API_KEY_EXPIRES_AT_MS] else null,
            weightUnit = unit,
            distanceUnit = distanceUnit,
            syncRangePreset = preset,
            syncStartEpochMs = syncStartMs,
            lastSyncedEpochMs = settings[Keys.LAST_SYNCED_EPOCH_MS]
        )
    }

    suspend fun getDecryptedApiKey(): String? {
        val encrypted = context.secureDataStore.data.first()[Keys.ENCRYPTED_API_KEY] ?: return null
        return KeystoreCrypto.decrypt(encrypted)?.takeIf { it.isNotBlank() }
    }

    suspend fun saveApiKey(rawKey: String, duration: ApiKeyDuration, nowEpochMs: Long = System.currentTimeMillis()) {
        val trimmed = rawKey.trim()
        val encrypted = KeystoreCrypto.encrypt(trimmed)
        val zone = ZoneId.systemDefault()
        val expiryDate = Instant.ofEpochMilli(nowEpochMs)
            .atZone(zone)
            .toLocalDate()
            .plusDays(duration.days.toLong())
        val expiresAtMs = expiryDate.atStartOfDay(zone).toInstant().toEpochMilli()

        val masked = buildMaskedPreview(trimmed)

        context.secureDataStore.edit { prefs ->
            prefs[Keys.ENCRYPTED_API_KEY] = encrypted
        }
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.API_KEY_MASKED_PREVIEW] = masked
            prefs[Keys.API_KEY_SET_AT_MS] = nowEpochMs
            prefs[Keys.API_KEY_DURATION_DAYS] = duration.days
            prefs[Keys.API_KEY_EXPIRES_AT_MS] = expiresAtMs
        }
    }

    suspend fun clearApiKey() {
        context.secureDataStore.edit { prefs ->
            prefs.remove(Keys.ENCRYPTED_API_KEY)
        }
        context.settingsDataStore.edit { prefs ->
            prefs.remove(Keys.API_KEY_MASKED_PREVIEW)
            prefs.remove(Keys.API_KEY_SET_AT_MS)
            prefs.remove(Keys.API_KEY_DURATION_DAYS)
            prefs.remove(Keys.API_KEY_EXPIRES_AT_MS)
        }
    }

    suspend fun setWeightUnit(unit: WeightUnit) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.WEIGHT_UNIT] = unit.name
        }
    }

    suspend fun setDistanceUnit(unit: DistanceUnit) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DISTANCE_UNIT] = unit.name
        }
    }

    suspend fun setSyncRangePreset(preset: SyncRangePreset) {
        val startMs = computePresetStartEpochMs(preset)
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SYNC_RANGE_PRESET] = preset.name
            prefs[Keys.SYNC_START_EPOCH_MS] = startMs
        }
    }

    suspend fun setCustomSyncStartDate(startOfDayEpochMs: Long) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SYNC_RANGE_PRESET] = SyncRangePreset.CUSTOM.name
            prefs[Keys.SYNC_START_EPOCH_MS] = startOfDayEpochMs
        }
    }

    suspend fun setLastSyncedEpochMs(epochMs: Long) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LAST_SYNCED_EPOCH_MS] = epochMs
        }
    }

    suspend fun getEarliestSyncedRangeStartMs(): Long? {
        return context.settingsDataStore.data.first()[Keys.EARLIEST_SYNCED_RANGE_START_MS]
    }

    suspend fun recordSyncedRangeStartMs(syncStartEpochMs: Long) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.EARLIEST_SYNCED_RANGE_START_MS]
            prefs[Keys.EARLIEST_SYNCED_RANGE_START_MS] = if (current == null) {
                syncStartEpochMs
            } else {
                minOf(current, syncStartEpochMs)
            }
        }
    }

    companion object {
        fun computePresetStartEpochMs(
            preset: SyncRangePreset,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Long {
            val today = LocalDate.now(zoneId)
            val startDate = when (preset) {
                SyncRangePreset.MONTHS_12 -> today.minusMonths(12)
                SyncRangePreset.MONTHS_6 -> today.minusMonths(6)
                SyncRangePreset.MONTH_1 -> today.minusMonths(1)
                SyncRangePreset.NONE -> today
                SyncRangePreset.CUSTOM -> today.minusMonths(6)
            }
            return startDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        }

        private fun buildMaskedPreview(key: String): String {
            return if (key.length <= 8) {
                "••••"
            } else {
                "${key.take(4)}••••${key.takeLast(4)}"
            }
        }
    }
}
