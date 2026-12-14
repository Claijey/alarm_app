package com.aaalarm.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.aaalarm.R

/**
 * Circadian Warm Dark Mode palette defined in PRD Section 6.
 * Strict rules: no pure black, no blinding white, no purple/neon gradients.
 */
@Immutable
data class AAALarmColors(
    val background: Color = Color(0xFF0D0E11),
    val surface: Color = Color(0xFF16181D),
    val surfaceBorder: Color = Color(0xFF23262E),
    val surfaceSubtle: Color = Color(0xFF1C1F26),
    val textPrimary: Color = Color(0xFFF4F1EA),
    val textSecondary: Color = Color(0xFF8E929B),
    val textTertiary: Color = Color(0xFF5C606B),
    val amberAccent: Color = Color(0xFFF5A65B),
    val amberDeep: Color = Color(0xFFE87A3E),
    val nightBlue: Color = Color(0xFF6B7FA3),
    val nightBlueAmbient: Color = Color(0xFF20304B),
)

/**
 * 8dp grid spacing & geometry tokens for calm, breathable bedside layouts.
 */
@Immutable
data class AAALarmSpacing(
    val unit: Dp = 8.dp,
    val compact: Dp = 12.dp,
    val medium: Dp = 16.dp,
    val screenHorizontal: Dp = 24.dp,
    val cardPadding: Dp = 24.dp,
    val sectionGap: Dp = 28.dp,
    val largeGap: Dp = 32.dp,
    val cardRadius: Dp = 24.dp,
    val hairlineBorder: Dp = 1.dp,
)

val PlusJakartaSans = FontFamily(
    Font(R.font.plus_jakarta_sans_light, FontWeight.Light),
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
)

/**
 * Specialized bedside typography with OpenType tabular numerals ("tnum")
 * so time and metric displays never jitter horizontally during live drags.
 */
@Immutable
data class AAALarmTypeScale(
    val clockHero: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.Light,
        fontSize = 64.sp,
        lineHeight = 70.sp,
        letterSpacing = (-0.03).em,
        fontFeatureSettings = "tnum",
    ),
    val clockDisplay: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.Light,
        fontSize = 52.sp,
        lineHeight = 58.sp,
        letterSpacing = (-0.025).em,
        fontFeatureSettings = "tnum",
    ),
    val clockMedium: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.Normal,
        fontSize = 40.sp,
        lineHeight = 46.sp,
        letterSpacing = (-0.02).em,
        fontFeatureSettings = "tnum",
    ),
    val clockCompact: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.015).em,
        fontFeatureSettings = "tnum",
    ),
    val techLabel: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.08.em,
    ),
    val techLabelNumeric: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.08.em,
        fontFeatureSettings = "tnum",
    ),
    val numericBody: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontFeatureSettings = "tnum",
    ),
    val numericCaption: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum",
    ),
    val body: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    ),
    val title: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.Medium,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.01).em,
    ),
)

private val DefaultColors = AAALarmColors()
private val DefaultSpacing = AAALarmSpacing()
private val DefaultTypeScale = AAALarmTypeScale()

val LocalAAALarmColors = staticCompositionLocalOf { DefaultColors }
val LocalAAALarmSpacing = staticCompositionLocalOf { DefaultSpacing }
val LocalAAALarmType = staticCompositionLocalOf { DefaultTypeScale }

private val MaterialDarkScheme = darkColorScheme(
    primary = DefaultColors.amberAccent,
    onPrimary = DefaultColors.background,
    secondary = DefaultColors.nightBlue,
    onSecondary = DefaultColors.textPrimary,
    tertiary = DefaultColors.amberDeep,
    background = DefaultColors.background,
    onBackground = DefaultColors.textPrimary,
    surface = DefaultColors.surface,
    onSurface = DefaultColors.textPrimary,
    surfaceVariant = DefaultColors.surfaceSubtle,
    onSurfaceVariant = DefaultColors.textSecondary,
    outline = DefaultColors.surfaceBorder,
    outlineVariant = DefaultColors.surfaceBorder,
)

private val MaterialTypography = Typography(
    displayLarge = DefaultTypeScale.clockHero,
    displayMedium = DefaultTypeScale.clockDisplay,
    displaySmall = DefaultTypeScale.clockMedium,
    headlineSmall = DefaultTypeScale.clockCompact,
    titleMedium = DefaultTypeScale.title,
    bodyMedium = DefaultTypeScale.body,
    bodySmall = DefaultTypeScale.numericCaption,
    labelMedium = DefaultTypeScale.techLabel,
    labelSmall = DefaultTypeScale.techLabelNumeric,
)

object AAALarmTheme {
    val colors: AAALarmColors
        @Composable get() = LocalAAALarmColors.current

    val spacing: AAALarmSpacing
        @Composable get() = LocalAAALarmSpacing.current

    val type: AAALarmTypeScale
        @Composable get() = LocalAAALarmType.current
}

@Composable
fun AAALarmTheme(
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalAAALarmColors provides DefaultColors,
        LocalAAALarmSpacing provides DefaultSpacing,
        LocalAAALarmType provides DefaultTypeScale,
    ) {
        MaterialTheme(
            colorScheme = MaterialDarkScheme,
            typography = MaterialTypography,
            content = content,
        )
    }
}
