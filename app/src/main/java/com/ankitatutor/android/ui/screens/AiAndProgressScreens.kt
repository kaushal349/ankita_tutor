package com.ankitatutor.android.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.ankitatutor.android.domain.AdaptiveEngine
import com.ankitatutor.android.ui.components.AppIcons
import com.ankitatutor.android.ui.components.CompetencyRadarCard
import com.ankitatutor.android.ui.components.RichFormattedText
import com.ankitatutor.android.ui.theme.AppThemeId
import com.ankitatutor.android.ui.theme.TutorTheme
import com.ankitatutor.android.ui.viewmodel.PrepBoardUiState
import com.ankitatutor.android.ui.viewmodel.PrepBoardViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiTutorScreen(
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
    onRequestMic: (target: String, onText: (String) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        // Clean Top Action Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Interactive AI Mentor", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = if (ui.keyConfig.hasAnyKey) "Ask any DSA, Java, or System Design topic — adapts to your graph" else "Add a free Gemini or Groq key to chat",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ui.keyConfig.hasAnyKey) MaterialTheme.colorScheme.primary else TutorTheme.colors.muted,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { vm.toggleKeySettings(true) }) {
                    Icon(AppIcons.Key, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Keys")
                }
                TextButton(onClick = { vm.clearChatHistory() }) { Text("Clear") }
            }
        }

        val chatListState = rememberLazyListState()
        LaunchedEffect(ui.progress.chatHistory.size, ui.chatBusy) {
            val total = ui.progress.chatHistory.size
            if (total > 0) chatListState.animateScrollToItem(total - 1)
        }

        LazyColumn(
            state = chatListState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (ui.progress.chatHistory.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Explore Any Topic Step-by-Step", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Ask about any concept even if it differs from today's schedule. Your mentor will explain with examples, test your understanding, and update your Intelligence Graph.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TutorTheme.colors.muted,
                            )
                            val starters = if (ui.progress.hinglish) {
                                listOf(
                                    "Sliding Window bilkul basic se example ke saath samjhao",
                                    "HashMap internals aur collision handling par mera knowledge test lo",
                                    "Dynamic Programming (Climbing Stairs) step-by-step padhao",
                                    "Payment Idempotency aur retries real-world example se samjhao",
                                )
                            } else {
                                listOf(
                                    "Teach me Sliding Window from scratch with an example and quiz me",
                                    "Test my understanding of Java HashMap & ConcurrentHashMap",
                                    "Walk me through Dynamic Programming using Climbing Stairs",
                                    "Explain Payment Idempotency & webhook retries step by step",
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                starters.forEach { prompt ->
                                    OutlinedButton(onClick = { vm.sendChatPrompt(prompt) }) {
                                        Text(prompt, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            items(ui.progress.chatHistory) { msg ->
                val isUser = msg.role == "user"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = if (isUser) null else BorderStroke(1.dp, TutorTheme.colors.hairline),
                        modifier = Modifier.fillMaxWidth(0.92f),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (!isUser && msg.provider.isNotBlank()) {
                                Text(
                                    text = "MENTOR · ${msg.provider.uppercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (isUser) {
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                // Native Markdown + LaTeX math symbol & Java code renderer!
                                RichFormattedText(
                                    raw = msg.text,
                                    textColor = MaterialTheme.colorScheme.onSurface,
                                    baseStyle = MaterialTheme.typography.bodyLarge,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { vm.speak(msg.text) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                        Icon(AppIcons.VolumeUp, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Listen")
                                    }
                                    TextButton(onClick = { vm.stopSpeaking() }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                        Text("Stop")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (ui.chatBusy) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        Text("Mentor is preparing step-by-step reply...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (ui.chatError.isNotBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = TutorTheme.colors.roseContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(ui.chatError, color = TutorTheme.colors.rose, style = MaterialTheme.typography.bodyMedium)
                            if (!ui.keyConfig.hasAnyKey) {
                                Button(onClick = { vm.toggleKeySettings(true) }) { Text("Set Up Free Gemini Key") }
                            }
                        }
                    }
                }
            }
        }

        // Composer bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, TutorTheme.colors.hairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        onRequestMic("ai_chat") { spoken -> vm.updateChatDraft(spoken) }
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = if (ui.isListening && ui.listeningTarget == "ai_chat") AppIcons.Pause else AppIcons.Mic,
                        contentDescription = "Voice input",
                        modifier = Modifier.size(18.dp),
                    )
                }
                OutlinedTextField(
                    value = ui.chatDraft,
                    onValueChange = { vm.updateChatDraft(it) },
                    placeholder = { Text("Ask any DSA, Java, or Design topic...") },
                    modifier = Modifier.weight(1f),
                    maxLines = 3,
                )
                Button(
                    onClick = { vm.sendChatPrompt() },
                    enabled = !ui.chatBusy && ui.chatDraft.isNotBlank(),
                ) {
                    Text("Send")
                }
            }
        }
    }
}

@Composable
fun ApiKeySettingsDialog(
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
) {
    var geminiKey by remember(ui.keyConfig.geminiKey) { mutableStateOf(ui.keyConfig.geminiKey) }
    var groqKey by remember(ui.keyConfig.groqKey) { mutableStateOf(ui.keyConfig.groqKey) }
    var githubToken by remember(ui.keyConfig.githubToken) { mutableStateOf(ui.keyConfig.githubToken) }
    var geminiModel by remember(ui.keyConfig.geminiModel) { mutableStateOf(ui.keyConfig.geminiModel) }
    var groqModel by remember(ui.keyConfig.groqModel) { mutableStateOf(ui.keyConfig.groqModel) }

    AlertDialog(
        onDismissRequest = { vm.toggleKeySettings(false) },
        title = { Text("Free AI API Keys") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Get a free Gemini key at aistudio.google.com/apikey. Keys are stored encrypted on your device and never exported.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TutorTheme.colors.muted,
                )
                OutlinedTextField(
                    value = geminiKey,
                    onValueChange = { geminiKey = it },
                    label = { Text("Gemini API Key (Vision + Voice + Chat)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = groqKey,
                    onValueChange = { groqKey = it },
                    label = { Text("Groq API Key (Fast Fallback)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = githubToken,
                    onValueChange = { githubToken = it },
                    label = { Text("GitHub Token (Optional: 1-tap Feedback Upload)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = geminiModel,
                    onValueChange = { geminiModel = it },
                    label = { Text("Gemini Model") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = groqModel,
                    onValueChange = { groqModel = it },
                    label = { Text("Groq Model") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { vm.saveApiKeys(geminiKey, groqKey, geminiModel, groqModel, githubToken) }) {
                Text("Save Keys")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = { vm.clearApiKeys() }) { Text("Clear", color = TutorTheme.colors.rose) }
                TextButton(onClick = { vm.toggleKeySettings(false) }) { Text("Close") }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProgressScreen(
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onLinkDriveNew: () -> Unit,
    onLinkDriveExisting: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val doneDays = ui.progress.done.values.count { it }
    val streak = remember(ui.progress.visits) { AdaptiveEngine.calculateStreakDays(ui.progress.visits) }
    val understood = remember(ui.curriculum, ui.progress) { AdaptiveEngine.understoodTopics(ui.curriculum, ui.progress).size }
    var pendingResetTarget by remember { mutableStateOf<String?>(null) }
    var sliderHour by remember(ui.progress.reminderHour) { mutableFloatStateOf(ui.progress.reminderHour.toFloat()) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Google Account Sign-In + Automatic Google Drive Sync Card!
        item {
            val sync = ui.cloudSync
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (sync.hasDriveLink) MaterialTheme.colorScheme.primary else TutorTheme.colors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(38.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (sync.isSignedIn) AppIcons.CloudSync else AppIcons.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (sync.isSignedIn) sync.signedInEmail else "Sign in with Google",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = when {
                                    sync.hasDriveLink && sync.lastSyncedIso.isNotBlank() -> "Google Drive Auto-Sync active · ${sync.lastSyncedIso.take(16).replace("T", " ")}"
                                    sync.hasDriveLink -> "Google Drive sync file linked"
                                    else -> "Sync all study progress & Intelligence Graph to Google Drive"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TutorTheme.colors.muted,
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (!sync.isSignedIn) {
                            Button(onClick = onGoogleSignIn) {
                                Icon(AppIcons.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sign in with Google")
                            }
                        } else {
                            OutlinedButton(onClick = { vm.signOutGoogle() }) { Text("Switch / Sign Out") }
                        }

                        if (!sync.hasDriveLink) {
                            Button(onClick = onLinkDriveNew) {
                                Icon(AppIcons.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Link New Drive Sync File")
                            }
                            OutlinedButton(onClick = onLinkDriveExisting) {
                                Text("Connect Existing Drive File")
                            }
                        } else {
                            Button(
                                onClick = { vm.syncWithGoogleDriveNow() },
                                enabled = !ui.cloudSyncBusy,
                            ) {
                                Icon(AppIcons.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (ui.cloudSyncBusy) "Syncing..." else "Sync Drive Now")
                            }
                            TextButton(onClick = { vm.unlinkGoogleDrive() }) {
                                Text("Disconnect Drive", color = TutorTheme.colors.rose)
                            }
                        }
                    }
                }
            }
        }

        // KPI Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatPill("Days", "$doneDays/56", Modifier.weight(1f))
                StatPill("Streak", "${streak}d", Modifier.weight(1f))
                StatPill("Courses", "$understood/${ui.curriculum.topics.size}", Modifier.weight(1f))
                StatPill("Quiz", "${ui.progress.quizBest}/10", Modifier.weight(1f))
            }
        }

        // 6-Axis Competency Radar
        item {
            CompetencyRadarCard(graph = ui.progress.competencyGraph)
        }

        // 7 Material 3 Themes Swatch Picker (clean color dots — zero emojis!)
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("APPEARANCE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppThemeId.entries.forEach { t ->
                            val sel = ui.appTheme == t
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (sel) MaterialTheme.colorScheme.primaryContainer else TutorTheme.colors.surface2,
                                border = BorderStroke(
                                    if (sel) 2.dp else 1.dp,
                                    if (sel) MaterialTheme.colorScheme.primary else TutorTheme.colors.hairline,
                                ),
                                modifier = Modifier.clickable { vm.setTheme(t) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(t.swatchPrimary),
                                    )
                                    Text(t.label, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Study Reminders & Offline Voice Cache
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("REMINDERS & OFFLINE AUDIO CACHE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Daily Study Reminder", style = MaterialTheme.typography.titleSmall)
                            Text("Scheduled at ${sliderHour.roundToInt()}:00", style = MaterialTheme.typography.bodySmall, color = TutorTheme.colors.muted)
                        }
                        Switch(
                            checked = ui.progress.reminderEnabled,
                            onCheckedChange = { vm.setReminderConfig(it, sliderHour.roundToInt()) },
                        )
                    }
                    if (ui.progress.reminderEnabled) {
                        Slider(
                            value = sliderHour,
                            onValueChange = { sliderHour = it },
                            onValueChangeFinished = { vm.setReminderConfig(true, sliderHour.roundToInt()) },
                            valueRange = 6f..22f,
                            steps = 15,
                        )
                    }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Offline Cached Voice Clips: ${ui.ttsCacheCount}", style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { vm.clearTtsCache() }) { Text("Clear Cache") }
                    }
                }
            }
        }

        // Voice-to-AI-Refined GitHub Feedback Card!
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("VOICE FEEDBACK -> GITHUB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Speak any bug, UX suggestion, or topic request in Hinglish or English — AI refines it into structured points and uploads it under the `feedback` section on GitHub.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TutorTheme.colors.muted,
                    )
                    Button(onClick = { vm.toggleFeedbackSheet(true) }) {
                        Icon(AppIcons.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Speak & Submit Feedback")
                    }
                }
            }
        }

        // Per-Section Reset Progress Controls + Manual JSON Export/Import!
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("BACKUP & SECTION RESETS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(onClick = onExportJson) {
                            Icon(AppIcons.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Export JSON")
                        }
                        OutlinedButton(onClick = onImportJson) {
                            Icon(AppIcons.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Import JSON")
                        }
                    }

                    HorizontalDivider()
                    Text("Reset Individual Sections", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val resets = listOf(
                            "topics" to "Reset Courses",
                            "dsa" to "Reset DSA Goals",
                            "days" to "Reset 56-Day Plan",
                            "flash" to "Reset Flashcards",
                            "quiz" to "Reset Quiz & Bank",
                            "graph" to "Reset Competency Graph",
                            "all" to "Reset Everything",
                        )
                        resets.forEach { (key, label) ->
                            OutlinedButton(
                                onClick = { pendingResetTarget = key },
                                border = BorderStroke(1.dp, if (key == "all") TutorTheme.colors.rose else TutorTheme.colors.hairline),
                            ) {
                                Text(
                                    text = label,
                                    color = if (key == "all") TutorTheme.colors.rose else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingResetTarget?.let { target ->
        val label = when (target) {
            "topics" -> "Concept Courses & Diagnostic"
            "dsa" -> "DSA Goals & Redo Queue"
            "days" -> "56-Day Roadmap & Notes"
            "flash" -> "Flashcards Mastery"
            "quiz" -> "Quiz Best Score & Question Bank"
            "graph" -> "Competency Intelligence Graph"
            else -> "ALL Study Progress"
        }
        AlertDialog(
            onDismissRequest = { pendingResetTarget = null },
            title = { Text("Reset $label?") },
            text = { Text("This action clears saved progress for $label. Sync or export first if you want a backup.") },
            confirmButton = {
                Button(onClick = {
                    when (target) {
                        "topics" -> vm.resetTopicsProgress()
                        "dsa" -> vm.resetDsaProgress()
                        "days" -> vm.resetCourseDaysProgress()
                        "flash" -> vm.resetFlashcardsProgress()
                        "quiz" -> vm.resetQuizAndBankProgress()
                        "graph" -> vm.resetCompetencyGraph()
                        else -> vm.resetAllProgress()
                    }
                    pendingResetTarget = null
                }) { Text("Confirm Reset") }
            },
            dismissButton = {
                TextButton(onClick = { pendingResetTarget = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun StatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, TutorTheme.colors.hairline),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = TutorTheme.colors.muted)
        }
    }
}
