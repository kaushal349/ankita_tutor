package com.ankitatutor.android.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ankitatutor.android.domain.AdaptiveEngine
import com.ankitatutor.android.domain.InterviewTimerPresets
import com.ankitatutor.android.ui.components.AnnotatedPaperPhoto
import com.ankitatutor.android.ui.theme.TutorTheme
import com.ankitatutor.android.ui.viewmodel.PracticeSubTab
import com.ankitatutor.android.ui.viewmodel.PrepBoardUiState
import com.ankitatutor.android.ui.viewmodel.PrepBoardViewModel

@Composable
fun PracticeScreen(
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
    onLaunchCamera: () -> Unit,
    onLaunchGallery: () -> Unit,
    onRequestMic: (target: String, onText: (String) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        // Sub-tab switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val subs = listOf(
                PracticeSubTab.SCAN to "📷 Paper Scan",
                PracticeSubTab.VOICE to "🎙 Voice & Timers",
                PracticeSubTab.FLASH to "🃏 Flashcards",
                PracticeSubTab.QUIZ to "⚡ Quiz",
                PracticeSubTab.BANK to "📚 Q-Bank",
                PracticeSubTab.PLAYBOOKS to "🗺 Playbooks",
            )
            subs.forEach { (sub, label) ->
                val sel = ui.practiceSub == sub
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (sel) MaterialTheme.colorScheme.primary else TutorTheme.colors.hairline),
                    modifier = Modifier.clickable { vm.selectPracticeSub(sub) },
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    )
                }
            }
        }

        when (ui.practiceSub) {
            PracticeSubTab.SCAN -> PaperScanTab(ui, vm, onLaunchCamera, onLaunchGallery, onRequestMic)
            PracticeSubTab.VOICE -> VoiceTimersTab(ui, vm, onRequestMic)
            PracticeSubTab.FLASH -> FlashcardsTab(ui, vm)
            PracticeSubTab.QUIZ -> QuizTab(ui, vm)
            PracticeSubTab.BANK -> QuestionBankTab(ui, vm)
            PracticeSubTab.PLAYBOOKS -> PlaybooksTab(ui)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaperScanTab(
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
    onLaunchCamera: () -> Unit,
    onLaunchGallery: () -> Unit,
    onRequestMic: (target: String, onText: (String) -> Unit) -> Unit,
) {
    val scan = ui.paperScan
    val stmt = ui.curriculum.dsaStatements[scan.question]
    val guide = remember(scan.question, ui.curriculum) { AdaptiveEngine.guideFor(ui.curriculum, scan.question) }
    var pickerOpen by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("1. SELECT DSA PROBLEM", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { pickerOpen = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("${scan.question} ▾", style = MaterialTheme.typography.titleSmall)
                        }
                        DropdownMenu(
                            expanded = pickerOpen,
                            onDismissRequest = { pickerOpen = false },
                            modifier = Modifier.heightIn(max = 360.dp),
                        ) {
                            ui.allDsaQuestions.forEach { q ->
                                DropdownMenuItem(
                                    text = { Text(q, style = MaterialTheme.typography.bodyMedium) },
                                    onClick = {
                                        vm.setPaperQuestion(q)
                                        pickerOpen = false
                                    },
                                )
                            }
                        }
                    }

                    // Full Problem Statement, Example & Constraints
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = TutorTheme.colors.surface2,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stmt?.statement
                                    ?: "Solve \"${scan.question}\" in Java using ${guide.pattern}. Write your solution clearly on paper along with Time & Space Complexity.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            if (stmt != null && stmt.example.isNotBlank()) {
                                Text(
                                    text = "Example: ${stmt.example}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                )
                            }
                            if (stmt != null && stmt.constraints.isNotBlank()) {
                                Text(
                                    text = "Constraints: ${stmt.constraints}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TutorTheme.colors.muted,
                                )
                            }
                            Text(
                                text = "Target: ${guide.pattern} · ${guide.complexity}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }

        // Step 2: Capture Notebook Photo (Real Android Camera & Gallery only)
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("2. SNAP YOUR HANDWRITTEN JAVA SOLUTION", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Write your Java code + Time & Space complexity on pen & paper, then snap a clear photo for Red-Pen Line-by-Line Review.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TutorTheme.colors.muted,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(onClick = onLaunchCamera) { Text("📷 Take Photo") }
                        OutlinedButton(onClick = onLaunchGallery) { Text("🖼 Upload Gallery") }
                    }

                    scan.bitmap?.let { bmp ->
                        AnnotatedPaperPhoto(
                            bitmap = bmp,
                            annotations = scan.result?.annotations.orEmpty(),
                            showPenMarks = scan.showPenMarks,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { vm.gradePaperPhoto() },
                                enabled = !scan.busy,
                            ) {
                                Text(if (scan.busy) "Grading with Gemini Vision..." else "✨ Grade Paper Code")
                            }
                            if (scan.result != null) {
                                OutlinedButton(onClick = { vm.togglePaperMarks() }) {
                                    Text(if (scan.showPenMarks) "Hide Pen Marks" else "Show Pen Marks")
                                }
                            }
                        }
                    }

                    if (scan.busy) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator()
                            Text("Scanning handwritten Java & checking Time/Space Big-O...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    if (scan.error.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = TutorTheme.colors.roseContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = scan.error,
                                color = TutorTheme.colors.rose,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }
            }
        }

        // Step 3: Graded Result + Missing Time/Space Complexity Voice Check + Follow-Up
        scan.result?.let { rev ->
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("RED-PEN TEACHER FEEDBACK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = "${rev.score}/100 · ${rev.verdict.uppercase()}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }

                        Text(rev.spokenFeedback, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "Code Complexity -> Time: ${rev.timeComplexity} · Space: ${rev.spaceComplexity}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { vm.speak(rev.spokenFeedback) }) { Text("🔊 Replay Voice") }
                            OutlinedButton(onClick = { vm.stopSpeaking() }) { Text("⏹ Stop") }
                        }

                        // Line-level annotations breakdown
                        if (rev.annotations.isNotEmpty()) {
                            HorizontalDivider()
                            Text("Line-by-Line Corrections", style = MaterialTheme.typography.titleSmall)
                            rev.annotations.forEach { ann ->
                                val color = when (ann.type.lowercase()) {
                                    "correct" -> MaterialTheme.colorScheme.primary
                                    "bug" -> TutorTheme.colors.rose
                                    else -> TutorTheme.colors.goldInk
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = TutorTheme.colors.surface2,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("${ann.type.uppercase()}: ${ann.label}", style = MaterialTheme.typography.labelLarge, color = color)
                                        if (ann.fix.isNotBlank()) {
                                            Text(
                                                text = "Fix: ${ann.fix}",
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Missing Time or Space Complexity Voice Follow-Up!
                        if (!rev.timeComplexityWritten || !rev.spaceComplexityWritten) {
                            HorizontalDivider()
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = TutorTheme.colors.goldContainer,
                                border = BorderStroke(1.dp, TutorTheme.colors.gold),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val missingLabel = when {
                                        !rev.timeComplexityWritten && !rev.spaceComplexityWritten -> "TIME & SPACE COMPLEXITY MISSING ON PAPER"
                                        !rev.timeComplexityWritten -> "TIME COMPLEXITY MISSING ON PAPER"
                                        else -> "SPACE COMPLEXITY MISSING ON PAPER"
                                    }
                                    Text(missingLabel, style = MaterialTheme.typography.labelSmall, color = TutorTheme.colors.goldInk)
                                    Text(rev.complexityPrompt, style = MaterialTheme.typography.bodyMedium, color = TutorTheme.colors.goldInk)
                                    OutlinedTextField(
                                        value = scan.complexityAnswer,
                                        onValueChange = { vm.updateComplexityAnswer(it) },
                                        label = { Text("Speak or type e.g. Time O(n), Space O(n)") },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                onRequestMic("paper_complexity") { spoken ->
                                                    vm.updateComplexityAnswer(spoken)
                                                }
                                            },
                                        ) {
                                            Text(if (ui.isListening && ui.listeningTarget == "paper_complexity") "⏹ Listening..." else "🎙 Speak Big-O")
                                        }
                                        Button(
                                            onClick = { vm.submitSpokenComplexity() },
                                            enabled = !scan.complexityBusy && !scan.complexityVerified && scan.complexityAnswer.isNotBlank(),
                                        ) {
                                            Text(
                                                when {
                                                    scan.complexityVerified -> "✓ Verified"
                                                    scan.complexityBusy -> "Checking..."
                                                    else -> "Check Complexity"
                                                },
                                            )
                                        }
                                    }
                                    if (scan.complexityFeedback.isNotBlank()) {
                                        Text(
                                            text = (if (scan.complexityVerified) "✓ " else "Note: ") + scan.complexityFeedback,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TutorTheme.colors.goldInk,
                                        )
                                    }
                                }
                            }
                        }

                        // Save SRS Verdict
                        HorizontalDivider()
                        Text("Log Result to SRS Queue", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { vm.markDsaQuestion(scan.question, "alone") }) { Text("✓ Solved Alone") }
                            OutlinedButton(onClick = { vm.markDsaQuestion(scan.question, "hint") }) { Text("Needed Hint") }
                            OutlinedButton(onClick = { vm.markDsaQuestion(scan.question, "failed") }) { Text("Redo (+3d)") }
                        }

                        // Follow-up voice/text doubt on this scan
                        OutlinedTextField(
                            value = scan.followupDraft,
                            onValueChange = { vm.updatePaperFollowupDraft(it) },
                            label = { Text("Ask teacher a follow-up on this review...") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    onRequestMic("paper_followup") { spoken ->
                                        vm.updatePaperFollowupDraft(spoken)
                                    }
                                },
                            ) {
                                Text(if (ui.isListening && ui.listeningTarget == "paper_followup") "⏹ Listening..." else "🎙 Speak")
                            }
                            Button(
                                onClick = { vm.askPaperFollowup() },
                                enabled = !scan.followupBusy && scan.followupDraft.isNotBlank(),
                            ) {
                                Text(if (scan.followupBusy) "Replying..." else "Ask Teacher")
                            }
                        }
                        if (scan.followupReply.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = TutorTheme.colors.surface2,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(scan.followupReply, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceTimersTab(
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
    onRequestMic: (target: String, onText: (String) -> Unit) -> Unit,
) {
    val preset = InterviewTimerPresets.all.firstOrNull { it.id == ui.timerPresetId } ?: InterviewTimerPresets.pitch90
    val phaseInfo = InterviewTimerPresets.activePhaseForElapsed(preset, ui.timerElapsed)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InterviewTimerPresets.all.forEach { p ->
                    val sel = p.id == preset.id
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (sel) MaterialTheme.colorScheme.primary else TutorTheme.colors.hairline),
                        modifier = Modifier.clickable { vm.selectTimerPreset(p.id) },
                    ) {
                        Text(
                            text = p.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(preset.title, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = InterviewTimerPresets.formatMmSs(phaseInfo.totalRemainingSeconds),
                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 44.sp, fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    LinearProgressIndicator(
                        progress = { ui.timerElapsed.toFloat() / preset.totalSeconds.coerceAtLeast(1) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "NOW: ${phaseInfo.phase.name} (${InterviewTimerPresets.formatMmSs(phaseInfo.phaseRemainingSeconds)} left)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = phaseInfo.phase.cue,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { vm.toggleTimer() }) {
                            Text(if (ui.timerRunning) "⏸ Pause" else "▶ Start Timer")
                        }
                        OutlinedButton(onClick = { vm.resetTimer() }) { Text("↺ Reset") }
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("SPEAK ALOUD PRACTICE (ON-DEVICE MIC)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(
                        value = ui.voiceTranscript,
                        onValueChange = { vm.updateVoiceTranscript(it) },
                        label = { Text("Your live spoken transcript appears here...") },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                onRequestMic("voice_timer") { spoken -> vm.updateVoiceTranscript(spoken) }
                            },
                        ) {
                            Text(if (ui.isListening && ui.listeningTarget == "voice_timer") "⏹ Stop Mic" else "🎙 Start Speaking")
                        }
                        OutlinedButton(onClick = { vm.updateVoiceTranscript("") }) { Text("Clear") }
                    }
                }
            }
        }
    }
}

@Composable
private fun FlashcardsTab(
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
) {
    val cats = remember(ui.curriculum.flashcards) {
        listOf("All", "Due") + ui.curriculum.flashcards.map { it.category }.distinct()
    }
    val curId = ui.flashOrder.getOrNull(ui.flashIndex)
    val card = ui.curriculum.flashcards.firstOrNull { it.id == curId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            cats.forEach { cat ->
                val sel = ui.flashCategory == cat
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (sel) MaterialTheme.colorScheme.primary else TutorTheme.colors.hairline),
                    modifier = Modifier.clickable { vm.selectFlashCategory(cat) },
                ) {
                    Text(
                        text = cat,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }

        if (card == null) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("All caught up in \"${ui.flashCategory}\"!", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { vm.selectFlashCategory("All") }) { Text("Review All Cards") }
                }
            }
        } else {
            Text(
                text = "Card ${ui.flashIndex + 1} / ${ui.flashOrder.size} · ${card.category}",
                style = MaterialTheme.typography.labelMedium,
                color = TutorTheme.colors.muted,
            )
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clickable { vm.flipFlashcard() },
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(22.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = if (ui.flashFlipped) "ANSWER" else "QUESTION (TAP TO FLIP)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = if (ui.flashFlipped) card.answer else card.question,
                        style = if (ui.flashFlipped) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.headlineSmall,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = { vm.rateFlashcard(false) }, modifier = Modifier.weight(1f)) {
                    Text("Still Learning (+1d)")
                }
                Button(onClick = { vm.rateFlashcard(true) }, modifier = Modifier.weight(1f)) {
                    Text("✓ Knew It")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onClick = { vm.stepFlashcard(-1) }) { Text("◀ Prev") }
                TextButton(onClick = { vm.speak(if (ui.flashFlipped) card.answer else card.question) }) { Text("🔊 Read") }
                TextButton(onClick = { vm.shuffleFlashcards() }) { Text("🔀 Shuffle") }
                TextButton(onClick = { vm.stepFlashcard(1) }) { Text("Next ▶") }
            }
        }
    }
}

@Composable
private fun QuizTab(
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
) {
    val qz = ui.quiz
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (qz == null) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Rapid-Fire Interview Quiz", style = MaterialTheme.typography.headlineSmall)
                        Text("10 randomized Java, Spring, MySQL, DSA, and System Design questions. Best score: ${ui.progress.quizBest}/10.", style = MaterialTheme.typography.bodyLarge)
                        Button(onClick = { vm.startQuiz() }) { Text("⚡ Start 10-Question Quiz") }
                    }
                }
            }
        } else if (qz.at >= qz.order.size) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Quiz Complete!", style = MaterialTheme.typography.headlineSmall)
                        Text("Score: ${qz.score} / ${qz.order.size}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        Text("Best: ${ui.progress.quizBest} / ${qz.order.size}", style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = { vm.startQuiz() }) { Text("Play Again") }
                    }
                }
            }
        } else {
            val q = ui.curriculum.quiz.getOrNull(qz.order[qz.at])
            if (q != null) {
                item {
                    Text("Question ${qz.at + 1} / ${qz.order.size} · Score ${qz.score}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(8.dp))
                    Text(q.question, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    q.options.forEachIndexed { idx, opt ->
                        val picked = qz.picked
                        val bg = when {
                            picked == -1 -> MaterialTheme.colorScheme.surface
                            idx == q.correctIndex -> Color(0xFFDCFCE7)
                            idx == picked -> Color(0xFFFEE2E2)
                            else -> MaterialTheme.colorScheme.surface
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = bg,
                            border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable(enabled = picked == -1) { vm.answerQuiz(idx) },
                        ) {
                            Text(
                                text = opt,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (picked != -1 && (idx == q.correctIndex || idx == picked)) Color(0xFF1A2226) else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
                    if (qz.picked != -1) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = TutorTheme.colors.surface2,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(q.explanation, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = { vm.nextQuizQuestion() }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (qz.at == qz.order.lastIndex) "See Results" else "Next Question →")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuestionBankTab(
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
) {
    val q = ui.bankQuery.trim().lowercase()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            OutlinedTextField(
                value = ui.bankQuery,
                onValueChange = { vm.updateBankQuery(it) },
                label = { Text("Filter interview questions...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        items(ui.curriculum.questionBank, key = { it.id }) { cat ->
            val matched = if (q.isBlank()) cat.questions else cat.questions.filter {
                it.text.lowercase().contains(q) || cat.category.lowercase().contains(q)
            }
            if (matched.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(cat.category, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        matched.forEach { item ->
                            val checked = ui.progress.bank[item.key] == true
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { vm.toggleBankQuestion(item.key) },
                            ) {
                                Checkbox(checked = checked, onCheckedChange = { vm.toggleBankQuestion(item.key) })
                                Text(item.text, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaybooksTab(ui: PrepBoardUiState) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Big-O Cheat Sheet
        if (ui.curriculum.bigOCheatSheet.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Big-O Constraint Cheat Sheet", style = MaterialTheme.typography.titleLarge)
                        ui.curriculum.bigOCheatSheet.forEach { row ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(row.constraint, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), modifier = Modifier.weight(0.9f))
                                Text(row.complexity, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(0.9f))
                                Text(row.pattern, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1.4f))
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }

        // System Design 6-Step Framework
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("45-Min System Design Playbook", style = MaterialTheme.typography.titleLarge)
                    ui.curriculum.designFramework.forEach { s ->
                        Text("${s.step} (${s.minutes}m)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        Text(s.detail, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        // DSA Patterns Reference
        item {
            Text("DSA Pattern Signals", style = MaterialTheme.typography.titleLarge)
        }
        items(ui.curriculum.patterns) { pat ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(pat.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text("Signal: ${pat.signal}", style = MaterialTheme.typography.bodyMedium)
                    Text("Template: ${pat.template}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                    Text("Must Redo: ${pat.mustRedo}", style = MaterialTheme.typography.bodySmall, color = TutorTheme.colors.muted)
                }
            }
        }
    }
}
