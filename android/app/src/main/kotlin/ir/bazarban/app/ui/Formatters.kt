package ir.bazarban.app.ui

import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

private val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

/** معادل fa(n,d) در نسخه‌ی وب: عدد با رقم فارسی و جداکننده‌ی هزارگان «٬». */
fun fa(n: Double, decimals: Int = 0): String {
    if (!n.isFinite()) return "—"
    val negative = n < 0
    val factor = Math.pow(10.0, decimals.toDouble())
    val rounded = round(abs(n) * factor) / factor
    val text = String.format(Locale.ROOT, "%,.${decimals}f", rounded)
    val grouped = text // Locale.ROOT already groups with ',' every 3 digits
    val withPersianDigits = buildString {
        if (negative) append('-')
        for (c in grouped) {
            append(if (c in '0'..'9') persianDigits[c - '0'] else if (c == ',') '٬' else c)
        }
    }
    return withPersianDigits
}

/** معادل tm(n) در نسخه‌ی وب. */
fun tm(n: Double): String = "${fa(n)} تومان"
