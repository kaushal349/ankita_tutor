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
import com.ankitatutor.android.ui.components.CompetencyRadarCard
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
        // Header bar with Keys & Clear
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("AI Interview Mentor", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = if (ui.keyConfig.hasAnyKey) "Connected (Android Keystore BYOK)" else "Add free Gemini or Groq key",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ui.keyConfig.hasAnyKey) MaterialTheme.colorScheme.primary else TutorTheme.colors.muted,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { vm.toggleKeySettings(true) }) { Text("🔑 Keys") }
                TextButton(onClick = { vm.clearChatHistory() }) { Text("Clear") }
            }
        }

        // Chat messages
        val chatListState = rememberLazyListState()
        LaunchedEffect(ui.progress.chatHistory.size, ui.chatBusy) {
            val total = ui.progress.chatHistory.size
            if (total > 0) {
                chatListState.animateScrollToItem(total - 1)
            }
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
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Start a Mock Interview or Ask a Doubt", style = MaterialTheme.typography.titleMedium)
                            val starters = listOf(
                                "Mock interview me on Java HashMap & ConcurrentHashMap internals",
                                "Quiz me on Stripe payment idempotency & webhook retries",
                                "Explain MySQL MVCC vs REPEATABLE READ with an example",
                                "Give me a 15-minute DSA Sliding Window drill",
                            )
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
                        modifier = Modifier.fillMaxWidth(0.9f),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (!isUser && msg.provider.isNotBlank()) {
                                Text(
                                    text = "MENTOR · ${msg.provider.uppercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            )
                            if (!isUser) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { vm.speak(msg.text) }) { Text("🔊 Listen") }
                                    TextButton(onClick = { vm.stopSpeaking() }) { Text("⏹ Stop") }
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
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        Text("Mentor is replying...", style = MaterialTheme.typography.bodyMedium)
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
                        Text(ui.chatError, color = TutorTheme.colors.rose, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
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
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        onRequestMic("ai_chat") { spoken -> vm.updateChatDraft(spoken) }
                    },
                ) {
                    Text(if (ui.isListening && ui.listeningTarget == "ai_chat") "⏹" else "🎙")
                }
                OutlinedTextField(
                    value = ui.chatDraft,
                    onValueChange = { vm.updateChatDraft(it) },
                    placeholder = { Text("Ask Java, DSA, System Design...") },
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

    if (ui.showKeySettings) {
        ApiKeySettingsDialog(ui = ui, vm = vm)
    }
}

@Composable
private fun ApiKeySettingsDialog(
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
) {
    var geminiKey by remember(ui.keyConfig.geminiKey) { mutableStateOf(ui.keyConfig.geminiKey) }
    var groqKey by remember(ui.keyConfig.groqKey) { mutableStateOf(ui.keyConfig.groqKey) }
    var geminiModel by remember(ui.keyConfig.geminiModel) { mutableStateOf(ui.keyConfig.geminiModel) }
    var groqModel by remember(ui.keyConfig.groqModel) { mutableStateOf(ui.keyConfig.groqModel) }

    AlertDialog(
        onDismissRequest = { vm.toggleKeySettings(false) },
        title = { Text("Free BYOK API Keys (Keystore)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Stored encrypted inside Android Keystore. Never exported in JSON backups.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TutorTheme.colors.muted,
                )
                OutlinedTextField(
                    value = geminiKey,
                    onValueChange = { geminiKey = it },
                    label = { Text("Gemini API Key (Vision + TTS + Chat)") },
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
            Button(onClick = { vm.saveApiKeys(geminiKey, groqKey, geminiModel, groqModel) }) {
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
    modifier: Modifier = Modifier,
) {
    val doneDays = ui.progress.done.values.count { it }
    val streak = remember(ui.progress.visits) { AdaptiveEngine.calculateStreakDays(ui.progress.visits) }
    val understood = remember(ui.curriculum, ui.progress) { AdaptiveEngine.understoodTopics(ui.curriculum, ui.progress).size }
    var confirmReset by remember { mutableStateOf(false) }
    var sliderHour by remember(ui.progress.reminderHour) { mutableFloatStateOf(ui.progress.reminderHour.toFloat()) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // KPI Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatPill("Days", "$doneDays/56", Modifier.weight(1f))
                StatPill("Streak", "${streak}d", Modifier.weight(1f))
                StatPill("Topics", "$understood/${ui.curriculum.topics.size}", Modifier.weight(1f))
                StatPill("Quiz", "${ui.progress.quizBest}/10", Modifier.weight(1f))
            }
        }

        // 6-Axis Competency Radar
        item {
            CompetencyRadarCard(graph = ui.progress.competencyGraph)
        }

        // 7 Material 3 Themes Swatch Picker
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("APPEARANCE · 7 THEMES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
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
                                    Text("${t.emoji} ${t.label}", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Study Reminders & Voice Disk Cache
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("REMINDERS & VOICE CACHE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Cached Gemini Voice Clips: ${ui.ttsCacheCount}", style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { vm.clearTtsCache() }) { Text("Clear Cache") }
                    }
                }
            }
        }

        // Backup & Sync
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("BACKUP & SYNC (COMPATIBLE JSON)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(onClick = onExportJson) { Text("⬇ Export JSON") }
                        OutlinedButton(onClick = onImportJson) { Text("⬆ Import JSON") }
                        TextButton(onClick = { confirmReset = true }) {
                            Text("Reset Progress", color = TutorTheme.colors.rose)
                        }
                    }
                }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset All Study Progress?") },
            text = { Text("This clears completed days, topic mastery, and competency history. Export a JSON backup first if you want to keep it.") },
            confirmButton = {
                Button(onClick = {
                    confirmReset = false
                    vm.resetAllProgress()
                }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text("Cancel") }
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
