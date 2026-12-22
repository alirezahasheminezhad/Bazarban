package ir.bazarban.app.ui

import java.time.ZoneId
import java.time.ZonedDateTime

// shortcut: hand-rolled Gregorian→Jalali conversion (jdf.scr.ir / Borkowski algorithm), since
// android.icu has no PersianCalendar. Verified in Python against known reference dates
// (1405-01-01 = 2026-03-21 Nowruz, 1403-01-01 = 2024-03-20, 1357-11-22 = 1979-02-11) before porting.
private val gDaysInMonth = intArrayOf(31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
private val jDaysInMonth = intArrayOf(31, 31, 31, 31, 31, 31, 30, 30, 30, 30, 30, 29)

data class JalaliYmd(val year: Int, val month: Int, val day: Int)

fun gregorianToJalali(gy: Int, gm: Int, gd: Int): JalaliYmd {
    val y = gy - 1600
    val m = gm - 1
    val d = gd - 1

    var gDayNo = 365 * y + (y + 3) / 4 - (y + 99) / 100 + (y + 399) / 400
    for (i in 0 until m) gDayNo += gDaysInMonth[i]
    if (m > 1 && ((gy % 4 == 0 && gy % 100 != 0) || gy % 400 == 0)) gDayNo += 1
    gDayNo += d

    var jDayNo = gDayNo - 79
    val jNp = Math.floorDiv(jDayNo, 12053)
    jDayNo = Math.floorMod(jDayNo, 12053)

    var jy = 979 + 33 * jNp + 4 * (jDayNo / 1461)
    jDayNo %= 1461
    if (jDayNo >= 366) {
        jy += (jDayNo - 1) / 365
        jDayNo = (jDayNo - 1) % 365
    }

    var i = 0
    while (i < 11 && jDayNo >= jDaysInMonth[i]) {
        jDayNo -= jDaysInMonth[i]
        i++
    }
    return JalaliYmd(jy, i + 1, jDayNo + 1)
}

private val monthNamesFa = arrayOf(
    "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
    "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند",
)

/** تاریخ و ساعت شمسی، مثل «۲۹ آذر ۱۴۰۵، ۱۴:۰۵» که در تول‌تیپ نمودار نشان داده می‌شود. */
fun formatJalaliDateTime(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val zdt = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(epochMillis), zone)
    val j = gregorianToJalali(zdt.year, zdt.monthValue, zdt.dayOfMonth)
    val hh = fa(zdt.hour.toDouble())
    val mm = fa(zdt.minute.toDouble()).padStart(2, '۰')
    return "${j.day} ${monthNamesFa[j.month - 1]} ${j.year}، $hh:$mm"
}

/** فقط تاریخ شمسی کوتاه برای محور نمودار، مثل «۲۹ آذر». */
fun formatJalaliDateShort(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val zdt = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(epochMillis), zone)
    val j = gregorianToJalali(zdt.year, zdt.monthValue, zdt.dayOfMonth)
    return "${fa(j.day.toDouble())} ${monthNamesFa[j.month - 1]}"
}

private fun faNum(n: Int): String = n.toString().map { c -> if (c in '0'..'9') "۰۱۲۳۴۵۶۷۸۹"[c - '0'] else c }.joinToString("")

/** فقط «y/m/d» شمسی با ارقام فارسی؛ برای جدول‌های ابزار تاریخچه‌ی کامل. */
fun formatJalaliNumeric(epochMillis: Long, zone: ZoneId = ZoneId.of("Asia/Tehran")): String {
    val zdt = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(epochMillis), zone)
    val j = gregorianToJalali(zdt.year, zdt.monthValue, zdt.dayOfMonth)
    return "${faNum(j.year)}/${faNum(j.month).padStart(2, '۰')}/${faNum(j.day).padStart(2, '۰')}"
}

/** ساعت:دقیقه به وقت تهران با ارقام فارسی. */
fun formatTehranTime(epochMillis: Long, zone: ZoneId = ZoneId.of("Asia/Tehran")): String {
    val zdt = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(epochMillis), zone)
    return "${faNum(zdt.hour).padStart(2, '۰')}:${faNum(zdt.minute).padStart(2, '۰')}"
}

/** معادل jd(iso) در نسخه‌ی وب: «۱۴۰۵/۰۸/۳۰ (۳ روز قبل)» برای کارت‌های قیمت جهانی. */
fun formatWorldDateLabel(isoDate: String?, zone: ZoneId = ZoneId.of("Asia/Tehran")): String {
    if (isoDate.isNullOrBlank()) return ""
    val date = runCatching { java.time.LocalDate.parse(isoDate.take(10)) }.getOrNull() ?: return ""
    val today = ZonedDateTime.now(zone).toLocalDate()
    val daysAgo = java.time.temporal.ChronoUnit.DAYS.between(date, today)
    val j = gregorianToJalali(date.year, date.monthValue, date.dayOfMonth)
    val jStr = "${faNum(j.year)}/${faNum(j.month).padStart(2, '۰')}/${faNum(j.day).padStart(2, '۰')}"
    val suffix = when {
        daysAgo == 0L -> "امروز"
        daysAgo == 1L -> "دیروز"
        daysAgo > 1L -> "${faNum(daysAgo.toInt())} روز قبل"
        else -> "آینده"
    }
    return "$jStr ($suffix)"
}
