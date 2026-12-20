package ir.bazarban.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import ir.bazarban.app.R

// همان توکن‌های رنگ نسخه‌ی وب (بازطراحی آبی مینیمال)؛ shortcut: حالت تیره جدا تعریف نشده، فعلاً فقط تم روشن.
val BgApp = Color(0xFFEEF3FB)
val CardBg = Color(0xFFFFFFFF)
val LineColor = Color(0xFFE1E8F5)
val InkColor = Color(0xFF0F1B33)
val MutedColor = Color(0xFF5C6B8A)
val Accent = Color(0xFF2457EB)
val AccentLight = Color(0xFF5C8DFF)
val Navy = Color(0xFF0C1740)
val Navy2 = Color(0xFF132B78)
val SoftBlue = Color(0xFFE2EBFF)
val UpGreen = Color(0xFF0C8A5A)
val DownRed = Color(0xFFD3293F)

private val BazarbanColors = lightColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    background = BgApp,
    surface = CardBg,
    onBackground = InkColor,
    onSurface = InkColor,
    secondary = Navy,
    error = DownRed,
)

// فونت وزیرمتن (OFL)، برای نمایش درست و خوانای فارسی به‌جای فونت پیش‌فرض سیستم.
val VazirFontFamily = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
)

private fun vazirStyle(size: androidx.compose.ui.unit.TextUnit, lineHeight: androidx.compose.ui.unit.TextUnit, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = VazirFontFamily, fontWeight = weight, fontSize = size, lineHeight = lineHeight)

@Composable
fun BazarbanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BazarbanColors,
        typography = Typography(
            bodyLarge = vazirStyle(15.sp, 24.sp),
            bodyMedium = vazirStyle(13.sp, 21.sp),
            titleLarge = vazirStyle(22.sp, 28.sp, FontWeight.Bold),
            titleMedium = vazirStyle(16.sp, 22.sp, FontWeight.Medium),
            labelLarge = vazirStyle(14.sp, 20.sp, FontWeight.Medium),
        ),
        content = content,
    )
}
