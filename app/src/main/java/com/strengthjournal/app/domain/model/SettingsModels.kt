package com.strengthjournal.app.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class WeightUnit {
    KG,
    LBS
}

enum class DistanceUnit {
    KM,
    MI
}

enum class ApiKeyDuration(val days: Int) {
    DAYS_30(30),
    DAYS_90(90),
    DAYS_180(180),
    YEAR_1(365);

    companion object {
        fun fromDays(days: Int): ApiKeyDuration =
            entries.firstOrNull { it.days == days } ?: DAYS_90
    }
}

sealed interface ApiKeyExpiryState {
    data object NotConfigured : ApiKeyExpiryState
    data class Active(val daysRemaining: Long, val expiresAtEpochMs: Long) : ApiKeyExpiryState
    data class ExpiringSoon(val daysRemaining: Long, val expiresAtEpochMs: Long) : ApiKeyExpiryState
    data class Expired(val expiresAtEpochMs: Long) : ApiKeyExpiryState

    companion object {
        const val EXPIRING_SOON_THRESHOLD_DAYS = 7L

        fun evaluate(
            hasApiKey: Boolean,
            expiresAtEpochMs: Long?,
            nowEpochMs: Long = System.currentTimeMillis(),
            zoneId: ZoneId = ZoneId.systemDefault()
        ): ApiKeyExpiryState {
            if (!hasApiKey || expiresAtEpochMs == null || expiresAtEpochMs <= 0L) {
                return NotConfigured
            }
            val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
            val expiryDate = Instant.ofEpochMilli(expiresAtEpochMs).atZone(zoneId).toLocalDate()
            val daysRemaining = ChronoUnit.DAYS.between(today, expiryDate)
            return when {
                daysRemaining < 0L -> Expired(expiresAtEpochMs)
                daysRemaining <= EXPIRING_SOON_THRESHOLD_DAYS ->
                    ExpiringSoon(daysRemaining, expiresAtEpochMs)
                else -> Active(daysRemaining, expiresAtEpochMs)
            }
        }
    }
}

enum class SyncRangePreset {
    MONTHS_12,
    MONTHS_6,
    MONTH_1,
    NONE,
    CUSTOM
}
