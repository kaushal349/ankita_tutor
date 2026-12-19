package com.ankitatutor.android.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Ultra-lightweight geometric 24dp monochrome vector icon set (~15 KB total, zero APK bloat).
 * Replaces raw OS emojis across navigation, top bars, buttons, and cards for a flagship Material 3 look.
 */
object AppIcons {

    private fun strokeIcon(
        name: String,
        block: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(block).build()

    private fun ImageVector.Builder.strokePath(block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }

    private fun ImageVector.Builder.fillPath(block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) {
        path(
            fill = SolidColor(Color.Black),
            pathBuilder = block,
        )
    }

    val Learn: ImageVector by lazy {
        strokeIcon("Learn") {
            strokePath {
                moveTo(2f, 9f); lineTo(12f, 4f); lineTo(22f, 9f); lineTo(12f, 14f); close()
                moveTo(6f, 11.5f); lineTo(6f, 16.5f); curveTo(6f, 18.2f, 9f, 19.5f, 12f, 19.5f)
                curveTo(15f, 19.5f, 18f, 18.2f, 18f, 16.5f); lineTo(18f, 11.5f)
                moveTo(22f, 9f); lineTo(22f, 15f)
            }
        }
    }

    val Practice: ImageVector by lazy {
        strokeIcon("Practice") {
            strokePath {
                moveTo(12f, 2f); curveTo(17.52f, 2f, 22f, 6.48f, 22f, 12f)
                curveTo(22f, 17.52f, 17.52f, 22f, 12f, 22f); curveTo(6.48f, 22f, 2f, 17.52f, 2f, 12f)
                curveTo(2f, 6.48f, 6.48f, 2f, 12f, 2f); close()
                moveTo(12f, 7f); curveTo(14.76f, 7f, 17f, 9.24f, 17f, 12f)
                curveTo(17f, 14.76f, 14.76f, 17f, 12f, 17f); curveTo(9.24f, 17f, 7f, 14.76f, 7f, 12f)
                curveTo(7f, 9.24f, 9.24f, 7f, 12f, 7f); close()
            }
            fillPath {
                moveTo(12f, 10.2f); curveTo(13f, 10.2f, 13.8f, 11f, 13.8f, 12f)
                curveTo(13.8f, 13f, 13f, 13.8f, 12f, 13.8f); curveTo(11f, 13.8f, 10.2f, 13f, 10.2f, 12f)
                curveTo(10.2f, 11f, 11f, 10.2f, 12f, 10.2f); close()
            }
        }
    }

    val AiSpark: ImageVector by lazy {
        strokeIcon("AiSpark") {
            strokePath {
                moveTo(12f, 2.5f); lineTo(14.2f, 9.2f); lineTo(21f, 11.5f)
                lineTo(14.2f, 13.8f); lineTo(12f, 20.5f); lineTo(9.8f, 13.8f)
                lineTo(3f, 11.5f); lineTo(9.8f, 9.2f); close()
            }
        }
    }

    val Analytics: ImageVector by lazy {
        strokeIcon("Analytics") {
            strokePath {
                moveTo(4f, 20f); lineTo(20f, 20f)
                moveTo(6.5f, 16f); lineTo(6.5f, 12f)
                moveTo(12f, 16f); lineTo(12f, 7f)
                moveTo(17.5f, 16f); lineTo(17.5f, 4f)
            }
        }
    }

    val Play: ImageVector by lazy {
        strokeIcon("Play") {
            fillPath {
                moveTo(7f, 5.2f); lineTo(19f, 12f); lineTo(7f, 18.8f); close()
            }
        }
    }

    val Pause: ImageVector by lazy {
        strokeIcon("Pause") {
            fillPath {
                moveTo(6.5f, 5f); lineTo(10.2f, 5f); lineTo(10.2f, 19f); lineTo(6.5f, 19f); close()
                moveTo(13.8f, 5f); lineTo(17.5f, 5f); lineTo(17.5f, 19f); lineTo(13.8f, 19f); close()
            }
        }
    }

    val SkipPrev: ImageVector by lazy {
        strokeIcon("SkipPrev") {
            strokePath {
                moveTo(6f, 6f); lineTo(6f, 18f)
                moveTo(18f, 6.5f); lineTo(10f, 12f); lineTo(18f, 17.5f); close()
            }
        }
    }

    val SkipNext: ImageVector by lazy {
        strokeIcon("SkipNext") {
            strokePath {
                moveTo(18f, 6f); lineTo(18f, 18f)
                moveTo(6f, 6.5f); lineTo(14f, 12f); lineTo(6f, 17.5f); close()
            }
        }
    }

    val Fullscreen: ImageVector by lazy {
        strokeIcon("Fullscreen") {
            strokePath {
                moveTo(4f, 9f); lineTo(4f, 4f); lineTo(9f, 4f)
                moveTo(15f, 4f); lineTo(20f, 4f); lineTo(20f, 9f)
                moveTo(20f, 15f); lineTo(20f, 20f); lineTo(15f, 20f)
                moveTo(9f, 20f); lineTo(4f, 20f); lineTo(4f, 15f)
            }
        }
    }

    val FullscreenExit: ImageVector by lazy {
        strokeIcon("FullscreenExit") {
            strokePath {
                moveTo(9f, 4f); lineTo(9f, 9f); lineTo(4f, 9f)
                moveTo(20f, 9f); lineTo(15f, 9f); lineTo(15f, 4f)
                moveTo(15f, 20f); lineTo(15f, 15f); lineTo(20f, 15f)
                moveTo(4f, 15f); lineTo(9f, 15f); lineTo(9f, 20f)
            }
        }
    }

    val VolumeUp: ImageVector by lazy {
        strokeIcon("VolumeUp") {
            strokePath {
                moveTo(11f, 5f); lineTo(6f, 9f); lineTo(3f, 9f); lineTo(3f, 15f)
                lineTo(6f, 15f); lineTo(11f, 19f); close()
                moveTo(15.5f, 8.5f); curveTo(17.2f, 10.2f, 17.2f, 13.8f, 15.5f, 15.5f)
                moveTo(18.5f, 6f); curveTo(21.5f, 9f, 21.5f, 15f, 18.5f, 18f)
            }
        }
    }

    val VolumeOff: ImageVector by lazy {
        strokeIcon("VolumeOff") {
            strokePath {
                moveTo(11f, 5f); lineTo(6f, 9f); lineTo(3f, 9f); lineTo(3f, 15f)
                lineTo(6f, 15f); lineTo(11f, 19f); close()
                moveTo(15.5f, 9.5f); lineTo(20.5f, 14.5f)
                moveTo(20.5f, 9.5f); lineTo(15.5f, 14.5f)
            }
        }
    }

    val Mic: ImageVector by lazy {
        strokeIcon("Mic") {
            strokePath {
                moveTo(12f, 3f); curveTo(13.66f, 3f, 15f, 4.34f, 15f, 6f)
                lineTo(15f, 11f); curveTo(15f, 12.66f, 13.66f, 14f, 12f, 14f)
                curveTo(10.34f, 14f, 9f, 12.66f, 9f, 11f); lineTo(9f, 6f)
                curveTo(9f, 4.34f, 10.34f, 3f, 12f, 3f); close()
                moveTo(5.5f, 11f); curveTo(5.5f, 14.6f, 8.4f, 17.5f, 12f, 17.5f)
                curveTo(15.6f, 17.5f, 18.5f, 14.6f, 18.5f, 11f)
                moveTo(12f, 17.5f); lineTo(12f, 21f)
                moveTo(9f, 21f); lineTo(15f, 21f)
            }
        }
    }

    val Camera: ImageVector by lazy {
        strokeIcon("Camera") {
            strokePath {
                moveTo(4f, 8f); lineTo(7f, 8f); lineTo(8.8f, 5f); lineTo(15.2f, 5f)
                lineTo(17f, 8f); lineTo(20f, 8f); curveTo(21.1f, 8f, 22f, 8.9f, 22f, 10f)
                lineTo(22f, 18f); curveTo(22f, 19.1f, 21.1f, 20f, 20f, 20f)
                lineTo(4f, 20f); curveTo(2.9f, 20f, 2f, 19.1f, 2f, 18f)
                lineTo(2f, 10f); curveTo(2f, 8.9f, 2.9f, 8f, 4f, 8f); close()
                moveTo(12f, 10.5f); curveTo(13.93f, 10.5f, 15.5f, 12.07f, 15.5f, 14f)
                curveTo(15.5f, 15.93f, 13.93f, 17.5f, 12f, 17.5f)
                curveTo(10.07f, 17.5f, 8.5f, 15.93f, 8.5f, 14f)
                curveTo(8.5f, 12.07f, 10.07f, 10.5f, 12f, 10.5f); close()
            }
        }
    }

    val Gallery: ImageVector by lazy {
        strokeIcon("Gallery") {
            strokePath {
                moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 19f); lineTo(4f, 19f); close()
                moveTo(4f, 16f); lineTo(9f, 11f); lineTo(13.5f, 15.5f); lineTo(16.5f, 12.5f); lineTo(20f, 16f)
            }
            fillPath {
                moveTo(9f, 8.2f); curveTo(9.7f, 8.2f, 10.2f, 8.7f, 10.2f, 9.4f)
                curveTo(10.2f, 10.1f, 9.7f, 10.6f, 9f, 10.6f)
                curveTo(8.3f, 10.6f, 7.8f, 10.1f, 7.8f, 9.4f)
                curveTo(7.8f, 8.7f, 8.3f, 8.2f, 9f, 8.2f); close()
            }
        }
    }

    val Palette: ImageVector by lazy {
        strokeIcon("Palette") {
            strokePath {
                moveTo(12f, 3f); curveTo(7f, 3f, 3f, 7f, 3f, 12f)
                curveTo(3f, 17f, 7f, 21f, 12f, 21f); curveTo(13.4f, 21f, 14.5f, 19.9f, 14.5f, 18.5f)
                curveTo(14.5f, 17.8f, 14.2f, 17.2f, 13.8f, 16.8f)
                curveTo(13.4f, 16.4f, 13.2f, 15.8f, 13.5f, 15.3f)
                curveTo(13.8f, 14.8f, 14.4f, 14.5f, 15f, 14.5f); lineTo(17.5f, 14.5f)
                curveTo(19.4f, 14.5f, 21f, 12.9f, 21f, 11f)
                curveTo(21f, 6.6f, 17f, 3f, 12f, 3f); close()
            }
        }
    }

    val Key: ImageVector by lazy {
        strokeIcon("Key") {
            strokePath {
                moveTo(8f, 8f); curveTo(10.2f, 8f, 12f, 9.8f, 12f, 12f)
                curveTo(12f, 14.2f, 10.2f, 16f, 8f, 16f)
                curveTo(5.8f, 16f, 4f, 14.2f, 4f, 12f)
                curveTo(4f, 9.8f, 5.8f, 8f, 8f, 8f); close()
                moveTo(12f, 12f); lineTo(21f, 12f)
                moveTo(18f, 12f); lineTo(18f, 15f)
                moveTo(21f, 12f); lineTo(21f, 15f)
            }
        }
    }

    val Bolt: ImageVector by lazy {
        strokeIcon("Bolt") {
            strokePath {
                moveTo(13f, 2.5f); lineTo(5f, 13.5f); lineTo(11.5f, 13.5f)
                lineTo(10.5f, 21.5f); lineTo(19f, 10.5f); lineTo(12.5f, 10.5f); close()
            }
        }
    }

    val Check: ImageVector by lazy {
        strokeIcon("Check") {
            strokePath {
                moveTo(4.5f, 12.5f); lineTo(9.5f, 17.5f); lineTo(19.5f, 6.5f)
            }
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("Close") {
            strokePath {
                moveTo(6f, 6f); lineTo(18f, 18f)
                moveTo(18f, 6f); lineTo(6f, 18f)
            }
        }
    }

    val ArrowBack: ImageVector by lazy {
        strokeIcon("ArrowBack") {
            strokePath {
                moveTo(19f, 12f); lineTo(5f, 12f)
                moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon("ChevronRight") {
            strokePath {
                moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f)
            }
        }
    }

    val Code: ImageVector by lazy {
        strokeIcon("Code") {
            strokePath {
                moveTo(8f, 7f); lineTo(3f, 12f); lineTo(8f, 17f)
                moveTo(16f, 7f); lineTo(21f, 12f); lineTo(16f, 17f)
                moveTo(13.5f, 5f); lineTo(10.5f, 19f)
            }
        }
    }

    val BookOpen: ImageVector by lazy {
        strokeIcon("BookOpen") {
            strokePath {
                moveTo(3f, 5.5f); lineTo(9f, 5.5f); curveTo(10.7f, 5.5f, 12f, 6.8f, 12f, 8.5f)
                lineTo(12f, 19.5f); curveTo(12f, 18.2f, 10.7f, 17.2f, 9f, 17.2f); lineTo(3f, 17.2f); close()
                moveTo(21f, 5.5f); lineTo(15f, 5.5f); curveTo(13.3f, 5.5f, 12f, 6.8f, 12f, 8.5f)
                lineTo(12f, 19.5f); curveTo(12f, 18.2f, 13.3f, 17.2f, 15f, 17.2f); lineTo(21f, 17.2f); close()
            }
        }
    }

    val Timer: ImageVector by lazy {
        strokeIcon("Timer") {
            strokePath {
                moveTo(9f, 3f); lineTo(15f, 3f)
                moveTo(12f, 6f); curveTo(16.14f, 6f, 19.5f, 9.36f, 19.5f, 13.5f)
                curveTo(19.5f, 17.64f, 16.14f, 21f, 12f, 21f)
                curveTo(7.86f, 21f, 4.5f, 17.64f, 4.5f, 13.5f)
                curveTo(4.5f, 9.36f, 7.86f, 6f, 12f, 6f); close()
                moveTo(12f, 13.5f); lineTo(15f, 10.5f)
            }
        }
    }

    val Layers: ImageVector by lazy {
        strokeIcon("Layers") {
            strokePath {
                moveTo(12f, 3f); lineTo(3f, 8f); lineTo(12f, 13f); lineTo(21f, 8f); close()
                moveTo(3f, 13f); lineTo(12f, 18f); lineTo(21f, 13f)
                moveTo(3f, 17f); lineTo(12f, 22f); lineTo(21f, 17f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        strokeIcon("Refresh") {
            strokePath {
                moveTo(20f, 11f); curveTo(19.5f, 6.8f, 16f, 3.8f, 11.8f, 4f)
                curveTo(7.5f, 4.2f, 4.2f, 7.8f, 4.2f, 12f)
                curveTo(4.2f, 16.4f, 7.8f, 20f, 12.2f, 20f)
                curveTo(15.2f, 20f, 17.9f, 18.3f, 19.2f, 15.8f)
                moveTo(20f, 5f); lineTo(20f, 11f); lineTo(14f, 11f)
            }
        }
    }

    val CloudSync: ImageVector by lazy {
        strokeIcon("CloudSync") {
            strokePath {
                moveTo(7f, 18f); lineTo(17.5f, 18f)
                curveTo(19.98f, 18f, 22f, 16.05f, 22f, 13.6f)
                curveTo(22f, 11.4f, 20.3f, 9.5f, 18.1f, 9.2f)
                curveTo(17.4f, 6.2f, 14.7f, 4f, 11.5f, 4f)
                curveTo(7.9f, 4f, 5f, 6.8f, 4.8f, 10.3f)
                curveTo(3.2f, 10.9f, 2f, 12.5f, 2f, 14.3f)
                curveTo(2f, 16.4f, 4.2f, 18f, 7f, 18f); close()
            }
        }
    }

    val Person: ImageVector by lazy {
        strokeIcon("Person") {
            strokePath {
                moveTo(12f, 4f); curveTo(14.2f, 4f, 16f, 5.8f, 16f, 8f)
                curveTo(16f, 10.2f, 14.2f, 12f, 12f, 12f)
                curveTo(9.8f, 12f, 8f, 10.2f, 8f, 8f)
                curveTo(8f, 5.8f, 9.8f, 4f, 12f, 4f); close()
                moveTo(4.5f, 20f); curveTo(4.5f, 16.6f, 7.8f, 14.5f, 12f, 14.5f)
                curveTo(16.2f, 14.5f, 19.5f, 16.6f, 19.5f, 20f)
            }
        }
    }

    val Download: ImageVector by lazy {
        strokeIcon("Download") {
            strokePath {
                moveTo(12f, 4f); lineTo(12f, 15f)
                moveTo(7.5f, 11f); lineTo(12f, 15.5f); lineTo(16.5f, 11f)
                moveTo(5f, 19.5f); lineTo(19f, 19.5f)
            }
        }
    }

    val Upload: ImageVector by lazy {
        strokeIcon("Upload") {
            strokePath {
                moveTo(12f, 15.5f); lineTo(12f, 4.5f)
                moveTo(7.5f, 8.5f); lineTo(12f, 4f); lineTo(16.5f, 8.5f)
                moveTo(5f, 19.5f); lineTo(19f, 19.5f)
            }
        }
    }

    val Chalkboard: ImageVector by lazy {
        strokeIcon("Chalkboard") {
            strokePath {
                moveTo(3f, 5f); lineTo(21f, 5f); lineTo(21f, 17f); lineTo(3f, 17f); close()
                moveTo(8f, 20f); lineTo(16f, 20f)
                moveTo(12f, 17f); lineTo(12f, 20f)
                moveTo(7f, 10f); lineTo(12f, 10f)
                moveTo(7f, 13f); lineTo(16f, 13f)
            }
        }
    }

    val Lightbulb: ImageVector by lazy {
        strokeIcon("Lightbulb") {
            strokePath {
                moveTo(9f, 18f); lineTo(15f, 18f)
                moveTo(10f, 21f); lineTo(14f, 21f)
                moveTo(12f, 3f); curveTo(8.7f, 3f, 6f, 5.7f, 6f, 9f)
                curveTo(6f, 11.2f, 7.2f, 13.1f, 9f, 14.2f); lineTo(9f, 16f); lineTo(15f, 16f)
                lineTo(15f, 14.2f); curveTo(16.8f, 13.1f, 18f, 11.2f, 18f, 9f)
                curveTo(18f, 5.7f, 15.3f, 3f, 12f, 3f); close()
            }
        }
    }
}
