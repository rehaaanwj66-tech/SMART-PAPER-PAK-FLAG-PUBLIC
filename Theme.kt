package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = InkNavy,
    onPrimary = PureSheetWhite,
    primaryContainer = SlateBlueSoft,
    onPrimaryContainer = InkNavyDark,
    secondary = NibAmber,
    onSecondary = PureSheetWhite,
    secondaryContainer = NibAmberSoft,
    onSecondaryContainer = Color(0xFF4A2C00),
    tertiary = AcademicTeal,
    onTertiary = PureSheetWhite,
    tertiaryContainer = AcademicTealSoft,
    onTertiaryContainer = Color(0xFF0A3331),
    background = ArchivalPaper,
    onBackground = CharcoalInk,
    surface = PureSheetWhite,
    onSurface = CharcoalInk,
    surfaceVariant = ArchivalSurfaceVariant,
    onSurfaceVariant = MutedSlate,
    outline = HairlineBorder,
    outlineVariant = HairlineBorder,
    error = CrimsonError,
    errorContainer = CrimsonSoft
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = Color(0xFF0B2239),
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = SlateBlueSoft,
    secondary = DarkAmber,
    onSecondary = Color(0xFF3A2300),
    secondaryContainer = Color(0xFF4E3410),
    onSecondaryContainer = NibAmberSoft,
    tertiary = DarkTeal,
    onTertiary = Color(0xFF053331),
    tertiaryContainer = Color(0xFF154745),
    onTertiaryContainer = AcademicTealSoft,
    background = DarkCanvas,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkMuted,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = Color(0xFFF2B8B5),
    errorContainer = Color(0xFF8C1D18)
)

private fun Color(argb: Long): androidx.compose.ui.graphics.Color =
    androidx.compose.ui.graphics.Color(argb)

val StudioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun SmartPaperStudioTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = StudioShapes,
        content = content
    )
}
