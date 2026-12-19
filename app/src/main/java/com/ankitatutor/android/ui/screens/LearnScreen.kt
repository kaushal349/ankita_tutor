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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ankitatutor.android.data.model.CourseDay
import com.ankitatutor.android.data.model.TeacherTopic
import com.ankitatutor.android.domain.AdaptiveEngine
import com.ankitatutor.android.domain.JavaWalkthroughCatalog
import com.ankitatutor.android.ui.components.AppIcons
import com.ankitatutor.android.ui.components.RichFormattedText
import com.ankitatutor.android.ui.components.WhiteboardPlayer
import com.ankitatutor.android.ui.components.frameSpeechText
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
            ui.learnView == LearnView.GALLERY -> WhiteboardsGalleryScreen(ui = ui, vm = vm, onRequestMic = onRequestMic)
            else -> LearnHubScreen(ui = ui, vm = vm)
        }

        // In-App Article Reader Modal Bottom Sheet (RichFormattedText + Direct Key Setup!)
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
                                Text("Summarizing article inside PrepBoard...", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        ui.articleReader.error.isNotBlank() -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = TutorTheme.colors.roseContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = ui.articleReader.error,
                                        color = TutorTheme.colors.rose,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Button(onClick = {
                                        vm.closeArticleReader()
                                        vm.toggleKeySettings(true)
                                    }) {
                                        Icon(AppIcons.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Set Up Free Gemini Key")
                                    }
                                }
                            }
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(340.dp),
                            ) {
                                item {
                                    RichFormattedText(raw = ui.articleReader.text)
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = { vm.speak(ui.articleReader.text) }) {
                                    Icon(AppIcons.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Listen")
                                }
                                OutlinedButton(onClick = { vm.stopSpeaking() }) { Text("Stop") }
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
        AdaptiveEngine.nextTopicInfoOrNull(ui.curriculum, ui.progress)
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
    var confirmResetSection by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Focus Track Segmented Pill Bar right at the top (instant access — no giant hero blocking tracks!)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val tracks = listOf(
                    Triple("guided", AppIcons.Learn, "Today's Plan"),
                    Triple("dsa", AppIcons.Code, "DSA Goals"),
                    Triple("javacode", AppIcons.Chalkboard, "Java Live Code"),
                    Triple("backend", AppIcons.Layers, "Concept Courses"),
                )
                tracks.forEach { (id, icon, label) ->
                    val selected = activeTrack == id
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else TutorTheme.colors.hairline,
                        ),
                        modifier = Modifier.clickable { vm.selectTrack(id) },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (selected) MaterialTheme.colorScheme.onPrimary else TutorTheme.colors.muted,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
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
                        onResetDsa = { confirmResetSection = "dsa" },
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
                    var customTopicDraft by remember { mutableStateOf("") }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text("Interactive Video Courses", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    text = "$understoodCount of ${ui.curriculum.topics.size + ui.customTopics.size} mastered",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TutorTheme.colors.muted,
                                )
                            }
                            TextButton(onClick = { confirmResetSection = "topics" }) {
                                Icon(AppIcons.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reset")
                            }
                        }

                        // openpilot-inspired 3-Stage Custom Masterclass Generator
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("PREPARE CUSTOM MASTERCLASS (3-STAGE ENGINE)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "Enter any topic (e.g. Consistent Hashing, Segment Trees, Kafka Partitions). Stage 1 authors a story-first class, Stage 2 runs Simulated Student QC, Stage 3 caches voice offline.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TutorTheme.colors.muted,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedTextField(
                                        value = customTopicDraft,
                                        onValueChange = { customTopicDraft = it },
                                        placeholder = { Text("e.g. Consistent Hashing") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Button(
                                        onClick = {
                                            val t = customTopicDraft.trim()
                                            if (t.isNotBlank()) {
                                                customTopicDraft = ""
                                                vm.createAndPrepareCustomLesson(t)
                                            }
                                        },
                                        enabled = customTopicDraft.isNotBlank() && !ui.prepActive,
                                    ) {
                                        Text("Prepare")
                                    }
                                }
                            }
                        }
                    }
                }
                if (ui.customTopics.isNotEmpty()) {
                    items(ui.customTopics, key = { "cust_${it.id}" }) { topic ->
                        TopicListCard(topic = topic, ui = ui, onStart = { vm.startTeacher(topic.id) })
                    }
                }
                items(ui.curriculum.topics, key = { it.id }) { topic ->
                    TopicListCard(topic = topic, ui = ui, onStart = { vm.startTeacher(topic.id) })
                }
            }

            else -> {
                // Today's Guided Plan — Clean Executive Hero with 3 Daily Goals (no redundant Recommended card!)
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
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(
                                        text = "TODAY'S FOCUS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFA7F3D0),
                                    )
                                    Text(
                                        text = "Interview Study Plan",
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = Color.White,
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.White.copy(alpha = 0.14f),
                                ) {
                                    Text(
                                        text = "$doneDays/56 days",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }

                            val goal1Done = nextRec != null && AdaptiveEngine.masteryOf(ui.progress, nextRec.topic.id).status == "understood"
                            val goal2Question = dueRedos.firstOrNull()?.question ?: nextDay?.dsa?.firstOrNull() ?: "Two Sum"
                            val goal2Done = ui.progress.qstat[goal2Question] == "alone"
                            val goal3Done = nextDay != null && ui.progress.done[nextDay.id.toString()] == true

                            GoalActionRow(
                                number = "1",
                                title = nextRec?.topic?.title ?: "Start Video Lesson",
                                subtitle = "Interactive whiteboard + use cases + checks",
                                done = goal1Done,
                                onClick = { nextRec?.let { vm.startTeacher(it.topic.id) } },
                            )
                            GoalActionRow(
                                number = "2",
                                title = "DSA Practice: $goal2Question",
                                subtitle = if (JavaWalkthroughCatalog.forQuestion(goal2Question) != null) {
                                    "Watch Java live walkthrough or solve on paper"
                                } else {
                                    "Review statement, hints & scan handwritten Java"
                                },
                                done = goal2Done,
                                onClick = {
                                    if (JavaWalkthroughCatalog.forQuestion(goal2Question) != null) {
                                        vm.openJavaWalkthrough(goal2Question)
                                    } else {
                                        vm.openPaperScannerFor(goal2Question)
                                    }
                                },
                            )
                            GoalActionRow(
                                number = "3",
                                title = if (nextDay != null) "W${nextDay.week} · Day ${nextDay.day}: ${nextDay.backend}" else "56-Day Roadmap",
                                subtitle = "Daily backend concept, article & checklist",
                                done = goal3Done,
                                onClick = { if (nextDay != null) vm.openCourseDay(nextDay.id) else vm.openLearnView(LearnView.PLAN) },
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        when {
                                            !goal1Done && nextRec != null -> vm.startTeacher(nextRec.topic.id)
                                            !goal2Done -> {
                                                if (JavaWalkthroughCatalog.forQuestion(goal2Question) != null) {
                                                    vm.openJavaWalkthrough(goal2Question)
                                                } else {
                                                    vm.openPaperScannerFor(goal2Question)
                                                }
                                            }
                                            nextDay != null -> vm.openCourseDay(nextDay.id)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = TutorTheme.colors.heroStart,
                                    ),
                                ) {
                                    Icon(AppIcons.Play, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Start Next Goal", style = MaterialTheme.typography.labelLarge)
                                }
                                OutlinedButton(
                                    onClick = { vm.startDiagnostic() },
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                                ) {
                                    Text(
                                        text = if (ui.progress.diag == null) "Skill Check" else "Retake Check",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }
                }

                // Clean 2-Card Library Row: 56-Day Roadmap + 42 Visual Whiteboards
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { vm.openLearnView(LearnView.PLAN) },
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(AppIcons.BookOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                                Text("56-Day Roadmap", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "$doneDays of 56 days complete",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TutorTheme.colors.muted,
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { vm.openLearnView(LearnView.GALLERY) },
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(AppIcons.Chalkboard, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                                Text("Whiteboards", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${ui.curriculum.topics.size * 2} drawing animations",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TutorTheme.colors.muted,
                                )
                            }
                        }
                    }
                }

                // Quick Jump to Featured Video Lessons
                item {
                    Text("Featured Video Lessons", style = MaterialTheme.typography.titleMedium)
                }
                items(ui.curriculum.topics.take(4), key = { "feat_${it.id}" }) { topic ->
                    TopicListCard(topic = topic, ui = ui, onStart = { vm.startTeacher(topic.id) })
                }
            }
        }
    }

    if (confirmResetSection != null) {
        val sec = confirmResetSection
        AlertDialog(
            onDismissRequest = { confirmResetSection = null },
            title = { Text(if (sec == "dsa") "Reset DSA Goals?" else "Reset Concept Courses?") },
            text = {
                Text(
                    if (sec == "dsa") "This clears your solved statuses and spaced-repetition redo schedule for DSA problems."
                    else "This resets topic mastery scores and diagnostic history so you can start courses fresh.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (sec == "dsa") vm.resetDsaProgress() else vm.resetTopicsProgress()
                    confirmResetSection = null
                }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetSection = null }) { Text("Cancel") }
            },
        )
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
        color = Color.White.copy(alpha = if (done) 0.10f else 0.15f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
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
                shape = CircleShape,
                color = if (done) Color(0xFF10B981) else Color.White.copy(alpha = 0.22f),
                modifier = Modifier.size(30.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (done) {
                        Icon(AppIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    } else {
                        Text(number, style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = Color.White)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFFD1FAE5))
            }
            Icon(AppIcons.ChevronRight, contentDescription = null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun DsaTrackHeader(
    query: String,
    totalCount: Int,
    onQueryChange: (String) -> Unit,
    onResetDsa: () -> Unit,
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
) {
    val dueRedos = remember(ui.progress) { AdaptiveEngine.dueRedoQuestions(ui.progress) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("DSA Practice ($totalCount Problems)", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onResetDsa) {
                Icon(AppIcons.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reset")
            }
        }

        if (dueRedos.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = TutorTheme.colors.goldContainer,
                border = BorderStroke(1.dp, TutorTheme.colors.gold),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "DUE FOR REVISION (${dueRedos.size})",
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
                                text = "${item.question} · ${item.nextDueDate}",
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
            label = { Text("Search $totalCount DSA problems...") },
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
    var revealPattern by remember(question) { mutableStateOf(false) }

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
                    text = "Solve \"$question\" in Java. Clarify constraints, state brute-force complexity, then derive the optimal approach.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            // Spoiler-safe pattern reveal!
            if (revealPattern) {
                Text(
                    text = "Pattern: ${guide.pattern} · Target: ${guide.complexity}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                TextButton(
                    onClick = { revealPattern = true },
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Icon(AppIcons.Lightbulb, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reveal Pattern & Target Complexity", style = MaterialTheme.typography.labelMedium)
                }
            }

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

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = { vm.nextHintForDsa(question) }) {
                    Text(if (hintLevel < 3) "Hint ($hintLevel/3)" else "Replay Hint")
                }
                OutlinedButton(onClick = { vm.openPaperScannerFor(question) }) {
                    Icon(AppIcons.Camera, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Scan Paper")
                }
                if (hasWalkthrough) {
                    OutlinedButton(onClick = { vm.openJavaWalkthrough(question) }) {
                        Icon(AppIcons.Code, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Live Java")
                    }
                }
                OutlinedButton(onClick = { vm.toggleDsaDoubt(question) }) {
                    Text(if (doubtOpen) "Hide Doubt" else "Ask Doubt")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(onClick = { vm.markDsaQuestion(question, "alone") }) { Text("Solved Alone") }
                TextButton(onClick = { vm.markDsaQuestion(question, "hint") }) { Text("Needed Hint (+3d)") }
                TextButton(onClick = { vm.markDsaQuestion(question, "failed") }) {
                    Text("Retry (+3d)", color = TutorTheme.colors.rose)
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
                            RichFormattedText(raw = doubtReply, baseStyle = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { vm.speak(doubtReply) }) { Text("Listen") }
                                TextButton(onClick = { vm.stopSpeaking() }) { Text("Stop") }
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
        Text("Java Live-Coding Board", style = MaterialTheme.typography.titleLarge)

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
                Text("${wt.pattern} · ${wt.complexity}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(wt.statement, style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = wt.example,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = TutorTheme.colors.muted,
                )
            }
        }

        // Horizontally scrollable Dark Java Code Board (no broken mid-line wraps!)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = TutorTheme.colors.codeBg,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "STEP ${stepIdx + 1}/${wt.steps.size} · ${step.title}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF34D399),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    wt.codeLines.take(step.linesShown.coerceAtMost(wt.codeLines.size)).forEachIndexed { lineIdx, line ->
                        val isHi = lineIdx == step.highlightLine
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isHi) Color(0x3334D399) else Color.Transparent)
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = "${lineIdx + 1}".padStart(2, ' '),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = Color(0xFF7D9A91),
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
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    step.vars.forEach { v ->
                        Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFF1F3630)) {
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

        // Teacher narration caption (100% clean English on screen; speaks Indian Hinglish when Voice: IN is ON)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = step.captionEn,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = step.noteEn,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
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
                        val fb = if (right) cp.rightEn else cp.wrongEn
                        Text(fb, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = TutorTheme.colors.goldInk)
                    }
                }
            }
        }

        // Clean vector transport controls + Prepare Lesson
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(onClick = { vm.toggleLiveCodePlay() }) {
                Icon(if (lc.playing) AppIcons.Pause else AppIcons.Play, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (lc.playing) "Pause" else "Play Lesson")
            }
            OutlinedButton(onClick = { vm.stepLiveCode(-1) }, enabled = stepIdx > 0) { Text("Prev") }
            OutlinedButton(onClick = { vm.stepLiveCode(1) }, enabled = stepIdx < wt.steps.lastIndex) { Text("Next") }
            OutlinedButton(
                onClick = {
                    val slides = wt.steps.map { s -> if (hinglish) s.captionHi else s.captionEn }
                    vm.prepareLessonAudio(slides)
                },
            ) {
                Icon(AppIcons.Bolt, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (ui.prepActive) "Caching ${ui.prepDone}/${ui.prepTotal}" else "Prepare Lesson")
            }
            OutlinedButton(onClick = { vm.openPaperScannerFor(wt.question) }) {
                Icon(AppIcons.Camera, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Scan Paper")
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
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = topic.pillar.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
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
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(topic.title, style = MaterialTheme.typography.titleMedium)
                Text(topic.goal, style = MaterialTheme.typography.bodySmall, color = TutorTheme.colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(AppIcons.ChevronRight, contentDescription = null, tint = TutorTheme.colors.muted, modifier = Modifier.size(20.dp))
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
    val isDiag = session.stage.startsWith("diag")
    var showStep1Notes by remember(topic.id) { mutableStateOf(false) }

    // Pre-cache all deterministic slides (Intro + Main Whiteboard frames + Step 1 + Step 2)
    val allDeterministicSlides = remember(topic, hinglish) {
        buildList {
            val uc = if (hinglish && topic.useCaseSpeechHi.isNotBlank()) topic.useCaseSpeechHi else topic.useCaseEn
            if (uc.isNotBlank()) add(uc)
            topic.animation.frames.forEach { add(frameSpeechText(it, hinglish)) }
            add(topic.step1.body)
            add(topic.step2.body)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Ultra-slim Immersive Lesson Header (replaces 144dp of TopAppBar + NavigationBar!)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        IconButton(onClick = { vm.exitTeacher() }) {
                            Icon(AppIcons.ArrowBack, contentDescription = "Back", modifier = Modifier.size(22.dp))
                        }
                        Text(
                            text = if (isDiag) "Skill Diagnostic" else topic.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!isDiag) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (ui.progress.hinglish) MaterialTheme.colorScheme.primaryContainer else TutorTheme.colors.surface2,
                                modifier = Modifier.clickable { vm.toggleHinglish() },
                            ) {
                                Text(
                                    text = if (ui.progress.hinglish) "Voice: IN" else "Voice: EN",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (ui.progress.hinglish) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.clickable { vm.prepareLessonAudio(allDeterministicSlides) },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Icon(AppIcons.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = if (ui.prepActive) "${ui.prepDone}/${ui.prepTotal}" else "Prepare",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }
                    }
                }

                // Interactive Video Sub-Chapters Timeline!
                if (!isDiag) {
                    val chapters = listOf(
                        "intro" to "1. Why & Use Case",
                        "teach1" to "2. Whiteboard",
                        "check1" to "3. Check",
                        "teach2" to "4. Java & DSA",
                        "typed" to "5. Explain",
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        chapters.forEach { (st, label) ->
                            val active = session.stage == st ||
                                (st == "check1" && session.stage in setOf("harder1", "reteach1", "recheck1", "simple1")) ||
                                (st == "typed" && session.stage in setOf("reteach2", "retyped", "practice", "summary"))
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (active) MaterialTheme.colorScheme.primary else TutorTheme.colors.surface2,
                                modifier = Modifier.clickable { vm.goTeacherStage(st) },
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else TutorTheme.colors.muted,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Main Stage Content
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (session.stage) {
                "diag" -> {
                    val diag = ui.curriculum.diagnostic
                    val item = diag.getOrNull(session.diagAt)
                    val q = item?.let { ui.curriculum.quiz.getOrNull(it.quizIndex) }
                    if (q != null) {
                        item {
                            Text("Question ${session.diagAt + 1} of ${diag.size}", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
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
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { vm.advanceDiagnostic() },
                                    enabled = session.pickedOption != null,
                                    modifier = Modifier.weight(1f),
                                ) { Text("Confirm") }
                                OutlinedButton(
                                    onClick = {
                                        vm.pickTeacherOption(-1)
                                        vm.advanceDiagnostic()
                                    },
                                ) { Text("Skip / Unsure") }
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
                                Text("Starting Map Ready", style = MaterialTheme.typography.headlineSmall)
                                Text(
                                    text = "Calibrated ${session.diagScore} / ${ui.curriculum.diagnostic.size}",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "Your study order is personalized so you strengthen core pillars first and breeze past what you already know.",
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Button(onClick = { vm.exitTeacher() }) { Text("Open My Study Plan") }
                            }
                        }
                    }
                }

                // CHAPTER 1: Pure Video-Mode Whiteboard Intro (100% clean English text; Indian spoken voice when ON!)
                "intro" -> {
                    item {
                        val useCaseDisplay = topic.useCaseEn.ifBlank { topic.goal }
                        val useCaseSpeak = if (hinglish && topic.useCaseSpeechHi.isNotBlank()) topic.useCaseSpeechHi else useCaseDisplay
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (ui.chalkMode) Color(0xFF0E1F1B) else Color(0xFFFCFBF7),
                            border = BorderStroke(1.2.dp, if (ui.chalkMode) Color(0xFF285046) else Color(0xFFDCD8CC)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            val ink = if (ui.chalkMode) Color(0xFFF2F7F5) else Color(0xFF172126)
                            val accent = if (ui.chalkMode) Color(0xFF34D399) else Color(0xFF0C5B4C)
                            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("CHAPTER 1 · CONTEXT & REAL-WORLD USE CASE", style = MaterialTheme.typography.labelSmall, color = accent)
                                Text(topic.title, style = MaterialTheme.typography.headlineSmall, color = ink)
                                RichFormattedText(raw = useCaseDisplay, textColor = ink)
                                if (topic.linkedDsa.isNotEmpty()) {
                                    Text(
                                        text = "DSA Implementations covered: ${topic.linkedDsa.joinToString(" · ")}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = accent,
                                    )
                                }
                                HorizontalDivider(color = accent.copy(alpha = 0.25f))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Button(onClick = { vm.speak(useCaseSpeak) }) {
                                        Icon(AppIcons.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Listen to Intro")
                                    }
                                    val isPrepared = topic.id in ui.preparedTopicIds
                                    val qcScore = ui.preparedAuditScores[topic.id]
                                    OutlinedButton(onClick = { vm.prepareDeepMasterclass(topic, forceRefresh = false) }) {
                                        Icon(AppIcons.Bolt, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = when {
                                                ui.prepActive -> ui.prepStatusLabel.ifBlank { "Preparing ${ui.prepDone}/${ui.prepTotal}" }
                                                isPrepared && qcScore != null -> "Ready Offline · QC $qcScore/100"
                                                isPrepared -> "Masterclass Ready Offline"
                                                else -> "Prepare Deep Lesson"
                                            },
                                            color = ink,
                                        )
                                    }
                                    if (isPrepared && !ui.prepActive) {
                                        OutlinedButton(onClick = { vm.prepareDeepMasterclass(topic, forceRefresh = true) }) {
                                            Icon(AppIcons.Refresh, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(5.dp))
                                            Text("Refresh Lesson", color = ink)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { vm.goTeacherStage("teach1") },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(AppIcons.Play, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Start Interactive Whiteboard Lesson")
                        }
                    }
                }

                // CHAPTER 2: MAX-SPACE Live Marker-Drawing Whiteboard!
                "teach1" -> {
                    item {
                        WhiteboardPlayer(
                            spec = topic.animation,
                            hinglish = hinglish,
                            chalkMode = ui.chalkMode,
                            narrateEnabled = ui.narrateEnabled,
                            speechRate = ui.progress.speechRate,
                            prepActive = ui.prepActive,
                            prepDone = ui.prepDone,
                            prepTotal = ui.prepTotal,
                            externalPaused = ui.fullscreenSpec != null,
                            autoPlayOnStart = false,
                            initialFrameIndex = ui.fullscreenFrameIndex,
                            onFrameChange = { vm.setFullscreenFrameIndex(it) },
                            doubtBusy = ui.boardDoubtBusy,
                            doubtReply = ui.boardDoubtReply,
                            onAskDoubt = { cap, items, q -> vm.askWhiteboardDoubt(cap, items, q) },
                            onClearDoubt = { vm.clearWhiteboardDoubt() },
                            onRequestDoubtMic = { cb -> onRequestMic("board_doubt", cb) },
                            onToggleChalk = { vm.toggleChalkMode() },
                            onToggleNarrate = { vm.toggleNarrate() },
                            onCycleSpeed = { vm.cycleSpeechRate() },
                            onToggleFullscreen = { vm.openFullscreenBoard(topic.animation) },
                            onPrepareLesson = { vm.prepareLessonAudio(allDeterministicSlides) },
                            onSpeak = { txt, done -> vm.speak(txt, onDone = done) },
                            onStopSpeaking = { vm.stopSpeaking() },
                        )

                        Spacer(Modifier.height(10.dp))

                        // Collapsible Step 1 Notes so Whiteboard owns maximum screen space!
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showStep1Notes = !showStep1Notes },
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(topic.step1.title, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (showStep1Notes) "Hide Notes" else "Read Notes",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                if (showStep1Notes) {
                                    val body = topic.step1.body.ifBlank { topic.step1.hinglish }
                                    RichFormattedText(raw = body)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = { vm.speak(body) }) { Text("Listen") }
                                        TextButton(onClick = { vm.stopSpeaking() }) { Text("Stop") }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { vm.goTeacherStage("check1") },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("I Followed — Test My Understanding")
                        }
                    }
                }

                "check1" -> {
                    item {
                        TeacherMcqCard(
                            badge = "CHAPTER 3 · KNOWLEDGE CHECK",
                            question = topic.check.question,
                            options = topic.check.options,
                            correctIndex = topic.check.correctIndex,
                            explanation = topic.check.explanation,
                            picked = session.pickedOption,
                            onListen = { vm.speak("${topic.check.question}. ${topic.check.explanation}") },
                            onStop = { vm.stopSpeaking() },
                            onPick = { vm.pickTeacherOption(it) },
                            onContinue = { vm.afterCheck1() },
                        )
                    }
                }

                "harder1" -> {
                    item {
                        TeacherMcqCard(
                            badge = "INTERVIEW STRETCH FOLLOW-UP",
                            question = topic.check.harder.question,
                            options = topic.check.harder.options,
                            correctIndex = topic.check.harder.correctIndex,
                            explanation = topic.check.harder.explanation,
                            picked = session.pickedOption,
                            onListen = { vm.speak(topic.check.harder.question) },
                            onStop = { vm.stopSpeaking() },
                            onPick = { vm.pickTeacherOption(it) },
                            onContinue = { vm.afterHarder1() },
                        )
                    }
                }

                "reteach1" -> {
                    item {
                        WhiteboardPlayer(
                            spec = topic.check.altAnimation,
                            hinglish = hinglish,
                            chalkMode = ui.chalkMode,
                            narrateEnabled = ui.narrateEnabled,
                            speechRate = ui.progress.speechRate,
                            prepActive = ui.prepActive,
                            prepDone = ui.prepDone,
                            prepTotal = ui.prepTotal,
                            externalPaused = ui.fullscreenSpec != null,
                            initialFrameIndex = ui.fullscreenFrameIndex,
                            onFrameChange = { vm.setFullscreenFrameIndex(it) },
                            doubtBusy = ui.boardDoubtBusy,
                            doubtReply = ui.boardDoubtReply,
                            onAskDoubt = { cap, items, q -> vm.askWhiteboardDoubt(cap, items, q) },
                            onClearDoubt = { vm.clearWhiteboardDoubt() },
                            onRequestDoubtMic = { cb -> onRequestMic("board_doubt", cb) },
                            onToggleChalk = { vm.toggleChalkMode() },
                            onToggleNarrate = { vm.toggleNarrate() },
                            onCycleSpeed = { vm.cycleSpeechRate() },
                            onToggleFullscreen = { vm.openFullscreenBoard(topic.check.altAnimation) },
                            onPrepareLesson = { slides -> vm.prepareLessonAudio(slides) },
                            onSpeak = { txt, done -> vm.speak(txt, onDone = done) },
                            onStopSpeaking = { vm.stopSpeaking() },
                        )
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(topic.check.altTitle, style = MaterialTheme.typography.titleMedium)
                                val altTxt = if (hinglish && topic.check.altBodyHi.isNotBlank()) topic.check.altBodyHi else topic.check.altBody
                                Text(altTxt, style = MaterialTheme.typography.bodyLarge)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { vm.speak(altTxt) }) { Text("Listen") }
                                    TextButton(onClick = { vm.stopSpeaking() }) { Text("Stop") }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = { vm.goTeacherStage("recheck1") }, modifier = Modifier.fillMaxWidth()) {
                            Text("Got the New Example — Re-Check Me")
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
                            onListen = { vm.speak(topic.check.retry.question) },
                            onStop = { vm.stopSpeaking() },
                            onPick = { vm.pickTeacherOption(it) },
                            onContinue = { vm.afterRecheck1() },
                        )
                    }
                }

                "simple1" -> {
                    item {
                        val simpleTxt = if (hinglish && topic.check.simpleHi.isNotBlank()) topic.check.simpleHi else topic.check.simple
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = TutorTheme.colors.goldContainer,
                            border = BorderStroke(1.dp, TutorTheme.colors.gold),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("CORE MEMORY ANCHOR", style = MaterialTheme.typography.labelSmall, color = TutorTheme.colors.goldInk)
                                Text(simpleTxt, style = MaterialTheme.typography.bodyLarge, color = TutorTheme.colors.goldInk)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { vm.speak(simpleTxt) }) { Text("Listen") }
                                    Button(onClick = { vm.goTeacherStage("teach2") }) { Text("Continue to Java & DSA") }
                                }
                            }
                        }
                    }
                }

                // CHAPTER 4: Java Implementation, Complexity (after intuition!), & Linked DSA Problems
                "teach2" -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("CHAPTER 4 · JAVA & PRODUCTION DEPTH", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(topic.step2.title, style = MaterialTheme.typography.titleLarge)
                                val body = topic.step2.body.ifBlank { topic.step2.hinglish }
                                RichFormattedText(raw = body)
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
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { vm.speak(body) }) { Text("Listen") }
                                    TextButton(onClick = { vm.stopSpeaking() }) { Text("Stop") }
                                }
                            }
                        }

                        if (topic.linkedDsa.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("DSA IMPLEMENTATIONS FOR THIS TOPIC", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    topic.linkedDsa.forEach { dsaQ ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(dsaQ, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                if (JavaWalkthroughCatalog.forQuestion(dsaQ) != null) {
                                                    TextButton(onClick = { vm.openJavaWalkthrough(dsaQ) }) { Text("Live Java") }
                                                }
                                                TextButton(onClick = { vm.openPaperScannerFor(dsaQ) }) { Text("Scan") }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { vm.goTeacherStage("typed") }, modifier = Modifier.fillMaxWidth()) {
                            Text("Continue to Chapter 5 — Explain in Your Own Words")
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
                                Text("CHAPTER 5 · SPEAK / TYPE INTERVIEW CHECK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(prompt, style = MaterialTheme.typography.titleMedium)
                                OutlinedTextField(
                                    value = session.typedText,
                                    onValueChange = { vm.updateTeacherTypedText(it) },
                                    label = { Text("Explain clearly as you would to an interviewer...") },
                                    minLines = 4,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Button(onClick = { vm.evaluateTypedRubric(false) }) { Text("Check Answer") }
                                    OutlinedButton(
                                        onClick = {
                                            onRequestMic("teacher_typed") { spoken -> vm.updateTeacherTypedText(spoken) }
                                        },
                                    ) {
                                        Icon(AppIcons.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text(if (ui.isListening && ui.listeningTarget == "teacher_typed") "Stop Mic" else "Speak")
                                    }
                                    TextButton(onClick = { vm.evaluateTypedRubric(true) }) { Text("Not sure") }
                                }

                                session.typedEval?.let { ev ->
                                    HorizontalDivider()
                                    Text(
                                        text = "Rubric Score: ${ev.hits}/${ev.total} (${if (ev.passed) "Passed" else "Needs refinement"})",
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
                                        Button(onClick = { vm.afterTypedStage() }) { Text("Continue") }
                                        OutlinedButton(
                                            onClick = { vm.requestAiRubricCritique() },
                                            enabled = !session.aiCritiqueBusy,
                                        ) {
                                            Text(if (session.aiCritiqueBusy) "Grading..." else "AI Critique")
                                        }
                                    }
                                    if (session.aiCritique.isNotBlank()) {
                                        RichFormattedText(raw = session.aiCritique, baseStyle = MaterialTheme.typography.bodyMedium)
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
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { vm.speak(topic.typed.altExample) }) { Text("Listen") }
                                    Button(onClick = { vm.goTeacherStage("retyped") }) { Text("Try Explaining Again") }
                                }
                            }
                        }
                    }
                }

                "practice" -> {
                    item {
                        val linkedDay = ui.curriculum.allDays.firstOrNull { it.id == topic.day }
                        val q = topic.linkedDsa.firstOrNull() ?: linkedDay?.dsa?.firstOrNull() ?: "Two Sum"
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("APPLY IT NOW", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text("Linked Drill: $q", style = MaterialTheme.typography.titleLarge)
                                Text("Write your Java solution on paper and scan it with Red-Pen Review, or finish the session to update your Competency Graph.", style = MaterialTheme.typography.bodyMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { vm.goTeacherStage("summary") }) { Text("Finish & Save Mastery") }
                                    OutlinedButton(onClick = {
                                        vm.goTeacherStage("summary")
                                        vm.openPaperScannerFor(q)
                                    }) { Text("Scan Paper") }
                                }
                            }
                        }
                    }
                }

                else -> {
                    item {
                        val m = AdaptiveEngine.masteryOf(ui.progress, topic.id)
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("SESSION SAVED", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(topic.title, style = MaterialTheme.typography.headlineSmall)
                                Text(
                                    text = "Mastery: ${m.score}% · ${AdaptiveEngine.statusLabel(m)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "Next review due: ${m.due.ifBlank { "scheduled" }}. Competency Intelligence Graph updated.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TutorTheme.colors.muted,
                                )
                                Button(onClick = { vm.exitTeacher() }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Back to Study Plan")
                                }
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
    onListen: () -> Unit,
    onStop: () -> Unit,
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(badge, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onListen) { Text("Listen") }
                    TextButton(onClick = onStop) { Text("Stop") }
                }
            }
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
                        text = (if (picked == correctIndex) "Correct — " else "Not quite — ") + explanation,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp),
                    )
                }
                Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) { Text("Continue") }
            }
        }
    }
}

@Composable
private fun CoursePlanScreen(
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
) {
    val defaultWeek = remember(ui.progress, ui.curriculum) {
        val nextId = AdaptiveEngine.nextUnfinishedDayId(ui.progress, ui.curriculum.allDays.size.coerceAtLeast(1))
        (nextId / 7 + 1).coerceIn(1, ui.curriculum.weeks.size.coerceAtLeast(1))
    }
    var selectedWeek by remember { mutableIntStateOf(defaultWeek) }
    var confirmReset by remember { mutableStateOf(false) }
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
                    Icon(AppIcons.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Hub")
                }
                Text("56-Day Roadmap", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { confirmReset = true }) { Text("Reset") }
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
                    val wDone = w.days.count { ui.progress.done[it.id.toString()] == true }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (sel) MaterialTheme.colorScheme.primary else TutorTheme.colors.hairline),
                        modifier = Modifier.clickable { selectedWeek = w.weekNumber },
                    ) {
                        Text(
                            text = "W${w.weekNumber} ($wDone/${w.days.size})",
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
                                text = if (done) "Done" else "D${day.day}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (done) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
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
                        Icon(AppIcons.ChevronRight, contentDescription = null, tint = TutorTheme.colors.muted, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset 56-Day Roadmap?") },
            text = { Text("Clears completed day checkmarks, checklists, and day notes.") },
            confirmButton = {
                Button(onClick = {
                    vm.resetCourseDaysProgress()
                    confirmReset = false
                }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text("Cancel") }
            },
        )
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
            "Produce today's output: ${day.output}",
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
                OutlinedButton(onClick = { vm.closeCourseDay() }) {
                    Icon(AppIcons.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Back")
                }
                Button(onClick = { vm.startTeacherForDay(day.id) }) { Text("Open Video Lesson") }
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
                    Icon(AppIcons.BookOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Read \"${link.title}\" in App")
                }
            }
        }

        item { Text("Today's DSA Problems", style = MaterialTheme.typography.titleMedium) }
        items(day.dsa) { q -> DsaProblemCard(question = q, ui = ui, vm = vm) }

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
                label = { Text("Your Week ${day.week} · Day ${day.day} notes") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { vm.saveDayNote(day.id, noteDraft) }) { Text("Save Notes") }
                Button(onClick = { vm.toggleDayDone(day.id) }) {
                    Text(if (done) "Day Complete" else "Mark Day Complete")
                }
            }
        }
    }
}

@Composable
private fun WhiteboardsGalleryScreen(
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
    onRequestMic: (String, (String) -> Unit) -> Unit,
) {
    val allGalleryTopics = remember(ui.curriculum.topics, ui.customTopics) { ui.customTopics + ui.curriculum.topics }
    val activeTopic = ui.galleryTopicId?.let { id -> allGalleryTopics.firstOrNull { it.id == id } }

    if (activeTopic != null) {
        val activeSpec = if (ui.galleryAlt) activeTopic.check.altAnimation else activeTopic.animation
        Column(modifier = Modifier.fillMaxSize()) {
            // Ultra-slim header so Whiteboard fills maximum height!
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = { vm.openGalleryTopic(null) }) {
                        Icon(AppIcons.ArrowBack, contentDescription = "Back", modifier = Modifier.size(22.dp))
                    }
                    Text(activeTopic.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(onClick = { vm.toggleGalleryAlt() }) {
                    Text(if (ui.galleryAlt) "Primary" else "Alternate")
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
            ) {
                WhiteboardPlayer(
                    spec = activeSpec,
                    hinglish = ui.progress.hinglish,
                    chalkMode = ui.chalkMode,
                    narrateEnabled = ui.narrateEnabled,
                    speechRate = ui.progress.speechRate,
                    prepActive = ui.prepActive,
                    prepDone = ui.prepDone,
                    prepTotal = ui.prepTotal,
                    isFullscreen = false,
                    externalPaused = ui.fullscreenSpec != null,
                    initialFrameIndex = ui.fullscreenFrameIndex,
                    onFrameChange = { vm.setFullscreenFrameIndex(it) },
                    doubtBusy = ui.boardDoubtBusy,
                    doubtReply = ui.boardDoubtReply,
                    onAskDoubt = { cap, items, q -> vm.askWhiteboardDoubt(cap, items, q) },
                    onClearDoubt = { vm.clearWhiteboardDoubt() },
                    onRequestDoubtMic = { cb -> onRequestMic("board_doubt", cb) },
                    onToggleChalk = { vm.toggleChalkMode() },
                    onToggleNarrate = { vm.toggleNarrate() },
                    onCycleSpeed = { vm.cycleSpeechRate() },
                    onToggleFullscreen = { vm.openFullscreenBoard(activeSpec) },
                    onPrepareLesson = { slides -> vm.prepareLessonAudio(slides) },
                    onSpeak = { txt, done -> vm.speak(txt, onDone = done) },
                    onStopSpeaking = { vm.stopSpeaking() },
                )
            }
        }
        return
    }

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
                    Icon(AppIcons.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Hub")
                }
                Text("Whiteboards (${allGalleryTopics.size * 2})", style = MaterialTheme.typography.titleLarge)
            }
        }
        items(allGalleryTopics, key = { it.id }) { topic ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, TutorTheme.colors.hairline),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { vm.openGalleryTopic(topic.id) },
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(AppIcons.Chalkboard, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(topic.pillar.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(topic.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${topic.animation.title} (${topic.animation.frames.size} slides) + Alternate",
                            style = MaterialTheme.typography.bodySmall,
                            color = TutorTheme.colors.muted,
                        )
                    }
                    Icon(AppIcons.ChevronRight, contentDescription = null, tint = TutorTheme.colors.muted, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
