package com.ankitatutor.android.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ankitatutor.android.data.model.AnimationFrame
import com.ankitatutor.android.data.model.AnimationSpec
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// Visible whiteboard text is ALWAYS 100% clean English (never typed in Hindi script!)
fun frameDisplayCaption(frame: AnimationFrame, hinglish: Boolean): String = frame.caption

fun frameDisplayNote(frame: AnimationFrame, hinglish: Boolean): String = frame.note

// Spoken audio uses natural Indian-teacher Hindi/Hinglish when Voice: IN is ON, or clean English otherwise
fun frameSpeechText(frame: AnimationFrame, hinglish: Boolean): String {
    if (hinglish && frame.speechHi.isNotBlank()) return frame.speechHi
    return if (frame.note.isNotBlank()) "${frame.caption}. ${frame.note}" else frame.caption
}

/**
 * Studio-grade Interactive Drawing Whiteboard Player.
 * Features progressive `PathMeasure` marker-stroke drawing, live marker/chalk pen cursor,
 * animated curved arrows + traveling data packets, true Tree & bottom-up Stack renderers,
 * DB cylinder primitives, hand-drawn highlight loops, Hindi/Hinglish subtitles, and
 * 1-tap Movie Landscape Fullscreen mode.
 */
@Composable
fun WhiteboardPlayer(
    spec: AnimationSpec,
    hinglish: Boolean,
    chalkMode: Boolean,
    narrateEnabled: Boolean,
    speechRate: Float,
    prepActive: Boolean,
    prepDone: Int,
    prepTotal: Int,
    isFullscreen: Boolean = false,
    externalPaused: Boolean = false,
    autoPlayOnStart: Boolean = false,
    initialFrameIndex: Int = 0,
    onFrameChange: (Int) -> Unit = {},
    doubtBusy: Boolean = false,
    doubtReply: String = "",
    onAskDoubt: ((slideCaption: String, slideItems: List<String>, question: String) -> Unit)? = null,
    onClearDoubt: () -> Unit = {},
    onRequestDoubtMic: (((String) -> Unit) -> Unit)? = null,
    onToggleChalk: () -> Unit,
    onToggleNarrate: () -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onPrepareLesson: (List<String>) -> Unit,
    onSpeak: (String, (() -> Unit)?) -> Unit,
    onStopSpeaking: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val frames = spec.frames
    if (frames.isEmpty()) return

    var frameIndex by remember(spec) { mutableIntStateOf(initialFrameIndex.coerceIn(0, frames.lastIndex)) }
    var playing by remember(spec) { mutableStateOf(autoPlayOnStart && !externalPaused) }
    var doubtOpen by remember(spec) { mutableStateOf(false) }
    var doubtDraft by remember(spec) { mutableStateOf("") }
    var wasPlayingBeforeDoubt by remember(spec) { mutableStateOf(false) }
    val safeIndex = frameIndex.coerceIn(0, frames.lastIndex)
    val frame = frames[safeIndex]

    // When Fullscreen Cinema opens over this portrait player, immediately pause portrait playback so
    // the two players NEVER collide on speechSeq/MediaPlayer! When Fullscreen closes, sync slide index.
    LaunchedEffect(externalPaused) {
        if (externalPaused) {
            playing = false
        } else {
            frameIndex = initialFrameIndex.coerceIn(0, frames.lastIndex)
        }
    }

    LaunchedEffect(safeIndex, externalPaused) {
        if (!externalPaused) {
            onFrameChange(safeIndex)
        }
    }

    // Progressive marker-drawing stroke animation (0f -> 1f on every slide change!)
    val drawProgress = remember(spec, safeIndex) { Animatable(0f) }
    LaunchedEffect(spec, safeIndex) {
        drawProgress.snapTo(0f)
        drawProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1050, easing = LinearEasing),
        )
    }

    // Continuous subtle pulse for packet dots gliding along arrows
    val infinite = rememberInfiniteTransition(label = "packetPulse")
    val packetT by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "packetT",
    )

    val hostView = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(hostView, playing) {
        val prev = hostView.keepScreenOn
        if (playing) hostView.keepScreenOn = true
        onDispose { hostView.keepScreenOn = prev }
    }

    DisposableEffect(spec) {
        onDispose { onStopSpeaking() }
    }

    LaunchedEffect(playing, externalPaused, safeIndex, narrateEnabled, hinglish, spec) {
        if (!playing || externalPaused) return@LaunchedEffect
        val speech = frameSpeechText(frame, hinglish)
        if (narrateEnabled) {
            val doneSignal = CompletableDeferred<Unit>()
            onSpeak(speech) { doneSignal.complete(Unit) }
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

    // Self-contained high-contrast studio palettes (immune to dark/light app theme clashes)
    val boardBg = if (chalkMode) Color(0xFF0E1F1B) else Color(0xFFFCFBF7)
    val boardSurface = if (chalkMode) Color(0xFF152C26) else Color(0xFFF3F1E9)
    val boardBorder = if (chalkMode) Color(0xFF285046) else Color(0xFFDCD8CC)
    val boardInk = if (chalkMode) Color(0xFFF2F7F5) else Color(0xFF172126)
    val boardMuted = if (chalkMode) Color(0xFF98B9AE) else Color(0xFF5B6970)
    val accent = if (chalkMode) Color(0xFF34D399) else Color(0xFF0C5B4C)
    val highlightCol = if (chalkMode) Color(0xFFFACC15) else Color(0xFFD97706)
    val dangerCol = if (chalkMode) Color(0xFFFB7185) else Color(0xFFDC2626)

    val captionText = remember(frame.caption, hinglish) {
        cleanMath(frameDisplayCaption(frame, hinglish)).replace("->", "→")
    }
    val noteText = remember(frame.note, hinglish) {
        cleanMath(frameDisplayNote(frame, hinglish)).replace("->", "→")
    }
    val hPad = if (isFullscreen) 18.dp else 12.dp

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = if (isFullscreen) RoundedCornerShape(18.dp) else RoundedCornerShape(20.dp),
        color = boardBg,
        border = BorderStroke(1.2.dp, boardBorder),
        shadowElevation = if (isFullscreen) 6.dp else 3.dp,
    ) {
        Column(
            modifier = if (isFullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
        ) {
            // Ultra-slim Studio Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(boardSurface.copy(alpha = 0.85f))
                    .padding(horizontal = hPad, vertical = if (isFullscreen) 8.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accent.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = "${safeIndex + 1}/${frames.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                    Text(
                        text = spec.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = boardInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    // Prepare Lesson (offline pre-cache) pill
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (prepActive) highlightCol.copy(alpha = 0.22f) else accent.copy(alpha = 0.12f),
                        modifier = Modifier.clickable {
                            val slides = frames.map { f -> frameSpeechText(f, hinglish) }
                            onPrepareLesson(slides)
                        },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        ) {
                            Icon(
                                imageVector = AppIcons.Bolt,
                                contentDescription = "Prepare lesson offline",
                                tint = if (prepActive) highlightCol else accent,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (prepActive) "$prepDone/$prepTotal" else "Prepare",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (prepActive) highlightCol else accent,
                            )
                        }
                    }

                    IconButton(onClick = onToggleChalk, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = AppIcons.Chalkboard,
                            contentDescription = "Toggle chalkboard",
                            tint = boardInk,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(onClick = onToggleNarrate, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = if (narrateEnabled) AppIcons.VolumeUp else AppIcons.VolumeOff,
                            contentDescription = "Toggle voice narration",
                            tint = if (narrateEnabled) accent else boardMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(onClick = onToggleFullscreen, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = if (isFullscreen) AppIcons.FullscreenExit else AppIcons.Fullscreen,
                            contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen movie mode",
                            tint = boardInk,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }

            // MAIN DRAWING WHITEBOARD CANVAS (occupies maximum screen space!)
            var dragAccum = 0f
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isFullscreen) Modifier.weight(1f)
                        else Modifier.heightIn(min = 270.dp, max = 360.dp),
                    )
                    .pointerInput(spec, safeIndex) {
                        detectHorizontalDragGestures(
                            onDragStart = { dragAccum = 0f },
                            onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                            onDragEnd = {
                                if (dragAccum < -70f && safeIndex < frames.lastIndex) {
                                    playing = false
                                    onStopSpeaking()
                                    frameIndex = safeIndex + 1
                                    if (narrateEnabled) onSpeak(frameSpeechText(frames[safeIndex + 1], hinglish), null)
                                } else if (dragAccum > 70f && safeIndex > 0) {
                                    playing = false
                                    onStopSpeaking()
                                    frameIndex = safeIndex - 1
                                    if (narrateEnabled) onSpeak(frameSpeechText(frames[safeIndex - 1], hinglish), null)
                                }
                            },
                        )
                    },
            ) {
                // Live Progressive Hand-Drawn Sketch Canvas
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = if (isFullscreen) 16.dp else 4.dp,
                            end = if (isFullscreen) 16.dp else 4.dp,
                            bottom = if (isFullscreen) 82.dp else 64.dp,
                        ),
                ) {
                    drawDotGrid(chalkMode)
                    drawSketchDiagram(
                        frame = frame,
                        kind = spec.kind,
                        progress = drawProgress.value,
                        packetT = packetT,
                        chalkMode = chalkMode,
                        ink = boardInk,
                        muted = boardMuted,
                        accent = accent,
                        highlightCol = highlightCol,
                        dangerCol = dangerCol,
                        boardBg = boardBg,
                    )
                }

                // YouTube-Style Translucent Subtitle Overlay pinned at bottom of canvas
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    if (chalkMode) Color(0xE80A1714) else Color(0xF0F6F3EA),
                                ),
                            ),
                        )
                        .padding(horizontal = if (isFullscreen) 20.dp else 14.dp, vertical = 10.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = captionText,
                            style = if (isFullscreen) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = boardInk,
                            maxLines = if (isFullscreen) 3 else 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (noteText.isNotBlank()) {
                            Text(
                                text = noteText,
                                style = MaterialTheme.typography.labelMedium,
                                color = accent,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Live Interactive "Ask Doubt" Pause Dialog (full-window + imePadding so Landscape Fullscreen stays spacious!)
                if (doubtOpen && onAskDoubt != null) {
                    val closeDoubt: () -> Unit = {
                        doubtOpen = false
                        onStopSpeaking()
                        if (wasPlayingBeforeDoubt) playing = true
                    }
                    Dialog(
                        onDismissRequest = closeDoubt,
                        properties = DialogProperties(
                            usePlatformDefaultWidth = false,
                            decorFitsSystemWindows = false,
                        ),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0x99000000))
                                .imePadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (chalkMode) Color(0xFA0B1C18) else Color(0xFAFFFFFF),
                                border = BorderStroke(1.5.dp, accent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 210.dp, max = 520.dp),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(AppIcons.AiSpark, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                                            Text(
                                                text = "Class Paused · Doubt on Slide ${safeIndex + 1}/${frames.size}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = accent,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Button(onClick = closeDoubt) {
                                            Icon(AppIcons.Play, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Resume")
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        OutlinedTextField(
                                            value = doubtDraft,
                                            onValueChange = { doubtDraft = it },
                                            placeholder = { Text("Ask why, edge case, or precondition...") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (onRequestDoubtMic != null) {
                                            OutlinedButton(
                                                onClick = {
                                                    onStopSpeaking()
                                                    onRequestDoubtMic { spoken ->
                                                        doubtDraft = spoken
                                                    }
                                                },
                                            ) {
                                                Icon(AppIcons.Mic, contentDescription = "Speak doubt", modifier = Modifier.size(16.dp))
                                            }
                                        }
                                        Button(
                                            onClick = {
                                                val q = doubtDraft.trim()
                                                if (q.isNotBlank()) onAskDoubt(captionText, frame.items, q)
                                            },
                                            enabled = !doubtBusy && doubtDraft.isNotBlank(),
                                        ) {
                                            if (doubtBusy) {
                                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                            } else {
                                                Text("Ask")
                                            }
                                        }
                                    }

                                    if (doubtBusy) {
                                        Text(
                                            text = "Mentor is explaining your doubt for this exact step...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = boardMuted,
                                        )
                                    } else if (doubtReply.isNotBlank()) {
                                        RichFormattedText(
                                            raw = doubtReply,
                                            textColor = boardInk,
                                        )
                                        TextButton(onClick = {
                                            doubtDraft = ""
                                            onClearDoubt()
                                        }) {
                                            Text("Ask Another Question", color = accent)
                                        }
                                    } else {
                                        Text(
                                            text = "Slide context: $captionText",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = boardMuted,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Sleek Single-Row YouTube Transport & Scrubber Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(boardSurface)
                    .padding(horizontal = hPad, vertical = if (isFullscreen) 10.dp else 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Segmented chapter scrubber bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    frames.forEachIndexed { idx, _ ->
                        val active = idx == safeIndex
                        val passed = idx < safeIndex
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(if (active) 6.dp else 4.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    when {
                                        active -> accent
                                        passed -> accent.copy(alpha = 0.45f)
                                        else -> boardBorder
                                    },
                                )
                                .clickable(enabled = !doubtOpen) {
                                    playing = false
                                    onStopSpeaking()
                                    frameIndex = idx
                                    if (narrateEnabled) onSpeak(frameSpeechText(frames[idx], hinglish), null)
                                },
                        )
                    }
                }

                // Single-row compact cinema controls (never wraps!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = accent,
                            modifier = Modifier
                                .size(38.dp)
                                .clickable(enabled = !doubtOpen) {
                                    if (playing) {
                                        playing = false
                                        onStopSpeaking()
                                    } else {
                                        if (safeIndex >= frames.lastIndex) frameIndex = 0
                                        playing = true
                                    }
                                },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (playing) AppIcons.Pause else AppIcons.Play,
                                    contentDescription = if (playing) "Pause" else "Play",
                                    tint = if (chalkMode) Color(0xFF06211A) else Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                playing = false
                                onStopSpeaking()
                                val prev = (safeIndex - 1).coerceAtLeast(0)
                                frameIndex = prev
                                if (narrateEnabled) onSpeak(frameSpeechText(frames[prev], hinglish), null)
                            },
                            enabled = !doubtOpen && safeIndex > 0,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = AppIcons.SkipPrev,
                                contentDescription = "Previous slide",
                                tint = if (!doubtOpen && safeIndex > 0) boardInk else boardMuted.copy(alpha = 0.4f),
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        IconButton(
                            onClick = {
                                playing = false
                                onStopSpeaking()
                                val next = (safeIndex + 1).coerceAtMost(frames.lastIndex)
                                frameIndex = next
                                if (narrateEnabled) onSpeak(frameSpeechText(frames[next], hinglish), null)
                            },
                            enabled = !doubtOpen && safeIndex < frames.lastIndex,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = AppIcons.SkipNext,
                                contentDescription = "Next slide",
                                tint = if (!doubtOpen && safeIndex < frames.lastIndex) boardInk else boardMuted.copy(alpha = 0.4f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        // Live "Ask Doubt" button — pauses the course immediately until student resumes!
                        if (onAskDoubt != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (doubtOpen) accent else boardBg,
                                border = BorderStroke(1.dp, accent),
                                modifier = Modifier.clickable {
                                    if (!doubtOpen) {
                                        wasPlayingBeforeDoubt = playing
                                        playing = false
                                        onStopSpeaking()
                                        doubtOpen = true
                                    } else {
                                        doubtOpen = false
                                        onStopSpeaking()
                                        if (wasPlayingBeforeDoubt) playing = true
                                    }
                                },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                ) {
                                    Icon(
                                        imageVector = AppIcons.AiSpark,
                                        contentDescription = "Ask a doubt",
                                        tint = if (doubtOpen) (if (chalkMode) Color(0xFF06211A) else Color.White) else accent,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = if (doubtOpen) "Resume" else "Ask",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (doubtOpen) (if (chalkMode) Color(0xFF06211A) else Color.White) else accent,
                                    )
                                }
                            }
                        }

                        // Speed control pill (0.85x / 1.0x / 1.15x / 1.3x)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = boardBg,
                            border = BorderStroke(1.dp, boardBorder),
                            modifier = Modifier.clickable { onCycleSpeed() },
                        ) {
                            Text(
                                text = "${String.format("%.2f", speechRate).trimEnd('0').trimEnd('.')}x",
                                style = MaterialTheme.typography.labelSmall,
                                color = boardInk,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }

                        // Movie Fullscreen CTA chip
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = boardBg,
                            border = BorderStroke(1.dp, boardBorder),
                            modifier = Modifier.clickable { onToggleFullscreen() },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            ) {
                                Icon(
                                    imageVector = if (isFullscreen) AppIcons.FullscreenExit else AppIcons.Fullscreen,
                                    contentDescription = "Fullscreen",
                                    tint = boardInk,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = if (isFullscreen) "Exit" else "Cinema",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = boardInk,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawDotGrid(chalkMode: Boolean) {
    val step = 22.dp.toPx()
    val dotColor = if (chalkMode) Color(0x1CFFFFFF) else Color(0x18172126)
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

private fun DrawScope.drawProgressivePath(
    path: Path,
    progress: Float,
    color: Color,
    strokeWidth: Float,
    showPenTip: Boolean = false,
    penTipColor: Color = color,
) {
    val p = progress.coerceIn(0f, 1f)
    if (p <= 0f) return
    val measure = PathMeasure()
    measure.setPath(path, false)
    val totalLen = measure.length
    if (totalLen <= 0f) return
    val seg = Path()
    measure.getSegment(0f, totalLen * p, seg, true)
    drawPath(
        path = seg,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    if (showPenTip && p in 0.03f..0.97f) {
        val tip = measure.getPosition(totalLen * p)
        // Angled teacher marker/chalk nib cursor
        drawCircle(color = penTipColor.copy(alpha = 0.25f), radius = strokeWidth * 3.2f, center = tip)
        drawCircle(color = penTipColor, radius = strokeWidth * 1.4f, center = tip)
        drawLine(
            color = penTipColor,
            start = tip,
            end = Offset(tip.x + 14.dp.toPx(), tip.y - 18.dp.toPx()),
            strokeWidth = strokeWidth * 1.5f,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawSketchDiagram(
    frame: AnimationFrame,
    kind: String,
    progress: Float,
    packetT: Float,
    chalkMode: Boolean,
    ink: Color,
    muted: Color,
    accent: Color,
    highlightCol: Color,
    dangerCol: Color,
    boardBg: Color,
) {
    val items = frame.items
    if (items.isEmpty()) return
    val pointers = frame.pointerMap()
    val padX = 18.dp.toPx()
    val padTop = 30.dp.toPx()
    val usableW = (size.width - padX * 2f).coerceAtLeast(100f)
    val usableH = (size.height - padTop - 16.dp.toPx()).coerceAtLeast(80f)

    // Compute node rects based on layout kind (tree, stack bottom-up, flow/queue, row/array)
    val rects = mutableListOf<Rect>()
    val edges = mutableListOf<Pair<Int, Int>>()

    when (kind.lowercase()) {
        "tree" -> {
            // Hierarchical binary/B-tree: index 0 = root top, rest = children row(s) below!
            val nodeW = min(112.dp.toPx(), usableW / min(items.size.coerceAtLeast(2), 4) - 8.dp.toPx())
            val nodeH = 42.dp.toPx()
            val rootRect = Rect(
                left = size.width / 2f - nodeW / 2f,
                top = padTop,
                right = size.width / 2f + nodeW / 2f,
                bottom = padTop + nodeH,
            )
            rects.add(rootRect)
            val children = items.size - 1
            if (children > 0) {
                val childY = (padTop + nodeH + usableH * 0.34f).coerceAtMost(size.height - nodeH - 12.dp.toPx())
                val gap = usableW / children
                for (i in 1 until items.size) {
                    val cx = padX + gap * (i - 1 + 0.5f)
                    val w = min(nodeW, gap - 8.dp.toPx()).coerceAtLeast(52.dp.toPx())
                    rects.add(Rect(cx - w / 2f, childY, cx + w / 2f, childY + nodeH))
                    edges.add(0 to i)
                }
            }
        }
        "graph" -> {
            // Grokking-style weighted network graph (nodes on clean ellipse/diamond; single node centered!)
            val cx = size.width / 2f
            val cy = padTop + usableH / 2f
            val nodeW = min(92.dp.toPx(), usableW / 3.4f).coerceAtLeast(56.dp.toPx())
            val nodeH = 40.dp.toPx()
            if (items.size == 1) {
                rects.add(Rect(cx - nodeW / 2f, cy - nodeH / 2f, cx + nodeW / 2f, cy + nodeH / 2f))
            } else {
                val maxRx = (usableW * 0.38f).coerceAtLeast(1f)
                val rx = ((usableW - nodeW) / 2f).coerceIn(min(48.dp.toPx(), maxRx), maxRx)
                val maxRy = (usableH * 0.38f).coerceAtLeast(1f)
                val ry = ((usableH - nodeH) / 2f).coerceIn(min(32.dp.toPx(), maxRy), maxRy)
                for (i in items.indices) {
                    val angle = PI + (2.0 * PI * i / items.size)
                    val x = cx + (rx * cos(angle)).toFloat()
                    val y = cy + (ry * sin(angle)).toFloat()
                    rects.add(Rect(x - nodeW / 2f, y - nodeH / 2f, x + nodeW / 2f, y + nodeH / 2f))
                }
                for (i in 0 until items.lastIndex) {
                    edges.add(i to (i + 1))
                    if (i + 2 < items.size) edges.add(i to (i + 2))
                }
            }
        }
        "grid" -> {
            // Grokking-style 2D DP / Knapsack / Comparison table (clean 2x2 for 4 items, zero horizontal clip!)
            val cols = when {
                items.size == 4 -> 2
                items.size <= 3 -> items.size.coerceAtLeast(1)
                else -> (items.size + 1) / 2
            }
            val rows = (items.size + cols - 1) / cols
            val gap = 10.dp.toPx()
            val maxCellW = ((usableW - gap * (cols - 1)) / cols).coerceAtLeast(44.dp.toPx())
            val cellW = maxCellW.coerceAtMost(132.dp.toPx())
            val cellH = min(52.dp.toPx(), (usableH - gap * (rows - 1)) / rows).coerceAtLeast(34.dp.toPx())
            val gridW = cols * cellW + (cols - 1) * gap
            val gridH = rows * cellH + (rows - 1) * gap
            val startX = (size.width - gridW) / 2f
            val startY = padTop + ((usableH - gridH) / 2f).coerceAtLeast(0f)
            for (i in items.indices) {
                val r = i / cols
                val c = i % cols
                val l = startX + c * (cellW + gap)
                val t = startY + r * (cellH + gap)
                rects.add(Rect(l, t, l + cellW, t + cellH))
            }
        }
        "stack" -> {
            // TRUE bottom-up Stack bucket! Scales smoothly for up to 6 items without top clipping.
            val bucketW = min(220.dp.toPx(), usableW * 0.68f)
            val left = size.width / 2f - bucketW / 2f
            val stackGap = 5.dp.toPx()
            val itemH = ((usableH - stackGap * (items.size - 1).coerceAtLeast(0) - 8.dp.toPx()) / items.size.coerceAtLeast(1))
                .coerceIn(18.dp.toPx(), 40.dp.toPx())
            val bottomY = padTop + usableH - 4.dp.toPx()

            // Draw open-top U-shaped stack walls progressively
            val wallPath = Path().apply {
                moveTo(left - 8.dp.toPx(), padTop)
                lineTo(left - 8.dp.toPx(), bottomY + 6.dp.toPx())
                lineTo(left + bucketW + 8.dp.toPx(), bottomY + 6.dp.toPx())
                lineTo(left + bucketW + 8.dp.toPx(), padTop)
            }
            drawProgressivePath(wallPath, (progress * 2.2f).coerceAtMost(1f), muted.copy(alpha = 0.65f), 2.5.dp.toPx())

            for (i in items.indices) {
                val yBottom = bottomY - i * (itemH + stackGap)
                rects.add(Rect(left, yBottom - itemH, left + bucketW, yBottom))
            }
        }
        else -> {
            // Flow / Pipeline / Queue / Array Row — clean 1 or 2 balanced rows with real curved arrows!
            val isFlow = kind.equals("flow", ignoreCase = true) ||
                kind.equals("pipeline", ignoreCase = true) ||
                kind.equals("queue", ignoreCase = true)
            val maxPerRow = when {
                size.width > 520.dp.toPx() -> min(items.size, 5)
                items.size <= 4 -> items.size
                else -> (items.size + 1) / 2
            }.coerceAtLeast(1)
            val rows = (items.size + maxPerRow - 1) / maxPerRow
            val rowSpacing = if (rows > 1) min(usableH / rows, 88.dp.toPx()) else usableH
            val startY = padTop + ((usableH - rowSpacing * rows) / 2f).coerceAtLeast(0f)

            for (i in items.indices) {
                val r = i / maxPerRow
                val c = i % maxPerRow
                val countInRow = if (r == rows - 1) items.size - r * maxPerRow else maxPerRow
                val arrowGap = if (isFlow) 24.dp.toPx() else 8.dp.toPx()
                val cellW = ((usableW - arrowGap * (countInRow - 1)) / countInRow).coerceIn(50.dp.toPx(), 132.dp.toPx())
                val cellH = min(50.dp.toPx(), rowSpacing - 18.dp.toPx()).coerceAtLeast(36.dp.toPx())
                val rowTotalW = countInRow * cellW + (countInRow - 1) * arrowGap
                val rowStartX = (size.width - rowTotalW) / 2f
                val left = rowStartX + c * (cellW + arrowGap)
                val top = startY + r * rowSpacing + (rowSpacing - cellH) / 2f
                rects.add(Rect(left, top, left + cellW, top + cellH))
                if (isFlow && i > 0) {
                    edges.add((i - 1) to i)
                }
            }
        }
    }

    // 1. Draw progressive curved arrows / tree branches + animated data packet
    edges.forEachIndexed { eIdx, (fromIdx, toIdx) ->
        val a = rects.getOrNull(fromIdx) ?: return@forEachIndexed
        val b = rects.getOrNull(toIdx) ?: return@forEachIndexed
        val segStart = (eIdx.toFloat() / edges.size.coerceAtLeast(1)) * 0.55f + 0.15f
        val localP = ((progress - segStart) / 0.35f).coerceIn(0f, 1f)
        val sameRow = kotlin.math.abs(a.center.y - b.center.y) < 12.dp.toPx()
        val arrowPath = Path()
        val endPt: Offset
        val ctrlPt: Offset
        if (kind.equals("graph", ignoreCase = true)) {
            // Connect box boundaries cleanly along the center-to-center ray (never cuts through nodes!)
            val dx = b.center.x - a.center.x
            val dy = b.center.y - a.center.y
            val dist = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
            val ux = dx / dist
            val uy = dy / dist
            fun exitPt(r: Rect, dirX: Float, dirY: Float): Offset {
                val hw = r.width / 2f + 2.dp.toPx()
                val hh = r.height / 2f + 2.dp.toPx()
                val tx = if (kotlin.math.abs(dirX) > 1e-4f) hw / kotlin.math.abs(dirX) else Float.MAX_VALUE
                val ty = if (kotlin.math.abs(dirY) > 1e-4f) hh / kotlin.math.abs(dirY) else Float.MAX_VALUE
                val t = min(tx, ty)
                return Offset(r.center.x + dirX * t, r.center.y + dirY * t)
            }
            val start = exitPt(a, ux, uy)
            endPt = exitPt(b, -ux, -uy)
            val midX = (start.x + endPt.x) / 2f
            val midY = (start.y + endPt.y) / 2f
            // Subtle outward arc perpendicular to the edge
            ctrlPt = Offset(midX - uy * 10.dp.toPx(), midY + ux * 10.dp.toPx())
            arrowPath.moveTo(start.x, start.y)
            arrowPath.quadraticTo(ctrlPt.x, ctrlPt.y, endPt.x, endPt.y)
        } else if (kind.equals("tree", ignoreCase = true)) {
            val start = Offset(a.center.x, a.bottom)
            endPt = Offset(b.center.x, b.top)
            ctrlPt = Offset((start.x + endPt.x) / 2f, (start.y + endPt.y) / 2f)
            arrowPath.moveTo(start.x, start.y)
            arrowPath.lineTo(endPt.x, endPt.y)
        } else if (sameRow && b.center.x >= a.center.x) {
            val start = Offset(a.right + 2.dp.toPx(), a.center.y)
            endPt = Offset(b.left - 3.dp.toPx(), b.center.y)
            ctrlPt = Offset((start.x + endPt.x) / 2f, start.y - 6.dp.toPx())
            arrowPath.moveTo(start.x, start.y)
            arrowPath.quadraticTo(ctrlPt.x, ctrlPt.y, endPt.x, endPt.y)
        } else {
            // Smooth S-curve wrap arrow connecting end of row 1 to start of row 2
            val start = Offset(a.center.x, a.bottom + 2.dp.toPx())
            endPt = Offset(b.center.x, b.top - 4.dp.toPx())
            ctrlPt = Offset((start.x + endPt.x) / 2f, (start.y + endPt.y) / 2f)
            arrowPath.moveTo(start.x, start.y)
            arrowPath.cubicTo(
                start.x, (start.y + endPt.y) / 2f,
                endPt.x, (start.y + endPt.y) / 2f,
                endPt.x, endPt.y,
            )
        }
        drawProgressivePath(arrowPath, localP, accent, 2.2.dp.toPx())
        if (localP >= 0.95f) {
            // Arrowhead
            val angle = atan2((endPt.y - ctrlPt.y).toDouble(), (endPt.x - ctrlPt.x).toDouble())
            val headLen = 7.dp.toPx()
            val p1 = Offset(
                endPt.x - (headLen * cos(angle - PI / 6)).toFloat(),
                endPt.y - (headLen * sin(angle - PI / 6)).toFloat(),
            )
            val p2 = Offset(
                endPt.x - (headLen * cos(angle + PI / 6)).toFloat(),
                endPt.y - (headLen * sin(angle + PI / 6)).toFloat(),
            )
            drawLine(accent, p1, endPt, strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)
            drawLine(accent, p2, endPt, strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)

            // Animated glowing data packet traveling along edge
            val pm = PathMeasure().apply { setPath(arrowPath, false) }
            if (pm.length > 0f) {
                val dotPos = pm.getPosition(pm.length * ((packetT + eIdx * 0.25f) % 1f))
                drawCircle(color = highlightCol, radius = 3.8.dp.toPx(), center = dotPos)
            }
        }
    }

    // 2. Sliding Window Bracket spanning highlighted contiguous range in "row" mode
    if (kind.equals("row", ignoreCase = true) && frame.highlighted.size >= 2) {
        val minHi = frame.highlighted.min()
        val maxHi = frame.highlighted.max()
        val firstR = rects.getOrNull(minHi)
        val lastR = rects.getOrNull(maxHi)
        if (firstR != null && lastR != null && kotlin.math.abs(firstR.top - lastR.top) < 10.dp.toPx()) {
            val pad = 5.dp.toPx()
            val bracketPath = Path().apply {
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = firstR.left - pad,
                        top = firstR.top - pad,
                        right = lastR.right + pad,
                        bottom = lastR.bottom + pad,
                        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                    ),
                )
            }
            drawProgressivePath(bracketPath, ((progress - 0.55f) / 0.4f).coerceIn(0f, 1f), highlightCol, 2.5.dp.toPx())
        }
    }

    // 3. Draw each node progressively with hand-sketched outlines, DB cylinder primitive, highlight halo & marker pen tip
    val textPaint = Paint().apply {
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    val pointerPaint = Paint().apply {
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
        textSize = 11.sp.toPx()
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }

    items.forEachIndexed { idx, label ->
        val rect = rects.getOrNull(idx) ?: return@forEachIndexed
        val isHi = idx in frame.highlighted
        val isDone = idx in frame.done
        val isDim = idx in frame.dimmed
        val isDb = Regex("mysql|db|sql|redis|cache|store|outbox|table", RegexOption.IGNORE_CASE).containsMatchIn(label)

        val nodeStart = (idx.toFloat() / items.size.coerceAtLeast(1)) * 0.62f
        val localP = ((progress - nodeStart) / 0.36f).coerceIn(0f, 1f)
        val fillCol = when {
            isHi -> if (chalkMode) Color(0xFF3A3010) else Color(0xFFFEF3C7)
            isDone -> if (chalkMode) Color(0xFF103A2E) else Color(0xFFDCFCE7)
            isDim -> if (chalkMode) Color(0xFF13201C) else Color(0xFFEBE8DE)
            else -> if (chalkMode) Color(0xFF19322B) else Color.White
        }
        val strokeCol = when {
            isHi -> highlightCol
            isDone -> accent
            isDim -> muted.copy(alpha = 0.45f)
            else -> ink.copy(alpha = 0.72f)
        }

        // Soft fill fades in as marker draws outline
        if (localP > 0.15f) {
            drawRoundRect(
                color = fillCol.copy(alpha = ((localP - 0.15f) / 0.6f).coerceIn(0f, 1f)),
                topLeft = Offset(rect.left, rect.top),
                size = Size(rect.width, rect.height),
                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
            )
        }

        // Hand-sketched outline path (DB cylinder vs sketch box)
        val outlinePath = Path()
        if (isDb) {
            val lidH = 9.dp.toPx()
            outlinePath.addOval(Rect(rect.left, rect.top, rect.right, rect.top + lidH))
            outlinePath.moveTo(rect.left, rect.top + lidH / 2f)
            outlinePath.lineTo(rect.left, rect.bottom - lidH / 2f)
            outlinePath.quadraticTo(rect.center.x, rect.bottom + lidH * 0.45f, rect.right, rect.bottom - lidH / 2f)
            outlinePath.lineTo(rect.right, rect.top + lidH / 2f)
        } else {
            val r = 10.dp.toPx()
            outlinePath.addRoundRect(
                androidx.compose.ui.geometry.RoundRect(rect, CornerRadius(r, r)),
            )
        }
        val isActivePenNode = localP in 0.04f..0.96f
        drawProgressivePath(
            path = outlinePath,
            progress = localP,
            color = strokeCol,
            strokeWidth = if (isHi || isDone) 2.8.dp.toPx() else 1.8.dp.toPx(),
            showPenTip = isActivePenNode,
            penTipColor = if (isHi) highlightCol else accent,
        )

        // Hand-drawn teacher marker halo circle on highlighted node!
        if (isHi && progress > 0.65f) {
            val haloP = ((progress - 0.65f) / 0.35f).coerceIn(0f, 1f)
            val haloPath = Path().apply {
                addOval(
                    Rect(
                        rect.left - 4.dp.toPx(),
                        rect.top - 4.dp.toPx(),
                        rect.right + 4.dp.toPx(),
                        rect.bottom + 4.dp.toPx(),
                    ),
                )
            }
            drawProgressivePath(
                path = haloPath,
                progress = haloP,
                color = highlightCol,
                strokeWidth = 2.4.dp.toPx(),
                showPenTip = haloP < 0.95f,
                penTipColor = highlightCol,
            )
        }

        // Animated red marker X strike on dimmed/rejected item
        if (isDim && progress > 0.7f) {
            val xP = ((progress - 0.7f) / 0.3f).coerceIn(0f, 1f)
            val xPath = Path().apply {
                moveTo(rect.left + 8.dp.toPx(), rect.top + 8.dp.toPx())
                lineTo(rect.right - 8.dp.toPx(), rect.bottom - 8.dp.toPx())
                moveTo(rect.right - 8.dp.toPx(), rect.top + 8.dp.toPx())
                lineTo(rect.left + 8.dp.toPx(), rect.bottom - 8.dp.toPx())
            }
            drawProgressivePath(xPath, xP, dangerCol.copy(alpha = 0.75f), 2.2.dp.toPx())
        }

        // Crisp centered label inside node (auto-fit font size so text NEVER overflows box!)
        if (localP > 0.35f) {
            val maxTxtW = rect.width - 10.dp.toPx()
            var fontPx = 13.5.sp.toPx()
            textPaint.textSize = fontPx
            while (textPaint.measureText(label) > maxTxtW && fontPx > 9.5.sp.toPx()) {
                fontPx -= 1f
                textPaint.textSize = fontPx
            }
            val displayLabel = if (textPaint.measureText(label) > maxTxtW) {
                var cut = label
                while (cut.length > 3 && textPaint.measureText("$cut…") > maxTxtW) cut = cut.dropLast(1)
                "$cut…"
            } else {
                label
            }
            textPaint.color = (if (isDim) ink.copy(alpha = 0.45f) else ink).toArgb()
            val textY = rect.center.y - (textPaint.descent() + textPaint.ascent()) / 2f
            drawContext.canvas.nativeCanvas.drawText(displayLabel, rect.center.x, textY, textPaint)
        }

        // Gliding pointer label above node (e.g. "L", "R", "i", "top")
        val ptr = pointers[idx]
        if (!ptr.isNullOrBlank() && progress > 0.45f) {
            val ptrColor = if (isHi) highlightCol else accent
            pointerPaint.color = ptrColor.toArgb()
            val labelY = (rect.top - 12.dp.toPx()).coerceAtLeast(13.dp.toPx())
            drawContext.canvas.nativeCanvas.drawText(ptr, rect.center.x, labelY, pointerPaint)
            drawLine(
                color = ptrColor,
                start = Offset(rect.center.x, labelY + 3.dp.toPx()),
                end = Offset(rect.center.x, rect.top - 2.dp.toPx()),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        // Index ticks below array items in "row" mode
        if (kind.equals("row", ignoreCase = true) && items.size <= 7 && localP > 0.5f) {
            pointerPaint.color = muted.toArgb()
            drawContext.canvas.nativeCanvas.drawText(
                "$idx",
                rect.center.x,
                rect.bottom + 13.dp.toPx(),
                pointerPaint,
            )
        }
    }
}
