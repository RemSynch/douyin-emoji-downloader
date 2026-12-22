package com.remsynch.douyinemoji.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

private val BrandRed = Color(0xFFD81E4A)
private val BrandRedDark = Color(0xFFFFB1C0)
private val BrandRedContainer = Color(0xFFFFD9E0)

val LightColors = lightColorScheme(
    surfaceTint = BrandRed,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFF1F3),
    surfaceContainer = Color(0xFFFAEBEE),
    surfaceContainerHigh = Color(0xFFF6E6E9),
    surfaceContainerHighest = Color(0xFFF0E0E4),
    outlineVariant = Color(0xFFE1CDD2),
    primary = BrandRed,
    onPrimary = Color.White,
    primaryContainer = BrandRedContainer,
    onPrimaryContainer = Color(0xFF3F0013),
    secondary = Color(0xFF98405A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFD9E0),
    onSecondaryContainer = Color(0xFF71142E),
    tertiary = Color(0xFF89505E),
    background = Color(0xFFFFF7F8),
    onBackground = Color(0xFF211A1C),
    surface = Color(0xFFFFF7F8),
    onSurface = Color(0xFF211A1C),
    surfaceVariant = Color(0xFFF4DDE1),
    onSurfaceVariant = Color(0xFF534347),
    outline = Color(0xFF857377),
)

val DarkColors = darkColorScheme(
    surfaceTint = BrandRedDark,
    surfaceContainerLowest = Color(0xFF110E10),
    surfaceContainerLow = Color(0xFF211B1F),
    surfaceContainer = Color(0xFF271F23),
    surfaceContainerHigh = Color(0xFF30272B),
    surfaceContainerHighest = Color(0xFF3C3035),
    outlineVariant = Color(0xFF55464C),
    primary = BrandRedDark,
    onPrimary = Color(0xFF67001F),
    primaryContainer = Color(0xFF9B0B33),
    onPrimaryContainer = BrandRedContainer,
    secondary = Color(0xFFFFB1C0),
    onSecondary = Color(0xFF67001F),
    secondaryContainer = Color(0xFF763045),
    onSecondaryContainer = Color(0xFFFFD9E0),
    tertiary = Color(0xFFEDB8C5),
    background = Color(0xFF161217),
    onBackground = Color(0xFFEDE0E2),
    surface = Color(0xFF161217),
    onSurface = Color(0xFFEDE0E2),
    surfaceVariant = Color(0xFF4E3F43),
    onSurfaceVariant = Color(0xFFD8C2C6),
    outline = Color(0xFF9F8C90),
)
