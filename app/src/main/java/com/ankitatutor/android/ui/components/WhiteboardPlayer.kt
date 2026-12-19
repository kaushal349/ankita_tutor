package com.ankitatutor.android.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ankitatutor.android.data.model.AnimationFrame
import com.ankitatutor.android.data.model.AnimationSpec
import com.ankitatutor.android.ui.theme.TutorTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

private fun frameSpeechText(frame: AnimationFrame): String =
    if (frame.note.isNotBlank()) "${frame.caption}. ${frame.note}" else frame.caption

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhiteboardPlayer(
    spec: AnimationSpec,
    chalkMode: Boolean,
    narrateEnabled: Boolean,
    prepActive: Boolean,
    prepDone: Int,
    prepTotal: Int,
    onToggleChalk: () -> Unit,
    onToggleNarrate: () -> Unit,
    onPrepareLesson: (List<String>) -> Unit,
    onSpeak: (String, (() -> Unit)?) -> Unit,
    onStopSpeaking: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val frames = spec.frames
    if (frames.isEmpty()) return

    var frameIndex by remember(spec) { mutableIntStateOf(0) }
    var playing by remember(spec) { mutableStateOf(false) }

    val safeIndex = frameIndex.coerceIn(0, frames.lastIndex)
    val frame = frames[safeIndex]

    DisposableEffect(spec) {
        onDispose { onStopSpeaking() }
    }

    LaunchedEffect(playing, safeIndex, narrateEnabled, spec) {
        if (!playing) return@LaunchedEffect
        val caption = frameSpeechText(frame)
        if (narrateEnabled) {
            val doneSignal = CompletableDeferred<Unit>()
            onSpeak(caption) { doneSignal.complete(Unit) }
            withTimeoutOrNull(45_000L) { doneSignal.await() }
            if (playing) {
                delay(450)
                if (safeIndex < frames.lastIndex) {
                    frameIndex = safeIndex + 1
                } else {
                    playing = false
                }
            }
        } else {
            delay(3200)
            if (playing) {
                if (safeIndex < frames.lastIndex) {
                    frameIndex = safeIndex + 1
                } else {
                    playing = false
                }
            }
        }
    }

    val isAppDark = TutorTheme.colors.isDark
    val boardBg = if (chalkMode) Color(0xFF142822) else Color(0xFFFFFCF5)
    val boardBorder = if (chalkMode) Color(0xFF2B5246) else Color(0xFFD5D2C7)
    val boardChipBg = if (chalkMode) Color(0xFF213E35) else Color(0xFFEDF4F0)
    val boardInk = if (chalkMode) Color(0xFFF3F8F5) else Color(0xFF1A2226)
    val boardMuted = if (chalkMode) Color(0xFFA6C4BA) else Color(0xFF59656B)
    val accent = when {
        chalkMode -> Color(0xFF4ADEB8)
        isAppDark -> Color(0xFF0C5B4C)
        else -> MaterialTheme.colorScheme.primary
    }
    val gold = if (chalkMode) Color(0xFFFACC15) else Color(0xFFD97706)
    val prepareInk = if (chalkMode) Color(0xFFFACC15) else Color(0xFF593D00)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = boardBg,
        border = BorderStroke(1.5.dp, boardBorder),
        shadowElevation = 2.dp,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Board Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LIVE WHITEBOARD · ${safeIndex + 1}/${frames.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = spec.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = boardInk,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = boardChipBg,
                        modifier = Modifier.clickable { onToggleChalk() },
                    ) {
                        Text(
                            text = if (chalkMode) "☀ Board" else "🖍 Chalk",
                            style = MaterialTheme.typography.labelMedium,
                            color = boardInk,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (narrateEnabled) accent.copy(alpha = 0.16f) else boardChipBg,
                        modifier = Modifier.clickable { onToggleNarrate() },
                    ) {
                        Text(
                            text = if (narrateEnabled) "🔊 ON" else "🔇 OFF",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (narrateEnabled) accent else boardMuted,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Subtle dot-grid stage + animated nodes
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (chalkMode) Color(0xFF0E1F1A) else Color(0xFFF7F4EC))
                    .border(1.dp, boardBorder.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val step = 22.dp.toPx()
                    val dotColor = if (chalkMode) Color(0x22FFFFFF) else Color(0x181A2226)
                    var x = step
                    while (x < size.width) {
                        var y = step
                        while (y < size.height) {
                            drawCircle(color = dotColor, radius = 1.4f, center = Offset(x, y))
                            y += step
                        }
                        x += step
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    WhiteboardItemsStage(
                        frame = frame,
                        kind = spec.kind,
                        chalkMode = chalkMode,
                        accent = accent,
                        gold = gold,
                        boardInk = boardInk,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Teacher spoken caption box
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (chalkMode) Color(0xFF1D362E) else Color.White,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = frame.caption,
                        style = MaterialTheme.typography.bodyLarge,
                        color = boardInk,
                    )
                    if (frame.note.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Note: ${frame.note}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accent,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Scrubbable chapter dots
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                frames.forEachIndexed { idx, _ ->
                    val active = idx == safeIndex
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) accent else boardBorder.copy(alpha = 0.4f),
                        modifier = Modifier
                            .height(28.dp)
                            .clickable {
                                playing = false
                                onStopSpeaking()
                                frameIndex = idx
                                if (narrateEnabled) onSpeak(frameSpeechText(frames[idx]), null)
                            },
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 10.dp),
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) (if (chalkMode) Color(0xFF06211A) else Color.White) else boardMuted,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Playback controls + Prepare Lesson pre-cache
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        if (playing) {
                            playing = false
                            onStopSpeaking()
                        } else {
                            if (safeIndex >= frames.lastIndex) frameIndex = 0
                            playing = true
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = if (chalkMode) Color(0xFF06211A) else Color.White,
                    ),
                ) {
                    Text(if (playing) "⏸ Pause" else "▶ Play Board", style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = {
                        playing = false
                        onStopSpeaking()
                        val prev = (safeIndex - 1).coerceAtLeast(0)
                        frameIndex = prev
                        if (narrateEnabled) onSpeak(frameSpeechText(frames[prev]), null)
                    },
                    enabled = safeIndex > 0,
                    border = BorderStroke(1.dp, boardBorder),
                ) {
                    Text("◀ Prev", color = boardInk, style = MaterialTheme.typography.labelMedium)
                }

                OutlinedButton(
                    onClick = {
                        playing = false
                        onStopSpeaking()
                        val next = (safeIndex + 1).coerceAtMost(frames.lastIndex)
                        frameIndex = next
                        if (narrateEnabled) onSpeak(frameSpeechText(frames[next]), null)
                    },
                    enabled = safeIndex < frames.lastIndex,
                    border = BorderStroke(1.dp, boardBorder),
                ) {
                    Text("Next ▶", color = boardInk, style = MaterialTheme.typography.labelMedium)
                }

                OutlinedButton(
                    onClick = {
                        val slides = frames.map { f -> frameSpeechText(f) }
                        onPrepareLesson(slides)
                    },
                    border = BorderStroke(1.dp, gold),
                ) {
                    Text(
                        text = if (prepActive) "⏹ Caching $prepDone/$prepTotal" else "⚡ Prepare",
                        color = prepareInk,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WhiteboardItemsStage(
    frame: AnimationFrame,
    kind: String,
    chalkMode: Boolean,
    accent: Color,
    gold: Color,
    boardInk: Color,
) {
    val pointers = remember(frame.pointers) { frame.pointerMap() }
    val isVertical = kind.equals("stack", ignoreCase = true) || kind.equals("list", ignoreCase = true)
    val showArrows = kind.equals("flow", ignoreCase = true) ||
        kind.equals("pipeline", ignoreCase = true) ||
        kind.equals("queue", ignoreCase = true)

    if (isVertical) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            frame.items.forEachIndexed { idx, label ->
                WhiteboardNodeChip(
                    label = label,
                    pointer = pointers[idx],
                    isHighlighted = idx in frame.highlighted,
                    isDone = idx in frame.done,
                    isDimmed = idx in frame.dimmed,
                    chalkMode = chalkMode,
                    accent = accent,
                    gold = gold,
                    boardInk = boardInk,
                    fullWidth = true,
                )
            }
        }
    } else {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            frame.items.forEachIndexed { idx, label ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WhiteboardNodeChip(
                        label = label,
                        pointer = pointers[idx],
                        isHighlighted = idx in frame.highlighted,
                        isDone = idx in frame.done,
                        isDimmed = idx in frame.dimmed,
                        chalkMode = chalkMode,
                        accent = accent,
                        gold = gold,
                        boardInk = boardInk,
                        fullWidth = false,
                    )
                    if (showArrows && idx < frame.items.lastIndex) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "→",
                            color = accent,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WhiteboardNodeChip(
    label: String,
    pointer: String?,
    isHighlighted: Boolean,
    isDone: Boolean,
    isDimmed: Boolean,
    chalkMode: Boolean,
    accent: Color,
    gold: Color,
    boardInk: Color,
    fullWidth: Boolean,
) {
    val scale by animateFloatAsState(
        targetValue = if (isHighlighted) 1.05f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "nodeScale",
    )
    val bgTarget = when {
        isHighlighted -> if (chalkMode) Color(0xFF3E3310) else Color(0xFFFEF3C7)
        isDone -> if (chalkMode) Color(0xFF123D31) else Color(0xFFDCFCE7)
        isDimmed -> if (chalkMode) Color(0xFF15221E) else Color(0xFFECEAE2)
        else -> if (chalkMode) Color(0xFF1A312A) else Color.White
    }
    val borderTarget = when {
        isHighlighted -> gold
        isDone -> accent
        else -> if (chalkMode) Color(0xFF355C4F) else Color(0xFFD5D2C7)
    }
    val bgColor by animateColorAsState(targetValue = bgTarget, label = "nodeBg")
    val borderColor by animateColorAsState(targetValue = borderTarget, label = "nodeBorder")

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = if (fullWidth) Modifier.fillMaxWidth() else Modifier,
    ) {
        if (!pointer.isNullOrBlank()) {
            Text(
                text = "↓ $pointer",
                style = MaterialTheme.typography.labelSmall,
                color = if (isHighlighted) gold else accent,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(2.dp))
        }
        Surface(
            modifier = (if (fullWidth) Modifier.fillMaxWidth() else Modifier)
                .scale(scale),
            shape = RoundedCornerShape(12.dp),
            color = bgColor,
            border = BorderStroke(if (isHighlighted || isDone) 2.dp else 1.dp, borderColor),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = if (label.length <= 16) FontFamily.Monospace else FontFamily.SansSerif,
                    fontWeight = if (isHighlighted || isDone) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (isDimmed) boardInk.copy(alpha = 0.45f) else boardInk,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            )
        }
    }
}
