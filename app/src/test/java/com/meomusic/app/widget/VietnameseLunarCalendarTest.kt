package com.meomusic.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class VietnameseLunarCalendarTest {

    @Test
    fun `2023-01-22 is Tet Quy Mao 1-1-2023 non-leap`() {
        val lunar = VietnameseLunarCalendar.convertSolarToLunar(22, 1, 2023)
        assertEquals(1, lunar.day)
        assertEquals(1, lunar.month)
        assertEquals(2023, lunar.year)
        assertFalse(lunar.isLeapMonth)
        assertEquals("Quý Mão", lunar.canChiYear)
    }

    @Test
    fun `2023-03-22 is leap month 2 day 1 in 2023`() {
        val lunar = VietnameseLunarCalendar.convertSolarToLunar(22, 3, 2023)
        assertEquals(1, lunar.day)
        assertEquals(2, lunar.month)
        assertEquals(2023, lunar.year)
        assertTrue(lunar.isLeapMonth)
        assertEquals("Quý Mão", lunar.canChiYear)
    }

    @Test
    fun `2024-02-10 is Tet Giap Thin 1-1-2024`() {
        val lunar = VietnameseLunarCalendar.convertSolarToLunar(10, 2, 2024)
        assertEquals(1, lunar.day)
        assertEquals(1, lunar.month)
        assertEquals(2024, lunar.year)
        assertFalse(lunar.isLeapMonth)
        assertEquals("Giáp Thìn", lunar.canChiYear)
    }

    @Test
    fun `2025-01-29 is Tet At Ty 1-1-2025`() {
        val lunar = VietnameseLunarCalendar.convertSolarToLunar(29, 1, 2025)
        assertEquals(1, lunar.day)
        assertEquals(1, lunar.month)
        assertEquals(2025, lunar.year)
        assertFalse(lunar.isLeapMonth)
        assertEquals("Ất Tỵ", lunar.canChiYear)
    }

    @Test
    fun `2025-07-25 is leap month 6 day 1 in 2025`() {
        val lunar = VietnameseLunarCalendar.convertSolarToLunar(25, 7, 2025)
        assertEquals(1, lunar.day)
        assertEquals(6, lunar.month)
        assertEquals(2025, lunar.year)
        assertTrue(lunar.isLeapMonth)
        assertEquals("Ất Tỵ", lunar.canChiYear)
    }

    @Test
    fun `2026-02-17 is Tet Binh Ngo 1-1-2026`() {
        val lunar = VietnameseLunarCalendar.convertSolarToLunar(17, 2, 2026)
        assertEquals(1, lunar.day)
        assertEquals(1, lunar.month)
        assertEquals(2026, lunar.year)
        assertFalse(lunar.isLeapMonth)
        assertEquals("Bính Ngọ", lunar.canChiYear)
    }

    @Test
    fun `2026-12-23 is 15-11-2026 Binh Ngo`() {
        val lunar = VietnameseLunarCalendar.convertSolarToLunar(23, 12, 2026)
        assertEquals(15, lunar.day)
        assertEquals(11, lunar.month)
        assertEquals(2026, lunar.year)
        assertFalse(lunar.isLeapMonth)
        assertEquals("Bính Ngọ", lunar.canChiYear)
    }

    @Test
    fun `Can Chi year month day are valid Thien Can and Dia Chi combinations`() {
        val validCan = VietnameseLunarCalendar.CAN.toSet()
        val validChi = VietnameseLunarCalendar.CHI.toSet()

        val testDates = listOf(
            Triple(22, 1, 2023),
            Triple(22, 3, 2023),
            Triple(10, 2, 2024),
            Triple(29, 1, 2025),
            Triple(25, 7, 2025),
            Triple(17, 2, 2026),
            Triple(23, 12, 2026)
        )

        for ((dd, mm, yy) in testDates) {
            val lunar = VietnameseLunarCalendar.convertSolarToLunar(dd, mm, yy)
            for (canChi in listOf(lunar.canChiDay, lunar.canChiMonth, lunar.canChiYear)) {
                assertTrue("Can Chi must not be blank", canChi.isNotBlank())
                val parts = canChi.split(" ")
                assertEquals("Can Chi should have 2 tokens: $canChi", 2, parts.size)
                assertTrue("Invalid Thiên Can in $canChi", parts[0] in validCan)
                assertTrue("Invalid Địa Chi in $canChi", parts[1] in validChi)
            }
            val formattedCanChi = VietnameseLunarCalendar.formatCanChi(lunar)
            assertTrue(formattedCanChi.contains(lunar.canChiDay))
            assertTrue(formattedCanChi.contains(lunar.canChiMonth))
            assertTrue(formattedCanChi.contains(lunar.canChiYear))
        }
    }

    @Test
    fun `formatGregorianVietnamese formats 23-12-2026 as Thu Tu 23-12-2026`() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 23)
        }
        assertEquals("Thứ Tư, 23/12/2026", VietnameseLunarCalendar.formatGregorianVietnamese(cal))

        val fromCal = VietnameseLunarCalendar.fromCalendar(cal)
        assertEquals(15, fromCal.day)
        assertEquals(11, fromCal.month)
        assertEquals(2026, fromCal.year)
    }

    @Test
    fun `formatLunarShort includes Nhuan marker only for leap months`() {
        val leapLunar = VietnameseLunarCalendar.convertSolarToLunar(25, 7, 2025)
        val leapFormatted = VietnameseLunarCalendar.formatLunarShort(leapLunar)
        assertTrue("Leap month must contain (Nhuận): $leapFormatted", leapFormatted.contains("(Nhuận)"))
        assertEquals("Âm lịch: 01/06 (Nhuận) Ất Tỵ", leapFormatted)

        val normalLunar = VietnameseLunarCalendar.convertSolarToLunar(23, 12, 2026)
        val normalFormatted = VietnameseLunarCalendar.formatLunarShort(normalLunar)
        assertFalse("Normal month must not contain (Nhuận): $normalFormatted", normalFormatted.contains("(Nhuận)"))
        assertEquals("Âm lịch: 15/11 Bính Ngọ", normalFormatted)
    }
}
