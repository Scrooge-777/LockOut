package com.lockout.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lightweight inline Material vector icons replacing the 42 MB
 * `material-icons-extended` dependency (only 11 icons are needed beyond core).
 */
object LockOutIcons {

    val ExpandLess: ImageVector by lazy {
        ImageVector.Builder("ExpandLess", 24.dp, 24.dp, 24f, 24f).path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 8f); lineTo(6f, 14f); lineTo(7.41f, 15.41f)
            lineTo(12f, 10.83f); lineTo(16.59f, 15.41f); lineTo(18f, 14f); close()
        }.build()
    }

    val ExpandMore: ImageVector by lazy {
        ImageVector.Builder("ExpandMore", 24.dp, 24.dp, 24f, 24f).path(fill = SolidColor(Color.Black)) {
            moveTo(16.59f, 8.59f); lineTo(12f, 13.17f); lineTo(7.41f, 8.59f)
            lineTo(6f, 10f); lineTo(12f, 16f); lineTo(18f, 10f); close()
        }.build()
    }

    val BarChart: ImageVector by lazy {
        ImageVector.Builder("BarChart", 24.dp, 24.dp, 24f, 24f).path(fill = SolidColor(Color.Black)) {
            moveTo(4f, 9f); horizontalLineTo(8f); verticalLineTo(20f); horizontalLineTo(4f); close()
            moveTo(10f, 4f); horizontalLineTo(14f); verticalLineTo(20f); horizontalLineTo(10f); close()
            moveTo(16f, 13f); horizontalLineTo(20f); verticalLineTo(20f); horizontalLineTo(16f); close()
        }.build()
    }

    val LockClock: ImageVector by lazy {
        ImageVector.Builder("LockClock", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(18f, 8f); horizontalLineTo(17f); verticalLineTo(6f)
                curveTo(17f, 3.24f, 14.76f, 1f, 12f, 1f)
                reflectiveCurveTo(7f, 3.24f, 7f, 6f); verticalLineTo(8f); horizontalLineTo(6f)
                curveTo(4.9f, 8f, 4f, 8.9f, 4f, 10f); verticalLineTo(20f)
                curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f); horizontalLineTo(18f)
                curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f); verticalLineTo(10f)
                curveTo(20f, 8.9f, 19.1f, 8f, 18f, 8f); close()
                moveTo(9f, 6f); curveTo(9f, 4.34f, 10.34f, 3f, 12f, 3f)
                reflectiveCurveTo(15f, 4.34f, 15f, 6f); verticalLineTo(8f); horizontalLineTo(9f); close()
                moveTo(12f, 17f); curveTo(10.9f, 17f, 10f, 16.1f, 10f, 15f)
                reflectiveCurveTo(10.9f, 13f, 12f, 13f); reflectiveCurveTo(14f, 13.9f, 14f, 15f)
                reflectiveCurveTo(13.1f, 17f, 12f, 17f); close()
            }
        }.build()
    }

    val CalendarMonth: ImageVector by lazy {
        ImageVector.Builder("CalendarMonth", 24.dp, 24.dp, 24f, 24f).path(fill = SolidColor(Color.Black)) {
            moveTo(19f, 4f); horizontalLineTo(18f); verticalLineTo(2f); horizontalLineTo(16f); verticalLineTo(4f)
            horizontalLineTo(8f); verticalLineTo(2f); horizontalLineTo(6f); verticalLineTo(4f); horizontalLineTo(5f)
            curveTo(3.9f, 4f, 3f, 4.9f, 3f, 6f); verticalLineTo(20f)
            curveTo(3f, 21.1f, 3.9f, 22f, 5f, 22f); horizontalLineTo(19f)
            curveTo(20.1f, 22f, 21f, 21.1f, 21f, 20f); verticalLineTo(6f)
            curveTo(21f, 4.9f, 20.1f, 4f, 19f, 4f); close()
            moveTo(19f, 20f); horizontalLineTo(5f); verticalLineTo(10f); horizontalLineTo(19f); close()
            moveTo(7f, 12f); horizontalLineTo(9f); verticalLineTo(14f); horizontalLineTo(7f); close()
            moveTo(11f, 12f); horizontalLineTo(13f); verticalLineTo(14f); horizontalLineTo(11f); close()
            moveTo(15f, 12f); horizontalLineTo(17f); verticalLineTo(14f); horizontalLineTo(15f); close()
        }.build()
    }

    val QueryStats: ImageVector by lazy {
        ImageVector.Builder("QueryStats", 24.dp, 24.dp, 24f, 24f).path(fill = SolidColor(Color.Black)) {
            moveTo(3f, 17f); lineTo(9f, 11f); lineTo(13f, 15f); lineTo(21f, 7f)
            lineTo(19.59f, 5.59f); lineTo(13f, 12.17f); lineTo(9f, 8.17f); lineTo(1.59f, 15.59f); close()
            moveTo(3f, 20f); horizontalLineTo(21f); verticalLineTo(22f); horizontalLineTo(3f); close()
        }.build()
    }

    val Layers: ImageVector by lazy {
        ImageVector.Builder("Layers", 24.dp, 24.dp, 24f, 24f).path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 16f); lineTo(4.62f, 10.26f); lineTo(3f, 11.52f); lineTo(12f, 18.52f)
            lineTo(21f, 11.52f); lineTo(19.38f, 10.26f); close()
            moveTo(12f, 13.47f); lineTo(19.36f, 7.73f); lineTo(12f, 2f); lineTo(4.64f, 7.73f); close()
            moveTo(12f, 21.05f); lineTo(4.62f, 15.32f); lineTo(3f, 16.58f); lineTo(12f, 23.58f)
            lineTo(21f, 16.58f); lineTo(19.37f, 15.31f); close()
        }.build()
    }

    val BatteryChargingFull: ImageVector by lazy {
        ImageVector.Builder("BatteryChargingFull", 24.dp, 24.dp, 24f, 24f).path(fill = SolidColor(Color.Black)) {
            moveTo(15.67f, 4f); horizontalLineTo(14f); verticalLineTo(2f); horizontalLineTo(10f); verticalLineTo(4f)
            horizontalLineTo(8.33f); curveTo(7.6f, 4f, 7f, 4.6f, 7f, 5.33f); verticalLineTo(20.67f)
            curveTo(7f, 21.4f, 7.6f, 22f, 8.33f, 22f); horizontalLineTo(15.67f)
            curveTo(16.4f, 22f, 17f, 21.4f, 17f, 20.67f); verticalLineTo(5.33f)
            curveTo(17f, 4.6f, 16.4f, 4f, 15.67f, 4f); close()
            moveTo(11f, 20f); verticalLineTo(14.5f); horizontalLineTo(9f); lineTo(13f, 7f)
            verticalLineTo(12.5f); horizontalLineTo(15f); close()
        }.build()
    }

    val AccessibilityNew: ImageVector by lazy {
        ImageVector.Builder("AccessibilityNew", 24.dp, 24.dp, 24f, 24f).path(fill = SolidColor(Color.Black)) {
            moveTo(20.5f, 6f); curveTo(17.89f, 6.7f, 14.83f, 7f, 12f, 7f)
            reflectiveCurveTo(6.11f, 6.7f, 3.5f, 6f); lineTo(3f, 8f)
            curveTo(4.86f, 8.5f, 7f, 8.83f, 9f, 9f); verticalLineTo(22f); horizontalLineTo(11f)
            verticalLineTo(16f); horizontalLineTo(13f); verticalLineTo(22f); horizontalLineTo(15f)
            verticalLineTo(9f); curveTo(17f, 8.83f, 19.14f, 8.5f, 21f, 8f); close()
            moveTo(12f, 6f); curveTo(13.1f, 6f, 14f, 5.1f, 14f, 4f)
            reflectiveCurveTo(13.1f, 2f, 12f, 2f); reflectiveCurveTo(10f, 2.9f, 10f, 4f)
            reflectiveCurveTo(10.9f, 6f, 12f, 6f); close()
        }.build()
    }

    val NotificationsOff: ImageVector by lazy {
        ImageVector.Builder("NotificationsOff", 24.dp, 24.dp, 24f, 24f).path(fill = SolidColor(Color.Black)) {
            moveTo(20f, 18.69f); lineTo(7.84f, 6.14f); lineTo(5.27f, 3.49f); lineTo(4f, 4.76f)
            lineTo(6.8f, 7.56f); curveTo(6.29f, 8.57f, 6f, 9.74f, 6f, 11f); verticalLineTo(16f)
            lineTo(4f, 18f); verticalLineTo(19f); horizontalLineTo(17.73f); lineTo(19.73f, 21f); lineTo(21f, 19.73f); close()
            moveTo(12f, 22f); curveTo(13.1f, 22f, 14f, 21.1f, 14f, 20f); horizontalLineTo(10f)
            curveTo(10f, 21.1f, 10.9f, 22f, 12f, 22f); close()
            moveTo(18f, 14.68f); verticalLineTo(11f); curveTo(18f, 7.93f, 16.36f, 5.36f, 13.5f, 4.68f)
            verticalLineTo(4f); curveTo(13.5f, 3.17f, 12.83f, 2.5f, 12f, 2.5f)
            reflectiveCurveTo(10.5f, 3.17f, 10.5f, 4f); verticalLineTo(4.68f)
            curveTo(10.17f, 4.76f, 9.86f, 4.86f, 9.56f, 4.98f); close()
        }.build()
    }

    val AdminPanelSettings: ImageVector by lazy {
        ImageVector.Builder("AdminPanelSettings", 24.dp, 24.dp, 24f, 24f).path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 1f); lineTo(3f, 5f); verticalLineTo(11f)
            curveTo(3f, 16.55f, 6.84f, 21.74f, 12f, 23f)
            curveTo(17.16f, 21.74f, 21f, 16.55f, 21f, 11f); verticalLineTo(5f); close()
            moveTo(10f, 17f); lineTo(6f, 13f); lineTo(7.41f, 11.59f)
            lineTo(10f, 14.17f); lineTo(16.59f, 7.58f); lineTo(18f, 9f); close()
        }.build()
    }
}
