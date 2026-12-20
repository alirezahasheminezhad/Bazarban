package ir.bazarban.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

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

@Composable
fun BazarbanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BazarbanColors,
        typography = Typography(
            bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 24.sp),
            bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 21.sp),
        ),
        content = content,
    )
}
