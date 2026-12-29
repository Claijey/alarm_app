package com.aaalarm.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Consistent 1.5dp stroke vector icon set (Lucide / Material Symbols Rounded spirit).
 * Strictly replaces all emojis across the entire UI.
 */
object AppIcons {

    private val strokeBrush = SolidColor(Color.White)

    val Moon: ImageVector by lazy {
        ImageVector.Builder(
            name = "Moon",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(20.5f, 14.5f)
                arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 9.5f, 3.5f)
                arcTo(6.8f, 6.8f, 0f, isMoreThanHalf = false, isPositiveArc = false, 20.5f, 14.5f)
                close()
            }
        }.build()
    }

    val Sun: ImageVector by lazy {
        ImageVector.Builder(
            name = "Sun",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Center circle (r = 4)
                moveTo(16f, 12f)
                arcTo(4f, 4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 8f, 12f)
                arcTo(4f, 4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 16f, 12f)
                // Cardinal & diagonal rays
                moveTo(12f, 2.75f); lineTo(12f, 5f)
                moveTo(12f, 19f); lineTo(12f, 21.25f)
                moveTo(2.75f, 12f); lineTo(5f, 12f)
                moveTo(19f, 12f); lineTo(21.25f, 12f)
                moveTo(5.46f, 5.46f); lineTo(7.05f, 7.05f)
                moveTo(16.95f, 16.95f); lineTo(18.54f, 18.54f)
                moveTo(18.54f, 5.46f); lineTo(16.95f, 7.05f)
                moveTo(7.05f, 16.95f); lineTo(5.46f, 18.54f)
            }
        }.build()
    }

    val BedsideClock: ImageVector by lazy {
        ImageVector.Builder(
            name = "BedsideClock",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(20.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 3.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 20.5f, 12f)
                moveTo(12f, 7.5f)
                lineTo(12f, 12f)
                lineTo(15.25f, 13.75f)
            }
        }.build()
    }

    val SleepArc: ImageVector by lazy {
        ImageVector.Builder(
            name = "SleepArc",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Base subtle dial arc
                moveTo(6.34f, 6.34f)
                arcTo(8f, 8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 6.34f, 17.66f)
                // Endpoints indicators
                moveTo(12f, 4f); lineTo(12f, 6f)
                moveTo(20f, 12f); lineTo(18f, 12f)
                moveTo(12f, 20f); lineTo(12f, 18f)
            }
        }.build()
    }

    val TimelineBars: ImageVector by lazy {
        ImageVector.Builder(
            name = "TimelineBars",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5.5f, 8f); lineTo(5.5f, 18.5f)
                moveTo(10f, 5.5f); lineTo(10f, 16.5f)
                moveTo(14.5f, 9f); lineTo(14.5f, 19f)
                moveTo(19f, 6.5f); lineTo(19f, 17f)
            }
        }.build()
    }

    val Sliders: ImageVector by lazy {
        ImageVector.Builder(
            name = "Sliders",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 8f); lineTo(13f, 8f)
                moveTo(17f, 8f); lineTo(20f, 8f)
                moveTo(17f, 8f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 13f, 8f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 17f, 8f)

                moveTo(4f, 16f); lineTo(7f, 16f)
                moveTo(11f, 16f); lineTo(20f, 16f)
                moveTo(11f, 16f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 7f, 16f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11f, 16f)
            }
        }.build()
    }

    val ChevronRight: ImageVector by lazy {
        ImageVector.Builder(
            name = "ChevronRight",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9.5f, 6.5f)
                lineTo(15f, 12f)
                lineTo(9.5f, 17.5f)
            }
        }.build()
    }

    val SoundWave: ImageVector by lazy {
        ImageVector.Builder(
            name = "SoundWave",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 10.5f); lineTo(4f, 13.5f)
                moveTo(8f, 7.5f); lineTo(8f, 16.5f)
                moveTo(12f, 5f); lineTo(12f, 19f)
                moveTo(16f, 8.5f); lineTo(16f, 15.5f)
                moveTo(20f, 10.5f); lineTo(20f, 13.5f)
            }
        }.build()
    }

    val Check: ImageVector by lazy {
        ImageVector.Builder(
            name = "Check",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5.5f, 12.5f)
                lineTo(10f, 17f)
                lineTo(18.5f, 7.5f)
            }
        }.build()
    }

    val Shield: ImageVector by lazy {
        ImageVector.Builder(
            name = "Shield",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3.25f)
                lineTo(19f, 6.25f)
                verticalLineTo(11.5f)
                curveTo(19f, 16.0f, 15.9f, 19.6f, 12f, 20.75f)
                curveTo(8.1f, 19.6f, 5f, 16.0f, 5f, 11.5f)
                verticalLineTo(6.25f)
                lineTo(12f, 3.25f)
                close()
            }
        }.build()
    }

    val Bell: ImageVector by lazy {
        ImageVector.Builder(
            name = "Bell",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6.5f, 10f)
                arcTo(5.5f, 5.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 17.5f, 10f)
                verticalLineTo(14.5f)
                lineTo(19.25f, 17f)
                horizontalLineTo(4.75f)
                lineTo(6.5f, 14.5f)
                verticalLineTo(10f)
                close()
                moveTo(10f, 19.75f)
                arcTo(2.2f, 2.2f, 0f, isMoreThanHalf = false, isPositiveArc = false, 14f, 19.75f)
            }
        }.build()
    }

    val Battery: ImageVector by lazy {
        ImageVector.Builder(
            name = "Battery",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5f, 7.5f)
                horizontalLineTo(17f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 19f, 9.5f)
                verticalLineTo(14.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 17f, 16.5f)
                horizontalLineTo(5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 3f, 14.5f)
                verticalLineTo(9.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 5f, 7.5f)
                close()
                moveTo(21.25f, 10.5f)
                verticalLineTo(13.5f)
            }
        }.build()
    }

    val Plus: ImageVector by lazy {
        ImageVector.Builder(
            name = "Plus",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 6f); lineTo(12f, 18f)
                moveTo(6f, 12f); lineTo(18f, 12f)
            }
        }.build()
    }

    val Minus: ImageVector by lazy {
        ImageVector.Builder(
            name = "Minus",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6f, 12f); lineTo(18f, 12f)
            }
        }.build()
    }

    val QrScan: ImageVector by lazy {
        ImageVector.Builder(
            name = "QrScan",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Viewfinder corners
                moveTo(4f, 8f); lineTo(4f, 5.5f); lineTo(5.5f, 4f); lineTo(8f, 4f)
                moveTo(16f, 4f); lineTo(18.5f, 4f); lineTo(20f, 5.5f); lineTo(20f, 8f)
                moveTo(20f, 16f); lineTo(20f, 18.5f); lineTo(18.5f, 20f); lineTo(16f, 20f)
                moveTo(8f, 20f); lineTo(5.5f, 20f); lineTo(4f, 18.5f); lineTo(4f, 16f)
                // Minimal barcode lines inside
                moveTo(8f, 9f); lineTo(8f, 15f)
                moveTo(11.5f, 9f); lineTo(11.5f, 15f)
                moveTo(15.5f, 9f); lineTo(15.5f, 15f)
            }
        }.build()
    }

    val Footsteps: ImageVector by lazy {
        ImageVector.Builder(
            name = "Footsteps",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Minimal geometric stepping motion / cadence lines
                moveTo(6f, 16.5f); lineTo(10f, 12.5f); lineTo(13.5f, 14.5f); lineTo(18f, 8.5f)
                moveTo(15f, 8.5f); lineTo(18f, 8.5f); lineTo(18f, 11.5f)
                moveTo(5f, 19.5f); lineTo(19f, 19.5f)
            }
        }.build()
    }

    val Flashlight: ImageVector by lazy {
        ImageVector.Builder(
            name = "Flashlight",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(13f, 3.5f)
                lineTo(6.5f, 13f)
                horizontalLineTo(12f)
                lineTo(11f, 20.5f)
                lineTo(17.5f, 11f)
                horizontalLineTo(12f)
                lineTo(13f, 3.5f)
                close()
            }
        }.build()
    }

    val Close: ImageVector by lazy {
        ImageVector.Builder(
            name = "Close",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6.5f, 6.5f); lineTo(17.5f, 17.5f)
                moveTo(17.5f, 6.5f); lineTo(6.5f, 17.5f)
            }
        }.build()
    }

    val ShakePhone: ImageVector by lazy {
        ImageVector.Builder(
            name = "ShakePhone",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Minimal phone body
                moveTo(9.5f, 4.5f)
                horizontalLineTo(14.5f)
                arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 16f, 6f)
                verticalLineTo(18f)
                arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 14.5f, 19.5f)
                horizontalLineTo(9.5f)
                arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 8f, 18f)
                verticalLineTo(6f)
                arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 9.5f, 4.5f)
                close()
                // Subtle home indicator line
                moveTo(11f, 17f); lineTo(13f, 17f)
                // Left & right motion arcs
                moveTo(5.2f, 8.5f); lineTo(4f, 12f); lineTo(5.2f, 15.5f)
                moveTo(18.8f, 8.5f); lineTo(20f, 12f); lineTo(18.8f, 15.5f)
            }
        }.build()
    }

    val LightBulb: ImageVector by lazy {
        ImageVector.Builder(
            name = "LightBulb",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9f, 18f); lineTo(15f, 18f)
                moveTo(10f, 21f); lineTo(14f, 21f)
                moveTo(9f, 15.2f)
                curveTo(6.8f, 13.8f, 5.5f, 11.7f, 5.5f, 9.2f)
                arcTo(6.5f, 6.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 18.5f, 9.2f)
                curveTo(18.5f, 11.7f, 17.2f, 13.8f, 15f, 15.2f)
                lineTo(15f, 16f)
                lineTo(9f, 16f)
                close()
            }
        }.build()
    }

    val Refresh: ImageVector by lazy {
        ImageVector.Builder(
            name = "Refresh",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(19.5f, 12f)
                arcTo(7.5f, 7.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 17.3f, 6.7f)
                moveTo(19.5f, 4.5f); lineTo(19.5f, 8.5f); lineTo(15.5f, 8.5f)
            }
        }.build()
    }

    val Power: ImageVector by lazy {
        ImageVector.Builder(
            name = "Power",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3.5f); lineTo(12f, 11.5f)
                moveTo(6.8f, 6.8f)
                arcTo(7.5f, 7.5f, 0f, isMoreThanHalf = true, isPositiveArc = false, 17.2f, 6.8f)
            }
        }.build()
    }

    val Trash: ImageVector by lazy {
        ImageVector.Builder(
            name = "Trash",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4.5f, 7f); lineTo(19.5f, 7f)
                moveTo(9f, 7f); lineTo(9f, 4.5f); lineTo(15f, 4.5f); lineTo(15f, 7f)
                moveTo(6.5f, 7f); lineTo(7.5f, 19.5f); lineTo(16.5f, 19.5f); lineTo(17.5f, 7f)
                moveTo(10f, 11f); lineTo(10f, 16f)
                moveTo(14f, 11f); lineTo(14f, 16f)
            }
        }.build()
    }
}
