package ir.bazarban.app.ui

import android.icu.util.Calendar
import android.icu.util.PersianCalendar
import java.time.ZoneId

// shortcut: uses Android's built-in ICU Persian calendar (correct & maintained by the platform)
// instead of a hand-rolled conversion algorithm — same approach the web version gets for free
// from toLocaleDateString('fa-IR').

private val monthNamesFa = arrayOf(
    "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
    "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند",
)

private fun persianCalendarFor(epochMillis: Long, zone: ZoneId): PersianCalendar {
    val cal = PersianCalendar(java.util.TimeZone.getTimeZone(zone))
    cal.timeInMillis = epochMillis
    return cal
}

/** تاریخ و ساعت شمسی، مثل «۲۹ آذر ۱۴۰۵، ۱۴:۰۵» که در تول‌تیپ نمودار نشان داده می‌شود. */
fun formatJalaliDateTime(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val cal = persianCalendarFor(epochMillis, zone)
    val jd = cal.get(Calendar.DAY_OF_MONTH)
    val jm = cal.get(Calendar.MONTH)
    val jy = cal.get(Calendar.YEAR)
    val hh = fa(cal.get(Calendar.HOUR_OF_DAY).toDouble())
    val mm = fa(cal.get(Calendar.MINUTE).toDouble()).padStart(2, '۰')
    return "$jd ${monthNamesFa[jm]} $jy، $hh:$mm"
}

/** فقط تاریخ شمسی کوتاه برای محور نمودار، مثل «۲۹ آذر». */
fun formatJalaliDateShort(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val cal = persianCalendarFor(epochMillis, zone)
    val jd = cal.get(Calendar.DAY_OF_MONTH)
    val jm = cal.get(Calendar.MONTH)
    return "${fa(jd.toDouble())} ${monthNamesFa[jm]}"
}
