package com.strengthjournal.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ApiKeyExpiryStateTest {

    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 6, 15)
    private val nowMs = today.atTime(12, 0).toInstant(zone).toEpochMilli()

    private fun startOfDayMs(date: LocalDate): Long =
        date.atStartOfDay(zone).toInstant().toEpochMilli()

    @Test
    fun evaluate_notConfiguredWhenNoKeyOrMissingExpiry() {
        assertEquals(
            ApiKeyExpiryState.NotConfigured,
            ApiKeyExpiryState.evaluate(hasApiKey = false, expiresAtEpochMs = startOfDayMs(today.plusDays(30)), nowEpochMs = nowMs, zoneId = zone)
        )
        assertEquals(
            ApiKeyExpiryState.NotConfigured,
            ApiKeyExpiryState.evaluate(hasApiKey = true, expiresAtEpochMs = null, nowEpochMs = nowMs, zoneId = zone)
        )
    }

    @Test
    fun evaluate_activeWhenMoreThanThresholdDaysRemaining() {
        val expiryMs = startOfDayMs(today.plusDays(8))
        val state = ApiKeyExpiryState.evaluate(true, expiryMs, nowMs, zone)
        assertTrue(state is ApiKeyExpiryState.Active)
        assertEquals(8L, (state as ApiKeyExpiryState.Active).daysRemaining)
    }

    @Test
    fun evaluate_expiringSoonAt7DayAnd0DayBoundaries() {
        val sevenDays = ApiKeyExpiryState.evaluate(true, startOfDayMs(today.plusDays(7)), nowMs, zone)
        assertTrue(sevenDays is ApiKeyExpiryState.ExpiringSoon)
        assertEquals(7L, (sevenDays as ApiKeyExpiryState.ExpiringSoon).daysRemaining)

        val todayExpiry = ApiKeyExpiryState.evaluate(true, startOfDayMs(today), nowMs, zone)
        assertTrue(todayExpiry is ApiKeyExpiryState.ExpiringSoon)
        assertEquals(0L, (todayExpiry as ApiKeyExpiryState.ExpiringSoon).daysRemaining)
    }

    @Test
    fun evaluate_expiredWhenPastExpiryDate() {
        val yesterdayMs = startOfDayMs(today.minusDays(1))
        val state = ApiKeyExpiryState.evaluate(true, yesterdayMs, nowMs, zone)
        assertTrue(state is ApiKeyExpiryState.Expired)
        assertEquals(yesterdayMs, (state as ApiKeyExpiryState.Expired).expiresAtEpochMs)
    }
}
