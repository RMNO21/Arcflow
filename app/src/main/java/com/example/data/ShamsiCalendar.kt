package com.example.data

object ShamsiCalendar {
    data class ShamsiDate(val year: Int, val month: Int, val day: Int)

    fun shamsiMonthName(month: Int): String {
        return when (month) {
            1 -> "Farvardin"
            2 -> "Ordibehesht"
            3 -> "Khordad"
            4 -> "Tir"
            5 -> "Mordad"
            6 -> "Shahrivar"
            7 -> "Mehr"
            8 -> "Aban"
            9 -> "Azar"
            10 -> "Dey"
            11 -> "Bahman"
            12 -> "Esfand"
            else -> "Unknown"
        }
    }

    fun shamsiMonthNameFa(month: Int): String {
        return when (month) {
            1 -> "فروردین"
            2 -> "اردیبهشت"
            3 -> "خرداد"
            4 -> "تیر"
            5 -> "مرداد"
            6 -> "شهریور"
            7 -> "مهر"
            8 -> "آبان"
            9 -> "آذر"
            10 -> "دی"
            11 -> "بهمن"
            12 -> "اسفند"
            else -> "ناشناس"
        }
    }

    fun gregorianToShamsi(gy: Int, gm: Int, gd: Int): ShamsiDate {
        val g_d_m = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy else gy - 1
        val days = 365 * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 - 80 + gd + g_d_m[gm - 1]
        var jy = 979 + 33 * (days / 12053) + 4 * ((days % 12053) / 1461)
        var sal_a = (days % 12053) % 1461
        if (sal_a >= 366) {
            jy += (sal_a - 1) / 365
            sal_a = (sal_a - 1) % 365
        }
        val jm = if (sal_a < 186) 1 + sal_a / 31 else 7 + (sal_a - 186) / 30
        val jd = 1 + if (sal_a < 186) sal_a % 31 else (sal_a - 186) % 30
        return ShamsiDate(jy, jm, jd)
    }

    fun gregorianToShamsi(dateStr: String): ShamsiDate? {
        val parts = dateStr.split("-")
        if (parts.size != 3) return null
        return try {
            val y = parts[0].toInt()
            val m = parts[1].toInt()
            val d = parts[2].toInt()
            gregorianToShamsi(y, m, d)
        } catch (e: Exception) {
            null
        }
    }

    fun formatShamsiShort(dateStr: String): String {
        val sd = gregorianToShamsi(dateStr) ?: return ""
        return "${sd.day} ${shamsiMonthName(sd.month)}"
    }

    fun formatShamsiFull(dateStr: String): String {
        val sd = gregorianToShamsi(dateStr) ?: return ""
        return "${sd.day} ${shamsiMonthName(sd.month)}"
    }
}
