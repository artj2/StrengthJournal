package com.strengthjournal.app.data.local

import com.strengthjournal.app.domain.model.SyncRangePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class PreferencesValidationTest {

    @Test
    fun sanitizeAndValidateApiKey_stripsWhitespaceAndAcceptsPrintableAscii() {
        assertEquals(
            "abc123-XYZ_999.token",
            PreferencesRepository.sanitizeAndValidateApiKey("  abc123-\nXYZ_999.\ttoken  ")
        )
    }

    @Test
    fun sanitizeAndValidateApiKey_rejectsBlankAndNonPrintableOrUnicodeChars() {
        assertNull(PreferencesRepository.sanitizeAndValidateApiKey("   \n\t  "))
        assertNull(PreferencesRepository.sanitizeAndValidateApiKey("abc\u0000def"))
        assertNull(PreferencesRepository.sanitizeAndValidateApiKey("abc\u007Fdef"))
        assertNull(PreferencesRepository.sanitizeAndValidateApiKey("api_key_é"))
    }

    @Test
    fun computePresetStartEpochMs_matchesExpectedOffsetsAtStartOfDay() {
        val zone = ZoneOffset.UTC
        val today = LocalDate.now(zone)

        val noneMs = PreferencesRepository.computePresetStartEpochMs(SyncRangePreset.NONE, zone)
        assertEquals(today.atStartOfDay(zone).toInstant().toEpochMilli(), noneMs)

        val oneMonthMs = PreferencesRepository.computePresetStartEpochMs(SyncRangePreset.MONTH_1, zone)
        assertEquals(today.minusMonths(1).atStartOfDay(zone).toInstant().toEpochMilli(), oneMonthMs)

        val sixMonthsMs = PreferencesRepository.computePresetStartEpochMs(SyncRangePreset.MONTHS_6, zone)
        assertEquals(today.minusMonths(6).atStartOfDay(zone).toInstant().toEpochMilli(), sixMonthsMs)

        val twelveMonthsMs = PreferencesRepository.computePresetStartEpochMs(SyncRangePreset.MONTHS_12, zone)
        assertEquals(today.minusMonths(12).atStartOfDay(zone).toInstant().toEpochMilli(), twelveMonthsMs)

        assertTrue(twelveMonthsMs < sixMonthsMs)
        assertTrue(sixMonthsMs < oneMonthMs)
        assertTrue(oneMonthMs < noneMs)
        assertEquals(0, Instant.ofEpochMilli(sixMonthsMs).atZone(zone).hour)
    }
}
