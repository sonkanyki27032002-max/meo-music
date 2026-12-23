package com.meomusic.app.widget

import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

data class LunarDate(
    val day: Int,
    val month: Int,
    val year: Int,
    val isLeapMonth: Boolean,
    val jd: Int,
    val canChiDay: String,
    val canChiMonth: String,
    val canChiYear: String
)

/**
 * Exact astronomical Vietnamese Lunar Calendar implementation based on
 * Hồ Ngọc Đức's algorithm using Vietnam standard time (UTC+7.0).
 */
object VietnameseLunarCalendar {

    const val VIETNAM_TIME_ZONE = 7.0

    val CAN = arrayOf(
        "Giáp", "Ất", "Bính", "Đinh", "Mậu",
        "Kỷ", "Canh", "Tân", "Nhâm", "Quý"
    )

    val CHI = arrayOf(
        "Tý", "Sửu", "Dần", "Mão", "Thìn", "Tỵ",
        "Ngọ", "Mùi", "Thân", "Dậu", "Tuất", "Hợi"
    )

    private fun positiveMod(value: Int, modulus: Int): Int {
        val rem = value % modulus
        return if (rem < 0) rem + modulus else rem
    }

    /**
     * Compute the (integral) Julian day number of day dd/mm/yyyy, i.e., the number
     * of days between 1/1/4713 BC (Julian calendar) and dd/mm/yyyy.
     */
    fun jdFromDate(dd: Int, mm: Int, yy: Int): Int {
        val a = (14 - mm) / 12
        val y = yy + 4800 - a
        val m = mm + 12 * a - 3
        var jd = dd + (153 * m + 2) / 5 + 365 * y + y / 4 - y / 100 + y / 400 - 32045
        if (jd < 2299161) {
            jd = dd + (153 * m + 2) / 5 + 365 * y + y / 4 - 32083
        }
        return jd
    }

    /**
     * Compute the time of the k-th new moon after the new moon of 1/1/1900 13:52 UCT
     * and return the Julian day number of that new moon in the given timeZone (UTC+7 for Vietnam).
     */
    fun getNewMoonDay(k: Int, timeZone: Double = VIETNAM_TIME_ZONE): Int {
        val t = k / 1236.85 // Time in Julian centuries from 1900 January 0.5
        val t2 = t * t
        val t3 = t2 * t
        val dr = PI / 180.0
        var jd1 = 2415020.75933 + 29.53058868 * k + 0.0001178 * t2 - 0.000000155 * t3
        jd1 += 0.00033 * sin((166.56 + 132.87 * t - 0.009173 * t2) * dr) // Mean new moon
        val m = 359.2242 + 29.10535608 * k - 0.0000333 * t2 - 0.00000347 * t3 // Sun's mean anomaly
        val mpr = 306.0253 + 385.81691806 * k + 0.0107306 * t2 + 0.00001236 * t3 // Moon's mean anomaly
        val f = 21.2964 + 390.67050646 * k - 0.0016528 * t2 - 0.00000239 * t3 // Moon's argument of latitude
        var c1 = (0.1734 - 0.000393 * t) * sin(m * dr) + 0.0021 * sin(2.0 * dr * m)
        c1 = c1 - 0.4068 * sin(mpr * dr) + 0.0161 * sin(dr * 2.0 * mpr)
        c1 -= 0.0004 * sin(dr * 3.0 * mpr)
        c1 = c1 + 0.0104 * sin(dr * 2.0 * f) - 0.0051 * sin(dr * (m + mpr))
        c1 = c1 - 0.0074 * sin(dr * (m - mpr)) + 0.0004 * sin(dr * (2.0 * f + m))
        c1 = c1 - 0.0004 * sin(dr * (2.0 * f - m)) - 0.0006 * sin(dr * (2.0 * f + mpr))
        c1 = c1 + 0.0010 * sin(dr * (2.0 * f - mpr)) + 0.0005 * sin(dr * (2.0 * mpr + m))
        val deltaT = if (t < -11.0) {
            0.001 + 0.000839 * t + 0.0002261 * t2 - 0.00000845 * t3 - 0.000000081 * t * t3
        } else {
            -0.000278 + 0.000265 * t + 0.000262 * t2
        }
        val jdNew = jd1 + c1 - deltaT
        return floor(jdNew + 0.5 + timeZone / 24.0).toInt()
    }

    /**
     * Compute the longitude of the sun at local midnight of the given Julian day number.
     * Returns an integer in 0..11 representing the 30-degree solar longitude sector.
     */
    fun getSunLongitude(jdn: Int, timeZone: Double = VIETNAM_TIME_ZONE): Int {
        val t = (jdn - 2451545.5 - timeZone / 24.0) / 36525.0
        val t2 = t * t
        val dr = PI / 180.0
        val m = 357.52910 + 35999.05030 * t - 0.0001559 * t2 - 0.00000048 * t * t2
        val l0 = 280.46645 + 36000.76983 * t + 0.0003032 * t2
        var dl = (1.914600 - 0.004817 * t - 0.000014 * t2) * sin(dr * m)
        dl += (0.019993 - 0.000101 * t) * sin(dr * 2.0 * m) + 0.000290 * sin(dr * 3.0 * m)
        var l = (l0 + dl) * dr
        l -= PI * 2.0 * floor(l / (PI * 2.0)) // Normalize to [0, 2*PI)
        return floor(l / PI * 6.0).toInt()
    }

    /**
     * Find the day that starts lunar month 11 of the given Gregorian year.
     */
    fun getLunarMonth11(yy: Int, timeZone: Double = VIETNAM_TIME_ZONE): Int {
        val off = jdFromDate(31, 12, yy) - 2415021
        val k = floor(off / 29.530588853).toInt()
        var nm = getNewMoonDay(k, timeZone)
        val sunLong = getSunLongitude(nm, timeZone)
        if (sunLong >= 9) {
            nm = getNewMoonDay(k - 1, timeZone)
        }
        return nm
    }

    /**
     * Find the index of the leap month after the month starting on the day a11.
     */
    fun getLeapMonthOffset(a11: Int, timeZone: Double = VIETNAM_TIME_ZONE): Int {
        val k = floor((a11 - 2415021.076998695) / 29.530588853 + 0.5).toInt()
        var last: Int
        var i = 1 // Start with the month following lunar month 11
        var arc = getSunLongitude(getNewMoonDay(k + i, timeZone), timeZone)
        do {
            last = arc
            i++
            arc = getSunLongitude(getNewMoonDay(k + i, timeZone), timeZone)
        } while (arc != last && i < 14)
        return i - 1
    }

    /**
     * Convert a Gregorian (solar) date dd/mm/yyyy to Vietnamese Lunar date.
     */
    fun convertSolarToLunar(
        dd: Int,
        mm: Int,
        yy: Int,
        timeZone: Double = VIETNAM_TIME_ZONE
    ): LunarDate {
        val dayNumber = jdFromDate(dd, mm, yy)
        val k = floor((dayNumber - 2415021.076998695) / 29.530588853).toInt()
        var monthStart = getNewMoonDay(k + 1, timeZone)
        if (monthStart > dayNumber) {
            monthStart = getNewMoonDay(k, timeZone)
        }
        var a11 = getLunarMonth11(yy, timeZone)
        var b11 = a11
        var lunarYear: Int
        if (a11 >= monthStart) {
            lunarYear = yy
            a11 = getLunarMonth11(yy - 1, timeZone)
        } else {
            lunarYear = yy + 1
            b11 = getLunarMonth11(yy + 1, timeZone)
        }
        val lunarDay = dayNumber - monthStart + 1
        val diff = floor((monthStart - a11) / 29.0).toInt()
        var isLeapMonth = false
        var lunarMonth = diff + 11
        if (b11 - a11 > 365) {
            val leapMonthDiff = getLeapMonthOffset(a11, timeZone)
            if (diff >= leapMonthDiff) {
                lunarMonth = diff + 10
                if (diff == leapMonthDiff) {
                    isLeapMonth = true
                }
            }
        }
        if (lunarMonth > 12) {
            lunarMonth -= 12
        }
        if (lunarMonth >= 11 && diff < 4) {
            lunarYear -= 1
        }

        return LunarDate(
            day = lunarDay,
            month = lunarMonth,
            year = lunarYear,
            isLeapMonth = isLeapMonth,
            jd = dayNumber,
            canChiDay = getDayCanChi(dayNumber),
            canChiMonth = getMonthCanChi(lunarYear, lunarMonth),
            canChiYear = getYearCanChi(lunarYear)
        )
    }

    fun fromCalendar(calendar: Calendar, timeZone: Double = VIETNAM_TIME_ZONE): LunarDate {
        return convertSolarToLunar(
            dd = calendar.get(Calendar.DAY_OF_MONTH),
            mm = calendar.get(Calendar.MONTH) + 1,
            yy = calendar.get(Calendar.YEAR),
            timeZone = timeZone
        )
    }

    fun today(timeZone: Double = VIETNAM_TIME_ZONE): LunarDate {
        return fromCalendar(Calendar.getInstance(), timeZone)
    }

    fun getYearCanChi(lunarYear: Int): String {
        return "${CAN[positiveMod(lunarYear + 6, 10)]} ${CHI[positiveMod(lunarYear + 8, 12)]}"
    }

    fun getMonthCanChi(lunarYear: Int, lunarMonth: Int): String {
        return "${CAN[positiveMod(lunarYear * 12 + lunarMonth + 3, 10)]} ${CHI[positiveMod(lunarMonth + 1, 12)]}"
    }

    fun getDayCanChi(jd: Int): String {
        return "${CAN[positiveMod(jd + 9, 10)]} ${CHI[positiveMod(jd + 1, 12)]}"
    }

    /**
     * Format Gregorian date in Vietnamese, e.g. "Thứ Tư, 23/12/2026".
     */
    fun formatGregorianVietnamese(calendar: Calendar): String {
        val dayOfWeek = when (calendar.get(Calendar.DAY_OF_WEEK)) {
            Calendar.SUNDAY -> "Chủ Nhật"
            Calendar.MONDAY -> "Thứ Hai"
            Calendar.TUESDAY -> "Thứ Ba"
            Calendar.WEDNESDAY -> "Thứ Tư"
            Calendar.THURSDAY -> "Thứ Năm"
            Calendar.FRIDAY -> "Thứ Sáu"
            Calendar.SATURDAY -> "Thứ Bảy"
            else -> ""
        }
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        val month = calendar.get(Calendar.MONTH) + 1
        val year = calendar.get(Calendar.YEAR)
        return String.format(Locale.US, "%s, %02d/%02d/%04d", dayOfWeek, day, month, year)
    }

    /**
     * Format Lunar date concisely, e.g. "Âm lịch: 15/11 Bính Ngọ"
     * or "Âm lịch: 15/06 (Nhuận) Ất Tỵ" for leap months.
     */
    fun formatLunarShort(lunar: LunarDate): String {
        val dayMonth = String.format(Locale.US, "%02d/%02d", lunar.day, lunar.month)
        return if (lunar.isLeapMonth) {
            "Âm lịch: $dayMonth (Nhuận) ${lunar.canChiYear}"
        } else {
            "Âm lịch: $dayMonth ${lunar.canChiYear}"
        }
    }

    /**
     * Format full Can Chi string, e.g. "Ngày ... • Tháng ... • Năm ...".
     */
    fun formatCanChi(lunar: LunarDate): String {
        return "Ngày ${lunar.canChiDay} • Tháng ${lunar.canChiMonth} • Năm ${lunar.canChiYear}"
    }
}
