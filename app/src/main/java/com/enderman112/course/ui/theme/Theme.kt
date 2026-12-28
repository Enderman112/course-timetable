package com.enderman112.course.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.enderman112.course.core.settings.ThemeMode

// A quiet "paper timetable" palette: warm paper, petrol ink, terracotta mark.
val Paper = Color(0xFFF7F2E8)
val PaperRaised = Color(0xFFFFFDF8)
val Petrol = Color(0xFF2F5D73)
val Terracotta = Color(0xFFA95F44)
val Olive = Color(0xFF70825A)
val AmberInk = Color(0xFF8A5B16)
val AmberWash = Color(0xFFFFF0D2)
val SageWash = Color(0xFFE7EFE2)
val ClayWash = Color(0xFFF7E4DB)

private val LightColors = lightColorScheme(
    primary = Petrol,
    onPrimary = Color(0xFFFFFDF8),
    primaryContainer = Color(0xFFD5E7EB),
    onPrimaryContainer = Color(0xFF143845),
    secondary = Terracotta,
    onSecondary = Color(0xFFFFFDF8),
    secondaryContainer = ClayWash,
    onSecondaryContainer = Color(0xFF4A2417),
    tertiary = Olive,
    onTertiary = Color(0xFFFFFDF8),
    tertiaryContainer = SageWash,
    onTertiaryContainer = Color(0xFF2A3A1F),
    background = Paper,
    onBackground = Color(0xFF222A2C),
    surface = PaperRaised,
    onSurface = Color(0xFF222A2C),
    surfaceVariant = Color(0xFFEFE7D8),
    onSurfaceVariant = Color(0xFF5B6666),
    surfaceContainerLowest = Color(0xFFFFFDF8),
    surfaceContainerLow = Color(0xFFFCF8EF),
    surfaceContainer = Color(0xFFF7F1E5),
    surfaceContainerHigh = Color(0xFFF1EADB),
    surfaceContainerHighest = Color(0xFFEAE2D2),
    outline = Color(0xFFB9AE9D),
    outlineVariant = Color(0xFFDDD3C3),
    error = Color(0xFFB3413D),
    onError = Color(0xFFFFFDF8),
    errorContainer = Color(0xFFFADAD6),
    onErrorContainer = Color(0xFF5E1714),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9BCAD7),
    onPrimary = Color(0xFF103440),
    primaryContainer = Color(0xFF294B55),
    onPrimaryContainer = Color(0xFFCBE9F0),
    secondary = Color(0xFFE6AA91),
    onSecondary = Color(0xFF4B2618),
    secondaryContainer = Color(0xFF4A3228),
    onSecondaryContainer = Color(0xFFF6D9CA),
    tertiary = Color(0xFFB6C79D),
    onTertiary = Color(0xFF25351B),
    tertiaryContainer = Color(0xFF3A4A2F),
    onTertiaryContainer = Color(0xFFD6E7C5),
    background = Color(0xFF141C1E),
    onBackground = Color(0xFFE4ECE9),
    surface = Color(0xFF1B2527),
    onSurface = Color(0xFFE4ECE9),
    surfaceVariant = Color(0xFF273336),
    onSurfaceVariant = Color(0xFFA9B9B8),
    surfaceContainerLowest = Color(0xFF101719),
    surfaceContainerLow = Color(0xFF182123),
    surfaceContainer = Color(0xFF1E292B),
    surfaceContainerHigh = Color(0xFF253133),
    surfaceContainerHighest = Color(0xFF2D3A3C),
    outline = Color(0xFF5A6B6D),
    outlineVariant = Color(0xFF38484A),
    error = Color(0xFFFFB4A8),
    onError = Color(0xFF5E1714),
    errorContainer = Color(0xFF5A2420),
    onErrorContainer = Color(0xFFFFDAD5),
)

private val CourseTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = 0.sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 38.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 23.sp,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 17.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp),
)

private val CourseShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun CourseTheme(themeMode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = CourseTypography,
        shapes = CourseShapes,
        content = content,
    )
}
