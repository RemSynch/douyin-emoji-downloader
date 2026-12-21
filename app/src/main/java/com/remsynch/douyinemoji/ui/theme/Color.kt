package com.remsynch.douyinemoji.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

private val BrandRed = Color(0xFFD81E4A)
private val BrandRedDark = Color(0xFFFFB1C0)
private val BrandRedContainer = Color(0xFFFFD9E0)

val LightColors = lightColorScheme(
    primary = BrandRed,
    onPrimary = Color.White,
    primaryContainer = BrandRedContainer,
    onPrimaryContainer = Color(0xFF3F0013),
    secondary = Color(0xFF006A6A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF9CF2F0),
    onSecondaryContainer = Color(0xFF002020),
    tertiary = Color(0xFF6B5778),
    background = Color(0xFFFFF7F8),
    onBackground = Color(0xFF211A1C),
    surface = Color(0xFFFFF7F8),
    onSurface = Color(0xFF211A1C),
    surfaceVariant = Color(0xFFF4DDE1),
    onSurfaceVariant = Color(0xFF534347),
    outline = Color(0xFF857377),
)

val DarkColors = darkColorScheme(
    primary = BrandRedDark,
    onPrimary = Color(0xFF67001F),
    primaryContainer = Color(0xFF9B0B33),
    onPrimaryContainer = BrandRedContainer,
    secondary = Color(0xFF80D5D3),
    onSecondary = Color(0xFF003737),
    secondaryContainer = Color(0xFF004F4F),
    onSecondaryContainer = Color(0xFF9CF2F0),
    tertiary = Color(0xFFD7BEDA),
    background = Color(0xFF161217),
    onBackground = Color(0xFFEDE0E2),
    surface = Color(0xFF161217),
    onSurface = Color(0xFFEDE0E2),
    surfaceVariant = Color(0xFF4E3F43),
    onSurfaceVariant = Color(0xFFD8C2C6),
    outline = Color(0xFF9F8C90),
)
