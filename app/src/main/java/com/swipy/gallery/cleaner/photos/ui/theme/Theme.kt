package com.swipy.gallery.cleaner.photos.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Matte Black & Golden Yellow Palette inspired by Swipy icon (1796730008629_2.png)
val SwipyBlack = Color(0xFF0D0E11)
val SwipySurface = Color(0xFF14161A)
val SwipyCard = Color(0xFF1C1F26)
val SwipyGold = Color(0xFFF5B800)
val SwipyGoldBright = Color(0xFFFFD23F)
val SwipyGoldMuted = Color(0xFFC88A00)
val SwipyGoldBorder = Color(0x55F5B800)
val SwipyKeepGreen = Color(0xFF10B981)
val SwipyDeleteRed = Color(0xFFEF4444)
val SwipyTextPrimary = Color(0xFFF8FAFC)
val SwipyTextSecondary = Color(0xFF94A3B8)
val SwipyOutline = Color(0xFF2D313B)

private val SwipyDarkColors = darkColorScheme(
    primary = SwipyGold,
    onPrimary = SwipyBlack,
    primaryContainer = Color(0xFF2B230B),
    onPrimaryContainer = SwipyGoldBright,
    secondary = SwipyKeepGreen,
    onSecondary = SwipyBlack,
    error = SwipyDeleteRed,
    onError = Color.White,
    background = SwipyBlack,
    onBackground = SwipyTextPrimary,
    surface = SwipySurface,
    onSurface = SwipyTextPrimary,
    surfaceVariant = SwipyCard,
    onSurfaceVariant = SwipyTextSecondary,
    outline = SwipyOutline
)

private val SwipyTypography = Typography(
    headlineLarge = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
)

@Composable
fun SwipyTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SwipyDarkColors,
        typography = SwipyTypography,
        content = content
    )
}
