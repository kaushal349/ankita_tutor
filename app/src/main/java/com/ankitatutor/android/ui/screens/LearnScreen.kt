package com.ankitatutor.android.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ankitatutor.android.data.model.CourseDay
import com.ankitatutor.android.data.model.TeacherTopic
import com.ankitatutor.android.domain.AdaptiveEngine
import com.ankitatutor.android.domain.JavaWalkthroughCatalog
import com.ankitatutor.android.ui.components.CompetencyRadarCard
import com.ankitatutor.android.ui.components.WhiteboardPlayer
import com.ankitatutor.android.ui.theme.TutorTheme
import com.ankitatutor.android.ui.viewmodel.LearnView
import com.ankitatutor.android.ui.viewmodel.PrepBoardUiState
import com.ankitatutor.android.ui.viewmodel.PrepBoardViewModel
import com.ankitatutor.android.ui.viewmodel.TeacherSessionState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LearnScreen(
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
    onRequestMic: (target: String, onText: (String) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeTeacher = ui.teacher
    val openDayId = ui.openDayId

    Box(modifier = modifier.fillMaxSize()) {
        when {
            activeTeacher != null -> TeacherSessionScreen(
                session = activeTeacher,
                ui = ui,
                vm = vm,
                onRequestMic = onRequestMic,
            )
            openDayId != null -> {
                val day = ui.curriculum.allDays.firstOrNull { it.id == openDayId }
                if (day != null) {
                    CourseDayDetailScreen(day = day, ui = ui, vm = vm)
                } else {
                    LaunchedEffect(openDayId) { vm.closeCourseDay() }
                }
            }
            ui.learnView == LearnView.PLAN -> CoursePlanScreen(ui = ui, vm = vm)
            ui.learnView == LearnView.GALLERY -> WhiteboardsGalleryScreen(ui = ui, vm = vm)
            else -> LearnHubScreen(ui = ui, vm = vm)
        }

        // In-App Article Reader Sheet
        if (ui.articleReader.open) {
            ModalBottomSheet(
                onDismissRequest = { vm.closeArticleReader() },
                containerColor = MaterialTheme.colorScheme.surface,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                ) {
                    Text(
                        text = "IN-APP ARTICLE READER",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(ui.articleReader.title, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = ui.articleReader.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = TutorTheme.colors.muted,
                    )
                    Spacer(Modifier.height(14.dp))
                    when {
                        ui.articleReader.busy -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(vertical = 20.dp),
                            ) {
                                CircularProgressIndicator()
                                Text("Reading & summarizing article inside PrepBoard...", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        ui.articleReader.error.isNotBlank() -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = TutorTheme.colors.roseContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = ui.articleReader.error,
                                    color = TutorTheme.colors.rose,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(340.dp),
                            ) {
                                item {
                                    Text(ui.articleReader.text, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = { vm.speak(ui.articleReader.text) }) {
                                    Text("🔊 Listen Aloud")
                                }
                                OutlinedButton(onClick = { vm.stopSpeaking() }) {
                                    Text("⏹ Stop")
                                }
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
private fun LearnHubScreen(
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
) {
    val nextRec = remember(ui.curriculum, ui.progress) {
        if (ui.curriculum.topics.isNotEmpty()) AdaptiveEngine.nextTopicInfo(ui.curriculum, ui.progress) else null
    }
    val nextDayId = remember(ui.progress, ui.curriculum) {
        AdaptiveEngine.nextUnfinishedDayId(ui.progress, ui.curriculum.allDays.size.coerceAtLeast(1))
    }
    val nextDay = ui.curriculum.allDays.getOrNull(nextDayId)
    val dueRedos = remember(ui.progress) { AdaptiveEngine.dueRedoQuestions(ui.progress) }
    val activeTrack = ui.progress.activeTrack.ifBlank { "guided" }
    val doneDays = ui.progress.done.values.count { it }
    val understoodCount = remember(ui.curriculum, ui.progress) {
        AdaptiveEngine.understoodTopics(ui.curriculum, ui.progress).size
    }
    var dsaSearchQuery by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Hero Banner + Today's 3 Goals
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(TutorTheme.colors.heroStart, TutorTheme.colors.heroEnd),
                        ),
                    )
                    .padding(18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "PREPBOARD · INTERVIEW MENTOR",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFD2F5EA),
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = "$doneDays/56 days · $understoodCount topics",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }

                    Text(
                        text = "Today's Interview Goals",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                    )

                    val goal1Done = nextRec != null && AdaptiveEngine.masteryOf(ui.progress, nextRec.topic.id).status == "understood"
                    val goal2Question = dueRedos.firstOrNull()?.question ?: nextDay?.dsa?.firstOrNull() ?: "Two Sum"
                    val goal2Done = ui.progress.qstat[goal2Question] == "alone"
                    val goal3Done = nextDay != null && ui.progress.done[nextDay.id.toString()] == true

                    GoalActionRow(
                        number = "1",
                        title = nextRec?.topic?.title ?: "Start Adaptive Lesson",
                        subtitle = nextRec?.difficulty ?: "Interactive whiteboard + cross-check",
                        done = goal1Done,
                        onClick = { nextRec?.let { vm.startTeacher(it.topic.id) } },
                    )
                    GoalActionRow(
                        number = "2",
                        title = "DSA Goal: $goal2Question",
                        subtitle = if (dueRedos.isNotEmpty()) "Due for SRS redo — solve & scan paper" else "Read statement, state Big-O & solve in Java",
                        done = goal2Done,
                        onClick = { vm.openPaperScannerFor(goal2Question) },
                    )
                    GoalActionRow(
                        number = "3",
                        title = if (nextDay != null) "W${nextDay.week} · Day ${nextDay.day}: ${nextDay.backend}" else "Java Live-Coding Board",
                        subtitle = "56-day structured backend & DSA roadmap",
                        done = goal3Done,
                        onClick = { if (nextDay != null) vm.openCourseDay(nextDay.id) else vm.selectTrack("javacode") },
                    )

                    Spacer(Modifier.height(2.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                when {
                                    !goal1Done && nextRec != null -> vm.startTeacher(nextRec.topic.id)
                                    !goal2Done -> vm.openPaperScannerFor(goal2Question)
                                    nextDay != null -> vm.openCourseDay(nextDay.id)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = TutorTheme.colors.heroStart,
                            ),
                        ) {
                            Text("▶ Start Next Goal", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = { vm.startDiagnostic() },
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                        ) {
                            Text(
                                text = if (ui.progress.diag == null) "🎯 8-Q Diagnostic" else "🎯 Re-Diagnostic",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }

        // 4 Clear Focus Track Chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Choose Your Focus Track", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val tracks = listOf(
                        Triple("guided", "🧭", "Today's Plan"),
                        Triple("dsa", "🧩", "DSA Goals"),
                        Triple("javacode", "💻", "Java Live Code"),
                        Triple("backend", "☕", "Java & Backend"),
                    )
                    tracks.forEach { (id, emoji, label) ->
                        val selected = activeTrack == id
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else TutorTheme.colors.hairline),
                            modifier = Modifier.clickable { vm.selectTrack(id) },
                        ) {
                            Text(
                                text = "$emoji $label",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }

        // Track-specific content
        when (activeTrack) {
            "dsa" -> {
                item {
                    DsaTrackHeader(
                        query = dsaSearchQuery,
                        totalCount = ui.allDsaQuestions.size,
                        onQueryChange = { dsaSearchQuery = it },
                        ui = ui,
                        vm = vm,
                    )
                }
                val qNorm = dsaSearchQuery.trim().lowercase()
                val matchedDsa = if (qNorm.isBlank()) {
                    ui.allDsaQuestions
                } else {
                    ui.allDsaQuestions.filter { it.lowercase().contains(qNorm) }
                }
                items(matchedDsa, key = { "dsa_$it" }) { q ->
                    DsaProblemCard(question = q, ui = ui, vm = vm)
                }
            }
            "javacode" -> {
                item {
                    JavaLiveCodeSection(ui = ui, vm = vm)
                }
            }
            "backend" -> {
                item {
                    Text(
                        text = "Adaptive Concept Lessons (${ui.curriculum.topics.size})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                items(ui.curriculum.topics, key = { it.id }) { topic ->
                    TopicListCard(topic = topic, ui = ui, onStart = { vm.startTeacher(topic.id) })
                }
            }
            else -> {
                // Today's Guided Plan Track
                if (nextRec != null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "RECOMMENDED NEXT LESSON · ${nextRec.difficulty.uppercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(nextRec.topic.title, style = MaterialTheme.typography.titleLarge)
                                Text(nextRec.reason, style = MaterialTheme.typography.bodyMedium, color = TutorTheme.colors.muted)
                                nextRec.topic.complexity?.let { cx ->
                                    Text(
                                        text = "Time: ${cx.time}  ·  Space: ${cx.space}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Button(onClick = { vm.startTeacher(nextRec.topic.id) }) {
                                    Text("Start Whiteboard Lesson")
                                }
                            }
                        }
                    }
                }

                // Quick Navigation Cards: 56-Day Plan + 42 Whiteboards Gallery
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { vm.openLearnView(LearnView.PLAN) },
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("📅 56-Day Plan", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "$doneDays of 56 days complete",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TutorTheme.colors.muted,
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { vm.openLearnView(LearnView.GALLERY) },
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("🎬 Whiteboards", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${ui.curriculum.topics.size * 2} visual animations",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TutorTheme.colors.muted,
                                )
                            }
                        }
                    }
                }

                // Competency Graph Card
                item {
                    CompetencyRadarCard(graph = ui.progress.competencyGraph)
                }
            }
        }
    }
}

@Composable
private fun GoalActionRow(
    number: String,
    title: String,
    subtitle: String,
    done: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = if (done) 0.12f else 0.16f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (done) Color(0xFF22C55E) else Color.White.copy(alpha = 0.24f),
            ) {
                Text(
                    text = if (done) "✓" else number,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = Color.White)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFFD9F2EA))
            }
            Text("›", style = MaterialTheme.typography.titleLarge, color = Color.White)
        }
    }
}

@Composable
private fun DsaTrackHeader(
    query: String,
    totalCount: Int,
    onQueryChange: (String) -> Unit,
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
) {
    val dueRedos = remember(ui.progress) { AdaptiveEngine.dueRedoQuestions(ui.progress) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (dueRedos.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = TutorTheme.colors.goldContainer,
                border = BorderStroke(1.dp, TutorTheme.colors.gold),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "SRS REDO QUEUE (${dueRedos.size} DUE)",
                        style = MaterialTheme.typography.labelSmall,
                        color = TutorTheme.colors.goldInk,
                    )
                    dueRedos.take(4).forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${item.question} · due ${item.nextDueDate}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TutorTheme.colors.goldInk,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { vm.openPaperScannerFor(item.question) }) {
                                Text("Scan Paper")
                            }
                        }
                    }
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text("Search all $totalCount DSA problems...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DsaProblemCard(
    question: String,
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
) {
    val guide = remember(question, ui.curriculum) { AdaptiveEngine.guideFor(ui.curriculum, question) }
    val stmt = ui.curriculum.dsaStatements[question]
    val status = ui.progress.qstat[question]
    val hintLevel = ui.dsaHintLevels[question] ?: 0
    val hints = remember(question, ui.progress.hinglish) { vm.hintsForQuestion(question) }
    val doubtOpen = question in ui.dsaDoubtOpen
    val doubtDraft = ui.dsaDoubtDrafts[question].orEmpty()
    val doubtReply = ui.dsaDoubtReplies[question].orEmpty()
    val doubtBusy = question in ui.dsaDoubtBusy
    val hasWalkthrough = remember(question) { JavaWalkthroughCatalog.forQuestion(question) != null }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, TutorTheme.colors.hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(question, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (status != null) {
                    val badgeColor = when (status) {
                        "alone" -> MaterialTheme.colorScheme.primaryContainer
                        "hint" -> TutorTheme.colors.goldContainer
                        else -> TutorTheme.colors.roseContainer
                    }
                    val badgeInk = when (status) {
                        "alone" -> MaterialTheme.colorScheme.onPrimaryContainer
                        "hint" -> TutorTheme.colors.goldInk
                        else -> TutorTheme.colors.rose
                    }
                    Surface(shape = RoundedCornerShape(8.dp), color = badgeColor) {
                        Text(
                            text = status.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeInk,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            if (stmt != null) {
                Text(stmt.statement, style = MaterialTheme.typography.bodyMedium)
                if (stmt.example.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TutorTheme.colors.surface2,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Example: ${stmt.example}" +
                                if (stmt.constraints.isNotBlank()) "\nConstraints: ${stmt.constraints}" else "",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            } else {
                Text(
                    text = "Solve \"$question\" in Java using the ${guide.pattern} pattern. State constraints, brute-force Big-O, optimal invariant, and dry-run edge cases aloud.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Text(
                text = "Pattern: ${guide.pattern}  ·  Target: ${guide.complexity}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )

            // Spoken Hints
            if (hintLevel > 0) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (i in 0 until hintLevel.coerceAtMost(hints.size)) {
                            Text("Hint ${i + 1}: ${hints[i]}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            // Actions
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = { vm.nextHintForDsa(question) }) {
                    Text(if (hintLevel < 3) "💡 Hint (${hintLevel}/3)" else "🔊 Replay Hint")
                }
                OutlinedButton(onClick = { vm.openPaperScannerFor(question) }) {
                    Text("📷 Scan Paper")
                }
                if (hasWalkthrough) {
                    OutlinedButton(onClick = { vm.openJavaWalkthrough(question) }) {
                        Text("💻 Live Java")
                    }
                }
                OutlinedButton(onClick = { vm.toggleDsaDoubt(question) }) {
                    Text(if (doubtOpen) "Hide Doubt" else "Ask Doubt")
                }
            }

            // Outcome logging
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TextButton(onClick = { vm.markDsaQuestion(question, "alone") }) {
                    Text("✓ Solved Alone")
                }
                TextButton(onClick = { vm.markDsaQuestion(question, "hint") }) {
                    Text("Needed Hint (+3d)")
                }
                TextButton(onClick = { vm.markDsaQuestion(question, "failed") }) {
                    Text("Failed (+3d)", color = TutorTheme.colors.rose)
                }
            }

            if (doubtOpen) {
                OutlinedTextField(
                    value = doubtDraft,
                    onValueChange = { vm.updateDsaDoubtDraft(question, it) },
                    label = { Text("Ask teacher about $question...") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { vm.askDsaDoubt(question) },
                    enabled = !doubtBusy && doubtDraft.isNotBlank(),
                ) {
                    Text(if (doubtBusy) "Thinking..." else "Ask Teacher")
                }
                if (doubtReply.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = TutorTheme.colors.surface2,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(doubtReply, style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { vm.speak(doubtReply) }) { Text("🔊 Listen") }
                                TextButton(onClick = { vm.stopSpeaking() }) { Text("⏹ Stop") }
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
private fun JavaLiveCodeSection(
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
) {
    val lc = ui.liveCode
    val wt = remember(lc.walkthroughId) { JavaWalkthroughCatalog.byId(lc.walkthroughId) }
    val stepIdx = lc.stepIndex.coerceIn(0, wt.steps.lastIndex)
    val step = wt.steps[stepIdx]
    val hinglish = ui.progress.hinglish

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Java Live-Coding Whiteboard", style = MaterialTheme.typography.titleLarge)

        // Walkthrough picker
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            JavaWalkthroughCatalog.all.forEach { item ->
                val sel = item.id == wt.id
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (sel) MaterialTheme.colorScheme.primary else TutorTheme.colors.hairline),
                    modifier = Modifier.clickable { vm.selectLiveWalkthrough(item.id) },
                ) {
                    Text(
                        text = item.question,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

        // Problem statement header
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, TutorTheme.colors.hairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${wt.pattern}  ·  ${wt.complexity}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(wt.statement, style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = wt.example,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = TutorTheme.colors.muted,
                )
            }
        }

        // Dark Java Code Board
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = TutorTheme.colors.codeBg,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "STEP ${stepIdx + 1}/${wt.steps.size} · ${step.title}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF4ADEB8),
                )
                Spacer(Modifier.height(6.dp))
                wt.codeLines.take(step.linesShown.coerceAtMost(wt.codeLines.size)).forEachIndexed { lineIdx, line ->
                    val isHi = lineIdx == step.highlightLine
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isHi) Color(0x334ADEB8) else Color.Transparent)
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "${lineIdx + 1}".padStart(2, ' '),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = Color(0xFF88A39B),
                            modifier = Modifier.width(26.dp),
                        )
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = if (isHi) FontWeight.Bold else FontWeight.Normal,
                            ),
                            color = if (isHi) Color(0xFFFDE68A) else TutorTheme.colors.codeInk,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    step.vars.forEach { v ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF1F3630),
                        ) {
                            Text(
                                text = v,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFD6F7EC),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        // Teacher narration caption
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (hinglish) step.captionHi else step.captionEn,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = "Takeaway: ${if (hinglish) step.noteHi else step.noteEn}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // Interactive Checkpoint
        step.checkpoint?.let { cp ->
            val ansKey = "${wt.id}_$stepIdx"
            val picked = lc.answers[ansKey]
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = TutorTheme.colors.goldContainer,
                border = BorderStroke(1.dp, TutorTheme.colors.gold),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("TEACHER CHECKPOINT", style = MaterialTheme.typography.labelSmall, color = TutorTheme.colors.goldInk)
                    Text(cp.prompt, style = MaterialTheme.typography.titleSmall, color = TutorTheme.colors.goldInk)
                    cp.options.forEachIndexed { optIdx, opt ->
                        val isChosen = picked == optIdx
                        val isRight = optIdx == cp.correctIndex
                        val bg = when {
                            picked == null -> MaterialTheme.colorScheme.surface
                            isRight -> Color(0xFFDCFCE7)
                            isChosen -> Color(0xFFFEE2E2)
                            else -> MaterialTheme.colorScheme.surface
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = bg,
                            border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = picked == null) { vm.answerLiveCheckpoint(optIdx) },
                        ) {
                            Text(
                                text = opt,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (picked != null && (isRight || isChosen)) Color(0xFF1A2226) else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                    if (picked != null) {
                        val right = picked == cp.correctIndex
                        val fb = if (hinglish) {
                            if (right) cp.rightHi else cp.wrongHi
                        } else {
                            if (right) cp.rightEn else cp.wrongEn
                        }
                        Text(fb, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = TutorTheme.colors.goldInk)
                    }
                }
            }
        }

        // Playback Controls
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(onClick = { vm.toggleLiveCodePlay() }) {
                Text(if (lc.playing) "⏸ Pause" else "▶ Play Lesson")
            }
            OutlinedButton(onClick = { vm.stepLiveCode(-1) }, enabled = stepIdx > 0) {
                Text("◀ Prev")
            }
            OutlinedButton(onClick = { vm.stepLiveCode(1) }, enabled = stepIdx < wt.steps.lastIndex) {
                Text("Next ▶")
            }
            OutlinedButton(
                onClick = {
                    val slides = wt.steps.map { s -> if (hinglish) s.captionHi else s.captionEn }
                    vm.prepareLessonAudio(slides)
                },
            ) {
                Text(if (ui.prepActive) "⏹ ${ui.prepDone}/${ui.prepTotal}" else "⚡ Prepare")
            }
            OutlinedButton(onClick = { vm.openPaperScannerFor(wt.question) }) {
                Text("📷 Try on Paper")
            }
        }
    }
}

@Composable
private fun TopicListCard(
    topic: TeacherTopic,
    ui: PrepBoardUiState,
    onStart: () -> Unit,
) {
    val m = AdaptiveEngine.masteryOf(ui.progress, topic.id)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, TutorTheme.colors.hairline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onStart() },
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${topic.pillar.uppercase()} · DAY ${topic.day}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = when (m.status) {
                        "understood" -> MaterialTheme.colorScheme.primaryContainer
                        "weak" -> TutorTheme.colors.roseContainer
                        else -> TutorTheme.colors.surface2
                    },
                ) {
                    Text(
                        text = "${AdaptiveEngine.statusLabel(m)} · ${m.score}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = when (m.status) {
                            "understood" -> MaterialTheme.colorScheme.onPrimaryContainer
                            "weak" -> TutorTheme.colors.rose
                            else -> TutorTheme.colors.muted
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            Text(topic.title, style = MaterialTheme.typography.titleMedium)
            Text(topic.goal, style = MaterialTheme.typography.bodyMedium, color = TutorTheme.colors.muted)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TeacherSessionScreen(
    session: TeacherSessionState,
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
    onRequestMic: (target: String, onText: (String) -> Unit) -> Unit,
) {
    val topic = session.topic
    val hinglish = ui.progress.hinglish

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(onClick = { vm.exitTeacher() }) {
                    Text("← Back")
                }
                Text(
                    text = if (session.stage.startsWith("diag")) "DIAGNOSTIC" else topic.pillar.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        when (session.stage) {
            "diag" -> {
                val diag = ui.curriculum.diagnostic
                val item = diag.getOrNull(session.diagAt)
                val q = item?.let { ui.curriculum.quiz.getOrNull(it.quizIndex) }
                if (q != null) {
                    item {
                        Text(
                            text = "Diagnostic ${session.diagAt + 1} / ${diag.size}",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { (session.diagAt + 1).toFloat() / diag.size.coerceAtLeast(1) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(q.question, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(12.dp))
                        q.options.forEachIndexed { idx, opt ->
                            val picked = session.pickedOption == idx
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (picked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    if (picked) 2.dp else 1.dp,
                                    if (picked) MaterialTheme.colorScheme.primary else TutorTheme.colors.hairline,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clickable { vm.pickTeacherOption(idx) },
                            ) {
                                Text(opt, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(14.dp))
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { vm.advanceDiagnostic() },
                            enabled = session.pickedOption != null,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Confirm Answer")
                        }
                    }
                }
            }

            "diagDone" -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Diagnostic Complete!", style = MaterialTheme.typography.headlineSmall)
                            Text(
                                text = "Score: ${session.diagScore} / ${ui.curriculum.diagnostic.size}",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "Your adaptive lesson order has been calibrated so we repair weak spots first and stretch your strongest pillars.",
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Button(onClick = { vm.exitTeacher() }) {
                                Text("Go to My Personalized Plan")
                            }
                        }
                    }
                }
            }

            "teach1" -> {
                item {
                    Text(topic.title, style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(4.dp))
                    topic.complexity?.let { cx ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Time: ${cx.time}  ·  Space: ${cx.space}" +
                                    if (cx.why.isNotBlank()) "\n${cx.why}" else "",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                    }

                    // Whiteboard front & center!
                    WhiteboardPlayer(
                        spec = topic.animation,
                        chalkMode = ui.chalkMode,
                        narrateEnabled = ui.narrateEnabled,
                        prepActive = ui.prepActive,
                        prepDone = ui.prepDone,
                        prepTotal = ui.prepTotal,
                        onToggleChalk = { vm.toggleChalkMode() },
                        onToggleNarrate = { vm.toggleNarrate() },
                        onPrepareLesson = { slides -> vm.prepareLessonAudio(slides) },
                        onSpeak = { txt, done -> vm.speak(txt, onDone = done) },
                        onStopSpeaking = { vm.stopSpeaking() },
                    )
                    Spacer(Modifier.height(12.dp))

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(topic.step1.title, style = MaterialTheme.typography.titleMedium)
                            val body = if (hinglish && topic.step1.hinglish.isNotBlank()) topic.step1.hinglish else topic.step1.body
                            Text(body, style = MaterialTheme.typography.bodyLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { vm.speak(body) }) { Text("🔊 Explain Aloud") }
                                TextButton(onClick = { vm.stopSpeaking() }) { Text("⏹ Stop") }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { vm.goTeacherStage("check1") },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("I Followed — Ask Me a Cross-Question →")
                    }
                }
            }

            "check1" -> {
                item {
                    TeacherMcqCard(
                        badge = "CROSS-QUESTION CHECK",
                        question = topic.check.question,
                        options = topic.check.options,
                        correctIndex = topic.check.correctIndex,
                        explanation = topic.check.explanation,
                        picked = session.pickedOption,
                        onPick = { vm.pickTeacherOption(it) },
                        onContinue = { vm.afterCheck1() },
                    )
                }
            }

            "harder1" -> {
                item {
                    TeacherMcqCard(
                        badge = "STRETCH FOLLOW-UP (BONUS)",
                        question = topic.check.harder.question,
                        options = topic.check.harder.options,
                        correctIndex = topic.check.harder.correctIndex,
                        explanation = topic.check.harder.explanation,
                        picked = session.pickedOption,
                        onPick = { vm.pickTeacherOption(it) },
                        onContinue = { vm.afterHarder1() },
                    )
                }
            }

            "reteach1" -> {
                item {
                    Text("Let's Try a Different Angle", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(8.dp))
                    WhiteboardPlayer(
                        spec = topic.check.altAnimation,
                        chalkMode = ui.chalkMode,
                        narrateEnabled = ui.narrateEnabled,
                        prepActive = ui.prepActive,
                        prepDone = ui.prepDone,
                        prepTotal = ui.prepTotal,
                        onToggleChalk = { vm.toggleChalkMode() },
                        onToggleNarrate = { vm.toggleNarrate() },
                        onPrepareLesson = { slides -> vm.prepareLessonAudio(slides) },
                        onSpeak = { txt, done -> vm.speak(txt, onDone = done) },
                        onStopSpeaking = { vm.stopSpeaking() },
                    )
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(topic.check.altTitle, style = MaterialTheme.typography.titleMedium)
                            Text(topic.check.altBody, style = MaterialTheme.typography.bodyLarge)
                            TextButton(onClick = { vm.speak(topic.check.altBody) }) { Text("🔊 Listen") }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { vm.goTeacherStage("recheck1") },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Got the New Example — Re-Check Me →")
                    }
                }
            }

            "recheck1" -> {
                item {
                    TeacherMcqCard(
                        badge = "FRESH RE-CHECK",
                        question = topic.check.retry.question,
                        options = topic.check.retry.options,
                        correctIndex = topic.check.retry.correctIndex,
                        explanation = topic.check.retry.explanation,
                        picked = session.pickedOption,
                        onPick = { vm.pickTeacherOption(it) },
                        onContinue = { vm.afterRecheck1() },
                    )
                }
            }

            "simple1" -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = TutorTheme.colors.goldContainer,
                        border = BorderStroke(1.dp, TutorTheme.colors.gold),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("CORE MEMORY ANCHOR", style = MaterialTheme.typography.labelSmall, color = TutorTheme.colors.goldInk)
                            Text(topic.check.simple, style = MaterialTheme.typography.bodyLarge, color = TutorTheme.colors.goldInk)
                            Text(
                                text = "We'll schedule a quick revision tomorrow so this sticks cleanly.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TutorTheme.colors.goldInk,
                            )
                            Button(onClick = { vm.goTeacherStage("teach2") }) {
                                Text("Continue to Step 2 →")
                            }
                        }
                    }
                }
            }

            "teach2" -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("STEP 2 · PRODUCTION INTERVIEW DEPTH", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(topic.step2.title, style = MaterialTheme.typography.titleLarge)
                            val body = if (hinglish && topic.step2.hinglish.isNotBlank()) topic.step2.hinglish else topic.step2.body
                            Text(body, style = MaterialTheme.typography.bodyLarge)
                            TextButton(onClick = { vm.speak(body) }) { Text("🔊 Explain Aloud") }
                            Button(
                                onClick = { vm.goTeacherStage("typed") },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Ready — Let Me Explain in My Own Words →")
                            }
                        }
                    }
                }
            }

            "typed", "retyped" -> {
                item {
                    val prompt = if (session.stage == "typed") topic.typed.prompt else topic.typed.retryPrompt
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("INTERVIEWER SPEAK / TYPE CHECK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(prompt, style = MaterialTheme.typography.titleMedium)
                            OutlinedTextField(
                                value = session.typedText,
                                onValueChange = { vm.updateTeacherTypedText(it) },
                                label = { Text("Explain clearly as you would in an interview...") },
                                minLines = 4,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(onClick = { vm.evaluateTypedRubric(false) }) {
                                    Text("Check My Explanation")
                                }
                                OutlinedButton(
                                    onClick = {
                                        onRequestMic("teacher_typed") { spoken ->
                                            vm.updateTeacherTypedText(spoken)
                                        }
                                    },
                                ) {
                                    Text(if (ui.isListening && ui.listeningTarget == "teacher_typed") "⏹ Listening..." else "🎙 Speak Answer")
                                }
                                TextButton(onClick = { vm.evaluateTypedRubric(true) }) {
                                    Text("Not sure")
                                }
                            }

                            session.typedEval?.let { ev ->
                                HorizontalDivider()
                                Text(
                                    text = "Rubric Score: ${ev.hits}/${ev.total} (${if (ev.passed) "Passed!" else "Let's refine"})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (ev.passed) MaterialTheme.colorScheme.primary else TutorTheme.colors.rose,
                                )
                                ev.checks.forEach { chk ->
                                    Text(
                                        text = "${if (chk.hit) "✓" else "○"} ${chk.label}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (chk.hit) MaterialTheme.colorScheme.primary else TutorTheme.colors.muted,
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = TutorTheme.colors.surface2,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text("Model Answer:", style = MaterialTheme.typography.labelMedium)
                                        Text(topic.typed.modelAnswer, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { vm.afterTypedStage() }) {
                                        Text("Continue →")
                                    }
                                    OutlinedButton(
                                        onClick = { vm.requestAiRubricCritique() },
                                        enabled = !session.aiCritiqueBusy,
                                    ) {
                                        Text(if (session.aiCritiqueBusy) "Grading..." else "✨ AI Critique")
                                    }
                                }
                                if (session.aiCritique.isNotBlank()) {
                                    Text(session.aiCritique, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }

            "reteach2" -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("ANOTHER CONCRETE EXAMPLE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(topic.typed.altExample, style = MaterialTheme.typography.bodyLarge)
                            Button(onClick = { vm.goTeacherStage("retyped") }) {
                                Text("Try Explaining Once More →")
                            }
                        }
                    }
                }
            }

            "practice" -> {
                item {
                    val linkedDay = ui.curriculum.allDays.firstOrNull { it.id == topic.day }
                    val q = linkedDay?.dsa?.firstOrNull() ?: "Two Sum"
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("APPLY IT NOW", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text("Linked Interview Drill: $q", style = MaterialTheme.typography.titleLarge)
                            Text("Try writing your Java solution on paper and scanning it with Red-Pen Review, or finish the session to save your mastery score.", style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { vm.goTeacherStage("summary") }) {
                                    Text("Finish & Save Mastery ✓")
                                }
                                OutlinedButton(onClick = {
                                    vm.goTeacherStage("summary")
                                    vm.openPaperScannerFor(q)
                                }) {
                                    Text("📷 Scan Paper")
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                // summary
                item {
                    val m = AdaptiveEngine.masteryOf(ui.progress, topic.id)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("SESSION SAVED ✓", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(topic.title, style = MaterialTheme.typography.headlineSmall)
                            Text(
                                text = "Mastery: ${m.score}% · ${AdaptiveEngine.statusLabel(m)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "Next review due: ${m.due.ifBlank { "scheduled" }}. Competency Graph updated!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TutorTheme.colors.muted,
                            )
                            Button(onClick = { vm.exitTeacher() }, modifier = Modifier.fillMaxWidth()) {
                                Text("Back to Today's Plan")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeacherMcqCard(
    badge: String,
    question: String,
    options: List<String>,
    correctIndex: Int,
    explanation: String,
    picked: Int?,
    onPick: (Int) -> Unit,
    onContinue: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, TutorTheme.colors.hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(badge, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text(question, style = MaterialTheme.typography.titleMedium)
            options.forEachIndexed { idx, opt ->
                val isChosen = picked == idx
                val isRight = idx == correctIndex
                val bg = when {
                    picked == null -> MaterialTheme.colorScheme.surface
                    isRight -> Color(0xFFDCFCE7)
                    isChosen -> Color(0xFFFEE2E2)
                    else -> MaterialTheme.colorScheme.surface
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = bg,
                    border = BorderStroke(1.dp, if (isChosen) MaterialTheme.colorScheme.primary else TutorTheme.colors.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = picked == null) { onPick(idx) },
                ) {
                    Text(
                        text = opt,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (picked != null && (isRight || isChosen)) Color(0xFF1A2226) else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
            if (picked != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = TutorTheme.colors.surface2,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = (if (picked == correctIndex) "✓ Correct! " else "Not quite — ") + explanation,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp),
                    )
                }
                Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
                    Text("Continue →")
                }
            }
        }
    }
}

@Composable
private fun CoursePlanScreen(
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
) {
    var selectedWeek by remember { mutableIntStateOf(1) }
    val weeks = ui.curriculum.weeks
    val activeWeek = weeks.firstOrNull { it.weekNumber == selectedWeek } ?: weeks.firstOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(onClick = { vm.openLearnView(LearnView.HUB) }) {
                    Text("← Hub")
                }
                Text("56-Day Roadmap", style = MaterialTheme.typography.titleLarge)
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                weeks.forEach { w ->
                    val sel = w.weekNumber == selectedWeek
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (sel) MaterialTheme.colorScheme.primary else TutorTheme.colors.hairline),
                        modifier = Modifier.clickable { selectedWeek = w.weekNumber },
                    ) {
                        Text(
                            text = "Week ${w.weekNumber}",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        )
                    }
                }
            }
        }

        activeWeek?.let { week ->
            item {
                Text("Week ${week.weekNumber}: ${week.title}", style = MaterialTheme.typography.titleMedium)
            }
            items(week.days, key = { it.id }) { day ->
                val done = ui.progress.done[day.id.toString()] == true
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (done) MaterialTheme.colorScheme.primary else TutorTheme.colors.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.openCourseDay(day.id) },
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (done) MaterialTheme.colorScheme.primary else TutorTheme.colors.surface2,
                        ) {
                            Text(
                                text = if (done) "✓" else "D${day.day}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (done) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(day.backend, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "DSA: ${day.dsa.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TutorTheme.colors.muted,
                            )
                        }
                        Text("›", style = MaterialTheme.typography.titleLarge, color = TutorTheme.colors.muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun CourseDayDetailScreen(
    day: CourseDay,
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
) {
    val dk = day.id.toString()
    val done = ui.progress.done[dk] == true
    val link = ui.curriculum.linkById(day.linkKey)
    var noteDraft by remember(day.id) { mutableStateOf(ui.progress.notes[dk].orEmpty()) }
    val checklist = remember(day.id) {
        listOf(
            "Complete DSA problem(s) in Java & state Big-O aloud",
            "Review backend concept: ${day.backend}",
            "Produce today's tangible output: ${day.output}",
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(onClick = { vm.closeCourseDay() }) { Text("← Back") }
                Button(onClick = { vm.startTeacherForDay(day.id) }) { Text("🎓 Open Teacher") }
            }
        }

        item {
            Text("WEEK ${day.week} · DAY ${day.day}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(4.dp))
            Text(day.backend, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            Text(day.concept, style = MaterialTheme.typography.bodyLarge)
            if (link != null) {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = { vm.openArticleReader(link.title, link.url, day.backend) }) {
                    Text("📖 Read \"${link.title}\" Inside App")
                }
            }
        }

        item {
            Text("Today's DSA Problems", style = MaterialTheme.typography.titleMedium)
        }
        items(day.dsa) { q ->
            DsaProblemCard(question = q, ui = ui, vm = vm)
        }

        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Daily Checklist", style = MaterialTheme.typography.titleMedium)
                    checklist.forEachIndexed { idx, label ->
                        val checked = ui.progress.checks[dk]?.get(idx.toString()) == true
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { vm.toggleDayCheck(day.id, idx, !checked) },
                        ) {
                            Checkbox(checked = checked, onCheckedChange = { vm.toggleDayCheck(day.id, idx, it) })
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = noteDraft,
                onValueChange = { noteDraft = it },
                label = { Text("Your Week ${day.week} · Day ${day.day} notes & takeaways") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { vm.saveDayNote(day.id, noteDraft) }) { Text("Save Notes") }
                Button(onClick = { vm.toggleDayDone(day.id) }) {
                    Text(if (done) "✓ Day Complete" else "Mark Day Complete")
                }
            }
        }
    }
}

@Composable
private fun WhiteboardsGalleryScreen(
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
) {
    val activeTopic = ui.galleryTopicId?.let { id -> ui.curriculum.topics.firstOrNull { it.id == id } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = {
                        if (activeTopic != null) vm.openGalleryTopic(null) else vm.openLearnView(LearnView.HUB)
                    },
                ) {
                    Text(if (activeTopic != null) "← Gallery" else "← Hub")
                }
                Text("Whiteboards (${ui.curriculum.topics.size * 2})", style = MaterialTheme.typography.titleLarge)
            }
        }

        if (activeTopic != null) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(activeTopic.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { vm.toggleGalleryAlt() }) {
                        Text(if (ui.galleryAlt) "Primary Board" else "Alternate Board")
                    }
                }
                Spacer(Modifier.height(8.dp))
                WhiteboardPlayer(
                    spec = if (ui.galleryAlt) activeTopic.check.altAnimation else activeTopic.animation,
                    chalkMode = ui.chalkMode,
                    narrateEnabled = ui.narrateEnabled,
                    prepActive = ui.prepActive,
                    prepDone = ui.prepDone,
                    prepTotal = ui.prepTotal,
                    onToggleChalk = { vm.toggleChalkMode() },
                    onToggleNarrate = { vm.toggleNarrate() },
                    onPrepareLesson = { slides -> vm.prepareLessonAudio(slides) },
                    onSpeak = { txt, done -> vm.speak(txt, onDone = done) },
                    onStopSpeaking = { vm.stopSpeaking() },
                )
            }
        } else {
            items(ui.curriculum.topics, key = { it.id }) { topic ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.openGalleryTopic(topic.id) },
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(topic.pillar.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(topic.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${topic.animation.title} (${topic.animation.frames.size} slides) + Alt",
                            style = MaterialTheme.typography.bodySmall,
                            color = TutorTheme.colors.muted,
                        )
                    }
                }
            }
        }
    }
}
