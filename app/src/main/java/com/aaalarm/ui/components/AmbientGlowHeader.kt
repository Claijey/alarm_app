package com.aaalarm.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aaalarm.ui.theme.AAALarmTheme

enum class CircadianPhase(val label: String) {
    NIGHT("GECE"),
    PRE_DAWN("ŞAFAĞA YAKIN"),
    MORNING("SABAH"),
    DAY("GÜN IŞIĞI"),
    EVENING("AKŞAM"),
}

fun resolveCircadianPhase(hourOfDay: Int): CircadianPhase = when (hourOfDay) {
    in 0..4 -> CircadianPhase.NIGHT
    in 5..6 -> CircadianPhase.PRE_DAWN
    in 7..10 -> CircadianPhase.MORNING
    in 11..17 -> CircadianPhase.DAY
    in 18..20 -> CircadianPhase.EVENING
    else -> CircadianPhase.NIGHT
}

/**
 * Subtle circadian ambient glow anchored at the top edge of the Home screen.
 * Shifts gently from deep calm night blue during night to warm amber near dawn.
 * Strictly avoids neon, purple, pink, or saturated gradients.
 */
@Composable
fun AmbientGlowBackdrop(
    phase: CircadianPhase,
    modifier: Modifier = Modifier,
    height: Dp = 260.dp,
) {
    val colors = AAALarmTheme.colors

    val primaryGlow by animateColorAsState(
        targetValue = when (phase) {
            CircadianPhase.NIGHT -> colors.nightBlue.copy(alpha = 0.22f)
            CircadianPhase.PRE_DAWN -> colors.amberDeep.copy(alpha = 0.20f)
            CircadianPhase.MORNING -> colors.amberAccent.copy(alpha = 0.20f)
            CircadianPhase.DAY -> colors.amberAccent.copy(alpha = 0.11f)
            CircadianPhase.EVENING -> colors.nightBlue.copy(alpha = 0.16f)
        },
        animationSpec = tween(durationMillis = 800),
        label = "ambientPrimary",
    )

    val secondaryGlow by animateColorAsState(
        targetValue = when (phase) {
            CircadianPhase.NIGHT -> colors.nightBlueAmbient.copy(alpha = 0.16f)
            CircadianPhase.PRE_DAWN -> colors.nightBlue.copy(alpha = 0.10f)
            CircadianPhase.MORNING -> colors.amberDeep.copy(alpha = 0.08f)
            CircadianPhase.DAY -> colors.nightBlue.copy(alpha = 0.05f)
            CircadianPhase.EVENING -> colors.amberDeep.copy(alpha = 0.10f)
        },
        animationSpec = tween(durationMillis = 800),
        label = "ambientSecondary",
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
    ) {
        val center = Offset(x = size.width * 0.5f, y = -size.height * 0.18f)
        val radius = maxOf(size.width * 0.85f, size.height * 1.15f)
        drawRect(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to primaryGlow,
                    0.48f to secondaryGlow,
                    1.0f to Color.Transparent,
                ),
                center = center,
                radius = radius,
            ),
        )
    }
}
