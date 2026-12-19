package com.ankitatutor.android.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.ankitatutor.android.data.model.CompetencyGraph
import com.ankitatutor.android.data.model.PaperAnnotation
import com.ankitatutor.android.ui.theme.TutorTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val RADAR_AXES = listOf(
    "dsa" to "DSA Patterns",
    "complexity" to "Big-O",
    "coding" to "Java Code",
    "java" to "Java & Spring",
    "data" to "MySQL & Redis",
    "design" to "System Design",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompetencyRadarCard(
    graph: CompetencyGraph,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val hairline = TutorTheme.colors.hairline
    val muted = TutorTheme.colors.muted
    val values = RADAR_AXES.map { (k, _) -> (graph.axes[k] ?: 30).coerceIn(5, 100) }
    val avg = values.average().roundToInt()

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, hairline),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "COMPETENCY INTELLIGENCE GRAPH",
                        style = MaterialTheme.typography.labelSmall,
                        color = primary,
                    )
                    Text(
                        text = "Interview Readiness · $avg%",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "${graph.scanHistory.size} scans",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // 6-Axis Radar Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(195.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val radius = size.minDimension * 0.42f
                    val count = RADAR_AXES.size

                    // Concentric guide webs
                    listOf(0.33f, 0.66f, 1.0f).forEach { ring ->
                        val webPath = Path()
                        for (i in 0 until count) {
                            val angle = (-PI / 2.0) + (2.0 * PI * i / count)
                            val x = cx + (radius * ring * cos(angle)).toFloat()
                            val y = cy + (radius * ring * sin(angle)).toFloat()
                            if (i == 0) webPath.moveTo(x, y) else webPath.lineTo(x, y)
                        }
                        webPath.close()
                        drawPath(webPath, color = hairline, style = Stroke(width = 1.5f))
                    }

                    // Spokes
                    for (i in 0 until count) {
                        val angle = (-PI / 2.0) + (2.0 * PI * i / count)
                        val x = cx + (radius * cos(angle)).toFloat()
                        val y = cy + (radius * sin(angle)).toFloat()
                        drawLine(hairline, start = Offset(cx, cy), end = Offset(x, y), strokeWidth = 1.2f)
                    }

                    // Data polygon
                    val dataPath = Path()
                    val pts = mutableListOf<Offset>()
                    for (i in 0 until count) {
                        val frac = values[i] / 100f
                        val angle = (-PI / 2.0) + (2.0 * PI * i / count)
                        val x = cx + (radius * frac * cos(angle)).toFloat()
                        val y = cy + (radius * frac * sin(angle)).toFloat()
                        pts.add(Offset(x, y))
                        if (i == 0) dataPath.moveTo(x, y) else dataPath.lineTo(x, y)
                    }
                    dataPath.close()
                    drawPath(dataPath, color = primary.copy(alpha = 0.22f))
                    drawPath(dataPath, color = primary, style = Stroke(width = 3.2f))
                    pts.forEach { p ->
                        drawCircle(color = primary, radius = 5.5f, center = p)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Readable 2-column axis score pills
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RADAR_AXES.forEachIndexed { idx, (_, label) ->
                    val score = values[idx]
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TutorTheme.colors.surface2,
                    ) {
                        Text(
                            text = "$label: $score%",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (score >= 65) primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            val topStrengths = graph.strengths.entries.sortedByDescending { it.value }.take(4)
            val topStruggles = graph.struggles.entries.sortedByDescending { it.value }.take(4)
            if (topStrengths.isNotEmpty() || topStruggles.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                if (topStrengths.isNotEmpty()) {
                    Text("Strongest Signals", style = MaterialTheme.typography.labelMedium, color = primary)
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        topStrengths.forEach { (tag, count) ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = "✓ $tag ($count)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
                if (topStruggles.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Focus Areas to Sharpen", style = MaterialTheme.typography.labelMedium, color = TutorTheme.colors.rose)
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        topStruggles.forEach { (tag, count) ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = TutorTheme.colors.roseContainer,
                            ) {
                                Text(
                                    text = "⚡ $tag ($count)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TutorTheme.colors.rose,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Complete Teacher sessions, Java live checkpoints, or Paper Scans to populate strengths & focus tags.",
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                )
            }
        }
    }
}

@Composable
fun AnnotatedPaperPhoto(
    bitmap: Bitmap,
    annotations: List<PaperAnnotation>,
    showPenMarks: Boolean,
    modifier: Modifier = Modifier,
) {
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val ratio = (bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)).coerceIn(0.45f, 2.0f)
    val spacedAnnotations = remember(annotations) {
        val sorted = annotations.sortedBy { it.yPercent }
        val result = mutableListOf<Pair<PaperAnnotation, Int>>()
        var lastY = -100
        for (ann in sorted) {
            val desired = ann.yPercent.coerceIn(8, 86)
            val placed = if (desired - lastY < 12) (lastY + 12).coerceAtMost(88) else desired
            result.add(ann to placed)
            lastY = placed
        }
        result
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF11161A)),
    ) {
        val boxHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        Image(
            bitmap = imageBitmap,
            contentDescription = "Handwritten Java code photo",
            contentScale = ContentScale.Fit,
            modifier = Modifier.matchParentSize(),
        )

        if (showPenMarks && spacedAnnotations.isNotEmpty()) {
            spacedAnnotations.forEach { (ann, yPct) ->
                val yPx = ((yPct / 100f) * boxHeightPx).roundToInt()
                val bandColor = when (ann.type.lowercase()) {
                    "correct" -> Color(0xFF15803D)
                    "bug" -> Color(0xFFDC2626)
                    else -> Color(0xFFD97706)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(0, yPx) },
                ) {
                    // Subtle highlight band across the handwritten line
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .background(bandColor.copy(alpha = 0.22f)),
                    )
                    // Teacher red/amber/green margin pill on the right edge
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = bandColor,
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 6.dp),
                    ) {
                        val icon = when (ann.type.lowercase()) {
                            "correct" -> "✓"
                            "bug" -> "✕"
                            else -> "!"
                        }
                        Text(
                            text = "$icon ${ann.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}
