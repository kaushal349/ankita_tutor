package com.ankitatutor.android.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaPlayer
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.ankitatutor.android.data.ai.AiTutorClient
import com.ankitatutor.android.data.ai.RefinedFeedback
import com.ankitatutor.android.data.model.AiKeyConfig
import com.ankitatutor.android.data.model.AnimationSpec
import com.ankitatutor.android.data.model.AnnotatedPaperReview
import com.ankitatutor.android.data.model.ChatMessage
import com.ankitatutor.android.data.model.CurriculumData
import com.ankitatutor.android.data.model.DiagnosticResult
import com.ankitatutor.android.data.model.GradedScanSummary
import com.ankitatutor.android.data.model.TeacherTopic
import com.ankitatutor.android.data.model.UserProgress
import com.ankitatutor.android.data.repository.TutorRepository
import com.ankitatutor.android.data.storage.CloudSyncState
import com.ankitatutor.android.data.storage.GoogleDriveSyncManager
import com.ankitatutor.android.data.storage.SecureKeyStore
import com.ankitatutor.android.domain.AdaptiveEngine
import com.ankitatutor.android.domain.InterviewTimerPresets
import com.ankitatutor.android.domain.JavaWalkthroughCatalog
import com.ankitatutor.android.domain.TypedEvaluation
import com.ankitatutor.android.notifications.BackgroundWorkScheduler
import com.ankitatutor.android.notifications.DriveSyncWorker
import com.ankitatutor.android.notifications.MasterclassPrepWorker
import com.ankitatutor.android.notifications.StudyReminderScheduler
import com.ankitatutor.android.ui.theme.AppThemeId
import com.ankitatutor.android.voice.VoiceCoachManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant

enum class MainTab { LEARN, PRACTICE, AI, PROGRESS }
enum class LearnView { HUB, PLAN, GALLERY }
enum class PracticeSubTab { SCAN, VOICE, FLASH, QUIZ, BANK, PLAYBOOKS }

data class TeacherSessionState(
    val topic: TeacherTopic,
    val stage: String = "intro", // diag, diagDone, intro, teach1, check1, harder1, reteach1, recheck1, simple1, teach2, typed, reteach2, retyped, practice, summary
    val diagAt: Int = 0,
    val diagScore: Int = 0,
    val pickedOption: Int? = null,
    val check1Outcome: String = "",
    val typedOutcome: String = "",
    val harderCorrect: Int = 0,
    val typedText: String = "",
    val typedEval: TypedEvaluation? = null,
    val aiCritique: String = "",
    val aiCritiqueBusy: Boolean = false,
    val saved: Boolean = false,
)

data class LiveCodeUiState(
    val walkthroughId: String = "two_sum",
    val stepIndex: Int = 0,
    val playing: Boolean = false,
    val answers: Map<String, Int> = emptyMap(),
)

data class PaperScanUiState(
    val question: String = "Two Sum",
    val bitmap: Bitmap? = null,
    val base64Jpeg: String = "",
    val showPenMarks: Boolean = true,
    val busy: Boolean = false,
    val result: AnnotatedPaperReview? = null,
    val complexityAnswer: String = "",
    val complexityBusy: Boolean = false,
    val complexityFeedback: String = "",
    val complexityVerified: Boolean = false,
    val followupDraft: String = "",
    val followupBusy: Boolean = false,
    val followupReply: String = "",
    val error: String = "",
)

data class ArticleReaderUiState(
    val open: Boolean = false,
    val title: String = "",
    val url: String = "",
    val busy: Boolean = false,
    val text: String = "",
    val provider: String = "",
    val error: String = "",
)

data class QuizUiState(
    val order: List<Int> = emptyList(),
    val at: Int = 0,
    val score: Int = 0,
    val picked: Int = -1,
)

data class FeedbackUiState(
    val open: Boolean = false,
    val rawTranscript: String = "",
    val refining: Boolean = false,
    val refined: RefinedFeedback? = null,
    val uploading: Boolean = false,
    val uploadedUrl: String = "",
    val error: String = "",
)

data class PrepBoardUiState(
    val loaded: Boolean = false,
    val curriculum: CurriculumData = CurriculumData(),
    val progress: UserProgress = UserProgress(),
    val keyConfig: AiKeyConfig = AiKeyConfig(),
    val appTheme: AppThemeId = AppThemeId.EMERALD_LIGHT,
    val tab: MainTab = MainTab.LEARN,
    val learnView: LearnView = LearnView.HUB,
    val openDayId: Int? = null,
    val galleryTopicId: String? = null,
    val galleryAlt: Boolean = false,
    val teacher: TeacherSessionState? = null,
    val liveCode: LiveCodeUiState = LiveCodeUiState(),
    val chalkMode: Boolean = false,
    val narrateEnabled: Boolean = true,
    val prepActive: Boolean = false,
    val prepDone: Int = 0,
    val prepTotal: Int = 0,
    val prepStatusLabel: String = "",
    val preparedTopicIds: Set<String> = emptySet(),
    val preparedAuditScores: Map<String, Int> = emptyMap(),
    val customTopics: List<TeacherTopic> = emptyList(),
    val ttsCacheCount: Int = 0,
    val practiceSub: PracticeSubTab = PracticeSubTab.SCAN,
    val paperScan: PaperScanUiState = PaperScanUiState(),
    val timerPresetId: String = "pitch_90",
    val timerElapsed: Int = 0,
    val timerRunning: Boolean = false,
    val voiceTranscript: String = "",
    val isListening: Boolean = false,
    val listeningTarget: String? = null,
    val flashCategory: String = "All",
    val flashIndex: Int = 0,
    val flashFlipped: Boolean = false,
    val flashOrder: List<Int> = emptyList(),
    val quiz: QuizUiState? = null,
    val bankQuery: String = "",
    val dsaHintLevels: Map<String, Int> = emptyMap(),
    val dsaDoubtOpen: Set<String> = emptySet(),
    val dsaDoubtDrafts: Map<String, String> = emptyMap(),
    val dsaDoubtReplies: Map<String, String> = emptyMap(),
    val dsaDoubtBusy: Set<String> = emptySet(),
    val chatDraft: String = "",
    val chatBusy: Boolean = false,
    val chatError: String = "",
    val showKeySettings: Boolean = false,
    val showThemeSheet: Boolean = false,
    val showVoiceSheet: Boolean = false,
    val fullscreenSpec: AnimationSpec? = null,
    val fullscreenFrameIndex: Int = 0,
    val boardDoubtBusy: Boolean = false,
    val boardDoubtReply: String = "",
    val cloudSync: CloudSyncState = CloudSyncState(),
    val cloudSyncBusy: Boolean = false,
    val feedback: FeedbackUiState = FeedbackUiState(),
    val articleReader: ArticleReaderUiState = ArticleReaderUiState(),
    val toastMessage: String? = null,
    val allDsaQuestions: List<String> = emptyList(),
)

class PrepBoardViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = TutorRepository(application)
    private val keyStore = SecureKeyStore(application)
    private val driveSync = GoogleDriveSyncManager(application)
    private val aiClient = AiTutorClient(cacheDir = application.cacheDir)
    val voiceCoach = VoiceCoachManager(application)

    private val _ui = MutableStateFlow(PrepBoardUiState())
    val ui: StateFlow<PrepBoardUiState> = _ui.asStateFlow()

    private var timerJob: Job? = null
    private var liveCodeJob: Job? = null
    private var prepJob: Job? = null
    private var speechJob: Job? = null
    private var driveAutoSyncJob: Job? = null
    private var lastHandledPrepWorkId: java.util.UUID? = null
    private var lastHandledDriveWorkId: java.util.UUID? = null
    private var sawRunningPrepWork = false
    private var mediaPlayer: MediaPlayer? = null
    private var speechSeq = 0
    private val progressWriteMutex = Mutex()
    private val articleCache = mutableMapOf<String, Pair<String, String>>()

    init {
        viewModelScope.launch {
            val curriculum = runCatching { repository.loadCurriculum() }.getOrDefault(CurriculumData())
            val progress = runCatching { repository.loadProgress() }.getOrDefault(UserProgress())
            val keys = withContext(Dispatchers.IO) { runCatching { keyStore.load() }.getOrDefault(AiKeyConfig()) }
            val syncState = withContext(Dispatchers.IO) { runCatching { driveSync.loadState() }.getOrDefault(CloudSyncState()) }
            val cacheCount = withContext(Dispatchers.IO) { aiClient.ttsCacheCount() }
            val preparedAll = runCatching { repository.loadAllPreparedLessons() }.getOrDefault(emptyList())
            val preparedIds = preparedAll.map { it.id }.toSet()
            val builtInIds = curriculum.topics.map { it.id }.toSet()
            val customOnly = preparedAll.filter { it.id !in builtInIds }
            val dsaQs = curriculum.allDays
                .flatMap { it.dsa }
                .distinct()
                .filterNot {
                    Regex("timed|mock|unseen|weakest|full loop|sql|back-to-back", RegexOption.IGNORE_CASE)
                        .containsMatchIn(it)
                }
            val defaultPaperQ = dsaQs.firstOrNull { it.equals("Two Sum", ignoreCase = true) }
                ?: dsaQs.firstOrNull()
                ?: "Two Sum"
            val systemDark = (getApplication<Application>().resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            val resolvedTheme = if (progress.themeMode.equals("SYSTEM", ignoreCase = true)) {
                if (systemDark) AppThemeId.EMERALD_DARK else AppThemeId.EMERALD_LIGHT
            } else {
                AppThemeId.fromKey(progress.themeMode)
            }
            _ui.update {
                it.copy(
                    loaded = true,
                    curriculum = curriculum,
                    progress = progress,
                    keyConfig = keys,
                    appTheme = resolvedTheme,
                    flashOrder = curriculum.flashcards.map { f -> f.id },
                    allDsaQuestions = dsaQs,
                    ttsCacheCount = cacheCount,
                    preparedTopicIds = preparedIds,
                    customTopics = customOnly,
                    cloudSync = syncState,
                    paperScan = it.paperScan.copy(question = defaultPaperQ),
                )
            }
            // Hands-free startup auto-sync: pull progress + auto-restore backed-up API keys from Google Drive
            if (syncState.hasDriveLink && syncState.autoSyncEnabled) {
                syncWithGoogleDriveNow(silent = true)
            }
            observeBackgroundPrepWork()
            observeBackgroundDriveSync()
        }
    }

    private fun observeBackgroundDriveSync() {
        viewModelScope.launch {
            WorkManager.getInstance(getApplication())
                .getWorkInfosForUniqueWorkFlow(BackgroundWorkScheduler.DRIVE_SYNC_WORK_NAME)
                .collect { infos ->
                    val info = infos.firstOrNull { it.state == WorkInfo.State.SUCCEEDED } ?: return@collect
                    if (lastHandledDriveWorkId == info.id) return@collect
                    lastHandledDriveWorkId = info.id
                    val ts = info.outputData.getString(DriveSyncWorker.KEY_LAST_SYNC).orEmpty()
                    val pulledRemote = info.outputData.getBoolean(DriveSyncWorker.KEY_PULLED_REMOTE, false)
                    if (ts.isNotBlank()) {
                        _ui.update { it.copy(cloudSync = it.cloudSync.copy(lastSyncedIso = ts)) }
                    }
                    if (pulledRemote && !driveSync.isPendingAuthoritativePush()) {
                        val diskProgress = runCatching { repository.loadProgressReadOnly() }.getOrNull()
                        val diskKeys = withContext(Dispatchers.IO) { runCatching { keyStore.load() }.getOrNull() }
                        _ui.update { st ->
                            val mergedProgress = if (diskProgress != null) {
                                AdaptiveEngine.mergeProgress(st.progress, diskProgress)
                            } else {
                                st.progress
                            }
                            val nextKeys = if (diskKeys != null && !st.keyConfig.hasAnyKey && st.keyConfig.githubToken.isBlank() &&
                                (diskKeys.hasAnyKey || diskKeys.githubToken.isNotBlank())
                            ) {
                                diskKeys
                            } else {
                                st.keyConfig
                            }
                            st.copy(progress = mergedProgress, keyConfig = nextKeys)
                        }
                    }
                }
        }
    }

    private fun observeBackgroundPrepWork() {
        viewModelScope.launch {
            WorkManager.getInstance(getApplication())
                .getWorkInfosForUniqueWorkFlow(BackgroundWorkScheduler.PREP_WORK_NAME)
                .collect { infos ->
                    val info = infos.firstOrNull { !it.state.isFinished } ?: infos.firstOrNull() ?: return@collect
                    when (info.state) {
                        WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED -> {
                            sawRunningPrepWork = true
                            val status = info.progress.getString(MasterclassPrepWorker.KEY_STATUS)
                                .orEmpty()
                                .ifBlank { "Running in background (safe to lock screen)..." }
                            val done = info.progress.getInt(MasterclassPrepWorker.KEY_DONE, 0)
                            val total = info.progress.getInt(MasterclassPrepWorker.KEY_TOTAL, 10).coerceAtLeast(1)
                            _ui.update {
                                it.copy(
                                    prepActive = true,
                                    prepDone = done,
                                    prepTotal = total,
                                    prepStatusLabel = status,
                                )
                            }
                        }
                        WorkInfo.State.SUCCEEDED -> {
                            if (lastHandledPrepWorkId != info.id) {
                                lastHandledPrepWorkId = info.id
                                val topicId = info.outputData.getString(MasterclassPrepWorker.KEY_TOPIC_ID).orEmpty()
                                val score = info.outputData.getInt(MasterclassPrepWorker.KEY_AUDIT_SCORE, 92)
                                val preparedAll = runCatching { repository.loadAllPreparedLessons() }.getOrDefault(emptyList())
                                val preparedIds = preparedAll.map { it.id }.toSet()
                                val builtInIds = _ui.value.curriculum.topics.map { it.id }.toSet()
                                val customOnly = preparedAll.filter { it.id !in builtInIds }
                                val updatedTopic = preparedAll.firstOrNull { it.id == topicId }
                                val cnt = withContext(Dispatchers.IO) { aiClient.ttsCacheCount() }
                                _ui.update { st ->
                                    val cur = st.teacher
                                    st.copy(
                                        prepActive = false,
                                        prepStatusLabel = "",
                                        ttsCacheCount = cnt,
                                        preparedTopicIds = preparedIds,
                                        customTopics = (customOnly + st.customTopics.filter { c -> customOnly.none { it.id == c.id } }),
                                        preparedAuditScores = if (topicId.isNotBlank()) st.preparedAuditScores + (topicId to score) else st.preparedAuditScores,
                                        teacher = if (cur != null && updatedTopic != null && cur.topic.id == updatedTopic.id) {
                                            cur.copy(topic = updatedTopic)
                                        } else {
                                            cur
                                        },
                                    )
                                }
                                if (sawRunningPrepWork) {
                                    sawRunningPrepWork = false
                                    showToast("Masterclass ready offline (QC $score/100)!")
                                }
                            } else if (_ui.value.prepActive) {
                                _ui.update { it.copy(prepActive = false, prepStatusLabel = "") }
                            }
                        }
                        WorkInfo.State.FAILED -> {
                            val err = info.outputData.getString(MasterclassPrepWorker.KEY_ERROR).orEmpty()
                            _ui.update { it.copy(prepActive = false, prepStatusLabel = "") }
                            if (sawRunningPrepWork && lastHandledPrepWorkId != info.id) {
                                lastHandledPrepWorkId = info.id
                                sawRunningPrepWork = false
                                if (err.isNotBlank()) showToast(err)
                            }
                        }
                        WorkInfo.State.CANCELLED -> {
                            sawRunningPrepWork = false
                            _ui.update { it.copy(prepActive = false, prepStatusLabel = "") }
                        }
                    }
                }
        }
    }

    fun showToast(msg: String) {
        _ui.update { it.copy(toastMessage = msg) }
        viewModelScope.launch {
            delay(2800)
            _ui.update { if (it.toastMessage == msg) it.copy(toastMessage = null) else it }
        }
    }

    private fun updateProgress(pushOnly: Boolean = false, transform: (UserProgress) -> UserProgress) {
        _ui.update { it.copy(progress = transform(it.progress)) }
        viewModelScope.launch {
            progressWriteMutex.withLock {
                repository.saveProgress(_ui.value.progress)
            }
            scheduleDriveAutoSync(pushOnly = pushOnly)
        }
    }

    private fun scheduleDriveAutoSync(pushOnly: Boolean = false) {
        val sync = _ui.value.cloudSync
        if (!sync.hasDriveLink) return
        if (pushOnly) {
            driveSync.markPendingAuthoritativePush()
        }
        if (!sync.autoSyncEnabled) return
        // Single serialized background writer via WorkManager (2s debounce, NetworkType.CONNECTED, exponential backoff)
        // — zero race with ViewModel!
        BackgroundWorkScheduler.enqueueDriveSync(getApplication(), pushOnly = pushOnly, delaySeconds = if (pushOnly) 0L else 2L)
    }

    fun openFullscreenBoard(spec: AnimationSpec, startFrame: Int = _ui.value.fullscreenFrameIndex) {
        stopSpeaking()
        _ui.update { it.copy(fullscreenSpec = spec, fullscreenFrameIndex = startFrame.coerceAtLeast(0)) }
    }

    fun setFullscreenFrameIndex(idx: Int) {
        _ui.update { it.copy(fullscreenFrameIndex = idx.coerceAtLeast(0)) }
    }

    fun closeFullscreenBoard() {
        stopSpeaking()
        _ui.update { it.copy(fullscreenSpec = null) }
    }

    fun clearWhiteboardDoubt() {
        _ui.update { it.copy(boardDoubtReply = "", boardDoubtBusy = false) }
    }

    /**
     * Live Interactive Whiteboard "Raise Hand / Ask Doubt" handler.
     * Answers the learner's question strictly grounded in the current topic + paused whiteboard slide,
     * updates the Competency Intelligence Graph if a [GRAPH:...] tag is emitted, and speaks the answer aloud!
     */
    fun askWhiteboardDoubt(slideCaption: String, slideItems: List<String>, rawQuestion: String) {
        val q = rawQuestion.trim()
        if (q.isBlank() || _ui.value.boardDoubtBusy) return
        val st = _ui.value
        val topicTitle = st.teacher?.topic?.title ?: st.fullscreenSpec?.title ?: "this concept"
        _ui.update { it.copy(boardDoubtBusy = true, boardDoubtReply = "") }

        if (!st.keyConfig.hasAnyKey) {
            val offline = "Offline tip for **$topicTitle**: Look closely at the highlighted element(s) on this slide (`${slideItems.joinToString(", ")}`). " +
                "Check the invariant and preconditions before advancing. Add a free Gemini or Groq key in AI Settings for live interactive answers!"
            _ui.update { it.copy(boardDoubtBusy = false, boardDoubtReply = offline) }
            speak(offline)
            return
        }

        val ctx = aiClient.buildContextSummary(st.curriculum, st.progress, st.teacher?.topic, "whiteboard_live_doubt")
        val sys = aiClient.buildSystemPrompt(ctx, st.progress.hinglish)
        val prompt = """
            The learner paused the live interactive whiteboard class on "$topicTitle" to ask a doubt!
            Current slide caption: "$slideCaption"
            Visual elements currently drawn on the board: [${slideItems.joinToString(", ")}]

            Learner's doubt: "$q"

            Respond like a focused, warm Indian CS teacher who keeps the classroom syllabus on track:
            - If the doubt is directly about "$topicTitle" or this slide: answer clearly in 3-4 crisp sentences with a tiny concrete example (including any key precondition).
            - If the doubt asks about a separate side-topic (e.g. a different algorithm/concept): give a brief, helpful 2-sentence side-clarification (without going deep into that separate topic), mention that it has its own dedicated lesson, and smoothly bring the student back to "$topicTitle".
            - End with 1 short line ("Ready to resume Slide?").
        """.trimIndent()

        viewModelScope.launch {
            aiClient.sendChat(st.keyConfig, listOf(ChatMessage("user", prompt)), sys).onSuccess { reply ->
                val graphRegex = Regex("\\[GRAPH:axis=([a-z]+),\\s*delta=([+-]?\\d+),\\s*tag=([^\\]]+)\\]", RegexOption.IGNORE_CASE)
                val match = graphRegex.find(reply.text)
                val clean = reply.text.replace(graphRegex, "").trim()
                if (match != null) {
                    val axis = match.groupValues[1].lowercase().takeIf {
                        it in setOf("dsa", "complexity", "coding", "java", "data", "design")
                    } ?: "dsa"
                    val delta = (match.groupValues[2].toIntOrNull() ?: 0).coerceIn(-6, 8)
                    val tag = match.groupValues[3].trim().take(36)
                    if (delta != 0) {
                        recordCompetency(
                            axis = axis,
                            delta = delta,
                            strengths = if (delta > 0 && tag.isNotBlank()) listOf(tag) else emptyList(),
                            struggles = if (delta < 0 && tag.isNotBlank()) listOf(tag) else emptyList(),
                        )
                    }
                }
                _ui.update { it.copy(boardDoubtBusy = false, boardDoubtReply = clean) }
                if (_ui.value.narrateEnabled) speak(clean)
            }.onFailure { err ->
                _ui.update { it.copy(boardDoubtBusy = false, boardDoubtReply = "Could not reach AI mentor: ${err.message}") }
            }
        }
    }

    fun cycleSpeechRate() {
        val rates = listOf(0.85f, 1.0f, 1.15f, 1.3f)
        val cur = _ui.value.progress.speechRate
        val idx = rates.indexOfFirst { kotlin.math.abs(it - cur) < 0.05f }
        val next = rates[(idx + 1) % rates.size]
        updateProgress { it.copy(speechRate = next) }
        showToast("Voice speed: ${String.format("%.2f", next).trimEnd('0').trimEnd('.')}x")
    }

    fun setGoogleAccount(email: String) {
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) { driveSync.saveAccount(email) }
            _ui.update { it.copy(cloudSync = updated) }
            if (updated.hasDriveLink) {
                showToast("Signed in as $email — auto-syncing progress & keys...")
                syncWithGoogleDriveNow(silent = false)
            } else {
                showToast("Signed in as $email · Link Drive file once for automatic key & progress sync")
            }
        }
    }

    fun signOutGoogle() {
        driveAutoSyncJob?.cancel()
        BackgroundWorkScheduler.cancelDriveSync(getApplication())
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) { driveSync.signOut() }
            _ui.update { it.copy(cloudSync = updated) }
            showToast("Signed out of Google account & paused Drive sync")
        }
    }

    fun linkGoogleDriveUri(uri: Uri) {
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) { driveSync.linkDriveUri(uri) }
            _ui.update { it.copy(cloudSync = updated) }
            syncWithGoogleDriveNow()
        }
    }

    fun unlinkGoogleDrive() {
        driveAutoSyncJob?.cancel()
        BackgroundWorkScheduler.cancelDriveSync(getApplication())
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) { driveSync.unlinkDrive() }
            _ui.update { it.copy(cloudSync = updated) }
            showToast("Google Drive sync disconnected")
        }
    }

    fun syncWithGoogleDriveNow(silent: Boolean = false) {
        if (_ui.value.cloudSyncBusy) return
        _ui.update { it.copy(cloudSyncBusy = true) }
        viewModelScope.launch {
            GoogleDriveSyncManager.syncTransactionMutex.withLock {
                var restoredKeys = false
                val pushOnly = driveSync.isPendingAuthoritativePush()
                if (!pushOnly) {
                    // Pull & merge remote progress + auto-restore backed-up API keys ONLY when local keys are not yet configured
                    driveSync.readFromDrive().onSuccess { remoteRaw ->
                        if (remoteRaw.isNotBlank()) {
                            repository.parseAndMergeImport(_ui.value.progress, remoteRaw).onSuccess { merged ->
                                _ui.update { it.copy(progress = merged) }
                                progressWriteMutex.withLock { repository.saveProgress(merged) }
                            }
                            val cur = _ui.value.keyConfig
                            if (!cur.hasAnyKey && cur.githubToken.isBlank()) {
                                repository.extractCloudKeyBackup(remoteRaw)?.let { backup ->
                                    val restored = cur.copy(
                                        geminiKey = backup.geminiKey,
                                        groqKey = backup.groqKey,
                                        githubToken = backup.githubToken,
                                        geminiModel = backup.geminiModel.ifBlank { AiKeyConfig.DEFAULT_GEMINI_MODEL },
                                        groqModel = backup.groqModel.ifBlank { AiKeyConfig.DEFAULT_GROQ_MODEL },
                                        tutorVoice = backup.tutorVoice.ifBlank { AiKeyConfig.DEFAULT_TUTOR_VOICE },
                                    )
                                    if (restored.hasAnyKey || restored.githubToken.isNotBlank()) {
                                        withContext(Dispatchers.IO) { keyStore.save(restored) }
                                        _ui.update { it.copy(keyConfig = restored) }
                                        restoredKeys = true
                                    }
                                }
                            }
                        }
                    }
                }
                val latest = _ui.value
                val payload = repository.encodeCloudSyncBundle(latest.progress, latest.keyConfig)
                driveSync.writeToDrive(payload).onSuccess { ts ->
                    _ui.update {
                        it.copy(
                            cloudSyncBusy = false,
                            cloudSync = it.cloudSync.copy(lastSyncedIso = ts),
                        )
                    }
                    if (!silent) {
                        showToast(
                            if (restoredKeys) "Synced with Google Drive & auto-loaded API keys!"
                            else "Synced cleanly with Google Drive (auto-sync active)!",
                        )
                    } else if (restoredKeys) {
                        showToast("API keys auto-loaded from Google Drive backup")
                    }
                }.onFailure { err ->
                    _ui.update { it.copy(cloudSyncBusy = false) }
                    if (!silent) showToast(err.message ?: "Google Drive sync failed")
                }
            }
        }
    }

    // ===== Per-Section Progress Reset (pushOnly = true so Drive never resurrects reset progress!) =====
    fun resetTopicsProgress() {
        updateProgress(pushOnly = true) { it.copy(mastery = emptyMap(), diag = null, teacherSessions = 0) }
        showToast("Adaptive Topics & Diagnostic progress reset")
    }

    fun resetDsaProgress() {
        updateProgress(pushOnly = true) { it.copy(qstat = emptyMap(), redoSchedule = emptyMap()) }
        showToast("DSA Goals & Redo queue reset")
    }

    fun resetCourseDaysProgress() {
        updateProgress(pushOnly = true) { it.copy(done = emptyMap(), checks = emptyMap(), notes = emptyMap(), lastDay = 0) }
        showToast("56-Day Roadmap progress reset")
    }

    fun resetFlashcardsProgress() {
        updateProgress(pushOnly = true) { it.copy(known = emptyMap(), flashcardSrs = emptyMap()) }
        selectFlashCategory(_ui.value.flashCategory)
        showToast("Flashcards mastery reset")
    }

    fun resetQuizAndBankProgress() {
        updateProgress(pushOnly = true) { it.copy(quizBest = 0, bank = emptyMap()) }
        _ui.update { it.copy(quiz = null) }
        showToast("Quiz & Question Bank reset")
    }

    fun resetCompetencyGraph() {
        updateProgress(pushOnly = true) { it.copy(competencyGraph = com.ankitatutor.android.data.model.CompetencyGraph()) }
        showToast("Competency Intelligence Graph reset")
    }

    fun selectTab(tab: MainTab) {
        stopSpeaking()
        stopLiveCode()
        stopListening()
        _ui.update { it.copy(tab = tab, openDayId = if (tab == MainTab.LEARN) it.openDayId else null) }
    }

    fun setTheme(theme: AppThemeId) {
        _ui.update { it.copy(appTheme = theme) }
        updateProgress { it.copy(themeMode = theme.key) }
        showToast("Theme: ${theme.label}")
    }

    fun toggleThemeSheet(show: Boolean) = _ui.update { it.copy(showThemeSheet = show) }
    fun toggleVoiceSheet(show: Boolean) = _ui.update { it.copy(showVoiceSheet = show) }
    fun toggleKeySettings(show: Boolean) = _ui.update { it.copy(showKeySettings = show) }

    fun toggleHinglish() {
        stopSpeaking()
        stopLiveCode()
        val next = !_ui.value.progress.hinglish
        updateProgress { it.copy(hinglish = next) }
        _ui.update { st ->
            val r = st.paperScan.result
            val updatedRes = if (r != null && (!r.timeComplexityWritten || !r.spaceComplexityWritten)) {
                r.copy(complexityPrompt = buildMissingComplexityPrompt(!r.timeComplexityWritten, !r.spaceComplexityWritten, next))
            } else {
                r
            }
            st.copy(paperScan = st.paperScan.copy(result = updatedRes))
        }
        showToast(if (next) "Voice: IN (Indian Mentor Audio)" else "Voice: EN (Pure English Audio)")
    }

    fun toggleAutoTts(enabled: Boolean) {
        updateProgress { it.copy(ttsEnabled = enabled) }
    }

    fun updateVoiceSettings(voice: String, style: String) {
        val next = _ui.value.keyConfig.copy(tutorVoice = voice, tutorStyle = style)
        _ui.update { it.copy(keyConfig = next) }
        viewModelScope.launch(Dispatchers.IO) { keyStore.save(next) }
    }

    fun auditionVoice() {
        val sample = if (_ui.value.progress.hinglish) {
            "चलिए आज whiteboard पर simple तरीके से Idempotency समझते हैं। अगर network drop हो जाए और client retry भेजे, तो server stored key O(1) में check करता है — और customer दो बार charge नहीं होता।"
        } else {
            "Hello! Let's walk through idempotency on the whiteboard. When a client retries a payment after a network drop, the server checks the stored key in O(1) time and replays the exact response so a customer is never charged twice."
        }
        speak(sample)
    }

    // ===== Native Speech Playback (Gemini 3.8 Disk WAV + MediaPlayer -> Google Neural Android TTS) =====
    fun stopSpeaking() {
        speechSeq++
        speechJob?.cancel()
        speechJob = null
        val oldPlayer = mediaPlayer
        mediaPlayer = null
        if (oldPlayer != null) {
            runCatching { oldPlayer.stop() }
            runCatching { oldPlayer.release() }
        }
        voiceCoach.stopSpeaking()
    }

    fun speak(rawText: String, rate: Float = -1f, onDone: (() -> Unit)? = null) {
        val text = rawText.trim()
        if (text.isBlank()) {
            onDone?.invoke()
            return
        }
        stopSpeaking()
        val mySeq = speechSeq
        val cfg = _ui.value.keyConfig
        val hinglish = _ui.value.progress.hinglish
        val effectiveRate = (if (rate > 0f) rate else _ui.value.progress.speechRate).coerceIn(0.75f, 1.5f)

        if (cfg.geminiKey.isNotBlank()) {
            speechJob = viewModelScope.launch {
                val wavResult = aiClient.synthesizeNaturalSpeech(
                    config = cfg,
                    rawText = text,
                    hinglish = hinglish,
                    maxRateLimitRetries = 2,
                )
                if (mySeq != speechSeq) return@launch
                val cnt = withContext(Dispatchers.IO) { aiClient.ttsCacheCount() }
                _ui.update { it.copy(ttsCacheCount = cnt) }
                wavResult.onSuccess { bytes ->
                    playWavBytes(bytes, mySeq, text, hinglish, effectiveRate, onDone)
                }.onFailure {
                    if (mySeq != speechSeq) return@onFailure
                    voiceCoach.speak(text, hinglishMode = hinglish, rate = effectiveRate) {
                        if (mySeq == speechSeq) onDone?.invoke()
                    }
                }
            }
        } else {
            voiceCoach.speak(text, hinglishMode = hinglish, rate = effectiveRate) {
                if (mySeq == speechSeq) onDone?.invoke()
            }
        }
    }

    private suspend fun playWavBytes(
        wavBytes: ByteArray,
        seq: Int,
        fallbackText: String,
        hinglish: Boolean,
        rate: Float,
        onDone: (() -> Unit)?,
    ) {
        val tmpPath = withContext(Dispatchers.IO) {
            runCatching {
                val dir = getApplication<Application>().cacheDir
                val activeName = "prepboard_play_${seq}.wav"
                dir.listFiles()?.filter { it.name.startsWith("prepboard_play_") && it.name.endsWith(".wav") && it.name != activeName }
                    ?.forEach { runCatching { it.delete() } }
                val tmp = File(dir, activeName)
                tmp.writeBytes(wavBytes)
                tmp.absolutePath
            }.getOrNull()
        }
        if (seq != speechSeq) return
        if (tmpPath == null) {
            voiceCoach.speak(fallbackText, hinglishMode = hinglish, rate = rate) {
                if (seq == speechSeq) onDone?.invoke()
            }
            return
        }
        var mp: MediaPlayer? = null
        runCatching {
            val playerInstance = MediaPlayer()
            mp = playerInstance
            playerInstance.setDataSource(tmpPath)
            playerInstance.setOnPreparedListener { player ->
                if (seq != speechSeq) {
                    runCatching { player.release() }
                    return@setOnPreparedListener
                }
                mediaPlayer = player
                runCatching {
                    val params = player.playbackParams
                    params.speed = rate.coerceIn(0.75f, 1.5f)
                    player.playbackParams = params
                }
                player.start()
            }
            playerInstance.setOnCompletionListener { player ->
                runCatching { player.release() }
                if (mediaPlayer === player) mediaPlayer = null
                if (seq == speechSeq) onDone?.invoke()
            }
            playerInstance.setOnErrorListener { player, _, _ ->
                runCatching { player.release() }
                if (mediaPlayer === player) mediaPlayer = null
                if (seq == speechSeq) {
                    voiceCoach.speak(fallbackText, hinglishMode = hinglish, rate = rate) {
                        if (seq == speechSeq) onDone?.invoke()
                    }
                }
                true
            }
            mediaPlayer = playerInstance
            playerInstance.prepareAsync()
        }.onFailure {
            runCatching { mp?.release() }
            if (mediaPlayer === mp) mediaPlayer = null
            if (seq == speechSeq) {
                voiceCoach.speak(fallbackText, hinglishMode = hinglish, rate = rate) {
                    if (seq == speechSeq) onDone?.invoke()
                }
            }
        }
    }

    fun prepareLessonAudio(slideTexts: List<String>) {
        if (_ui.value.prepActive) {
            prepJob?.cancel()
            BackgroundWorkScheduler.cancelMasterclassPrep(getApplication())
            _ui.update { it.copy(prepActive = false, prepStatusLabel = "") }
            showToast("Stopped preparing lesson — cached slides kept.")
            return
        }
        val cfg = _ui.value.keyConfig
        if (cfg.geminiKey.isBlank()) {
            showToast("Add a free Gemini key in AI Tutor -> Keys to pre-cache Gemini 3.8 voice.")
            return
        }
        val hinglish = _ui.value.progress.hinglish
        _ui.update { it.copy(prepActive = true, prepDone = 0, prepTotal = slideTexts.size) }
        prepJob = viewModelScope.launch {
            try {
                val cached = withContext(Dispatchers.IO) {
                    aiClient.preloadDeterministicSlides(
                        config = cfg,
                        slideTexts = slideTexts,
                        hinglish = hinglish,
                    ) { done, total ->
                        _ui.update { it.copy(prepDone = done, prepTotal = total) }
                    }
                }
                showToast(
                    if (cached >= slideTexts.size) "Lesson ready! All $cached slides cached on disk."
                    else "Prepared $cached/${slideTexts.size} slides (rate-limit fallback active).",
                )
            } finally {
                val cnt = withContext(Dispatchers.IO) { aiClient.ttsCacheCount() }
                _ui.update { it.copy(prepActive = false, ttsCacheCount = cnt) }
            }
        }
    }

    fun clearTtsCache() {
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) { aiClient.clearTtsCache() }
            _ui.update { it.copy(ttsCacheCount = 0) }
            showToast("Cleared $count cached voice clips")
        }
    }

    // ===== Native Speech-to-Text Mic =====
    fun startListening(target: String, onText: (String) -> Unit) {
        if (_ui.value.isListening && _ui.value.listeningTarget == target) {
            voiceCoach.finishListening()
            _ui.update { it.copy(isListening = false, listeningTarget = null) }
            return
        }
        stopSpeaking()
        _ui.update { it.copy(isListening = true, listeningTarget = target) }
        voiceCoach.startListening(
            onPartial = { partial -> onText(partial) },
            onError = { msg -> showToast(msg) },
            onEnded = { _ui.update { it.copy(isListening = false, listeningTarget = null) } },
            onResult = { finalText ->
                onText(finalText)
                _ui.update { it.copy(isListening = false, listeningTarget = null) }
            },
        )
    }

    fun stopListening() {
        voiceCoach.stopListening()
        _ui.update { it.copy(isListening = false, listeningTarget = null) }
    }

    // ===== Learn Hub, Focus Tracks & Teacher Session =====
    fun selectTrack(trackId: String) {
        stopSpeaking()
        stopLiveCode()
        updateProgress { it.copy(activeTrack = trackId) }
        _ui.update { it.copy(learnView = LearnView.HUB, openDayId = null, teacher = null, galleryTopicId = null) }
    }

    fun openLearnView(view: LearnView) {
        stopSpeaking()
        stopLiveCode()
        _ui.update { it.copy(learnView = view, openDayId = null, teacher = null, galleryTopicId = null) }
    }

    fun openCourseDay(dayId: Int) {
        stopSpeaking()
        stopLiveCode()
        updateProgress { it.copy(lastDay = dayId) }
        _ui.update { it.copy(tab = MainTab.LEARN, openDayId = dayId, teacher = null) }
    }

    fun closeCourseDay() = _ui.update { it.copy(openDayId = null) }

    fun openGalleryTopic(topicId: String?) {
        stopSpeaking()
        _ui.update { it.copy(galleryTopicId = topicId, galleryAlt = false, fullscreenFrameIndex = 0) }
    }

    fun toggleGalleryAlt() {
        stopSpeaking()
        _ui.update { it.copy(galleryAlt = !it.galleryAlt, fullscreenFrameIndex = 0) }
    }

    fun toggleChalkMode() = _ui.update { it.copy(chalkMode = !it.chalkMode) }
    fun toggleNarrate() {
        val next = !_ui.value.narrateEnabled
        if (!next) stopSpeaking()
        _ui.update { it.copy(narrateEnabled = next) }
    }

    fun startTeacher(topicId: String) {
        stopSpeaking()
        stopLiveCode()
        val custom = _ui.value.customTopics.firstOrNull { it.id == topicId }
        val topics = _ui.value.curriculum.topics
        val baseTopic = custom ?: topics.firstOrNull { it.id == topicId } ?: topics.firstOrNull() ?: return
        _ui.update {
            it.copy(
                tab = MainTab.LEARN,
                openDayId = null,
                fullscreenFrameIndex = 0,
                teacher = TeacherSessionState(topic = baseTopic),
            )
        }
        viewModelScope.launch {
            val cachedDeep = repository.loadPreparedLesson(topicId)
            if (cachedDeep != null) {
                _ui.update { st ->
                    val cur = st.teacher
                    if (cur != null && cur.topic.id == topicId) st.copy(teacher = cur.copy(topic = cachedDeep)) else st
                }
            }
        }
    }

    /**
     * Creates a brand-new custom Masterclass topic (e.g. "Consistent Hashing", "Segment Trees")
     * and runs the openpilot-inspired 3-stage offline preparation pipeline on it!
     */
    fun createAndPrepareCustomLesson(rawTitle: String) {
        val title = rawTitle.trim()
        if (title.isBlank()) return
        val baseSlug = title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(20).ifBlank { "topic" }
        val hash6 = Integer.toHexString(title.lowercase().hashCode()).takeLast(6)
        val slug = "custom_${baseSlug}_$hash6"
        val skeleton = TeacherTopic(
            id = slug,
            title = title,
            pillar = "Custom Masterclass",
            day = 0,
            goal = "Build deep, story-first intuition and Java interview mastery for $title.",
            useCaseEn = "Preparing an everyday story and real-world engineering use case for $title...",
            useCaseHi = "Preparing an everyday story and real-world engineering use case for $title...",
            step1 = com.ankitatutor.android.data.model.LessonStep(
                title = "Core Intuition: $title",
                body = "Building step-by-step intuition for $title from first principles.",
            ),
            animation = com.ankitatutor.android.data.model.AnimationSpec(
                title = "$title Visualized",
                kind = "flow",
                frames = listOf(
                    com.ankitatutor.android.data.model.AnimationFrame(
                        caption = "Tap Prepare Deep Lesson to author the full Grokking-style visual whiteboard for $title.",
                        items = listOf("Context", "Naive", "Optimal"),
                        highlighted = listOf(0),
                    ),
                ),
            ),
            check = com.ankitatutor.android.data.model.CrossQuestionSpec(
                question = "What core problem does $title solve in production or interviews?",
                options = listOf(
                    "It removes a specific bottleneck by introducing the right structure or invariant",
                    "It replaces all databases with arrays",
                    "It eliminates the need to analyze complexity",
                ),
                correctIndex = 0,
                explanation = "Always connect $title back to the exact bottleneck it eliminates.",
                altTitle = "Simpler Everyday Analogy for $title",
                altBody = "Think of $title through a simple everyday system before looking at code.",
                altAnimation = com.ankitatutor.android.data.model.AnimationSpec(
                    title = "$title Recovery Analogy",
                    kind = "row",
                    frames = listOf(
                        com.ankitatutor.android.data.model.AnimationFrame(
                            caption = "Start with a tiny 3-item concrete example for $title.",
                            items = listOf("Step 1", "Step 2", "Step 3"),
                            highlighted = listOf(0),
                        ),
                    ),
                ),
                retry = com.ankitatutor.android.data.model.McqItem(
                    question = "Before coding $title, what should you clarify first?",
                    options = listOf("Constraints, brute-force cost, and the core invariant", "Random syntax tricks", "Nothing"),
                    correctIndex = 0,
                    explanation = "Context and invariants always come before syntax.",
                ),
                simple = "$title: understand the bottleneck first, then apply the core invariant.",
                harder = com.ankitatutor.android.data.model.McqItem(
                    question = "What trade-off should you mention to a senior interviewer for $title?",
                    options = listOf("Time vs space complexity and real-world failure/edge cases", "None — it has zero trade-offs", "Variable naming only"),
                    correctIndex = 0,
                    explanation = "Every real-world algorithm or system design involves time, space, or operational trade-offs.",
                ),
            ),
            step2 = com.ankitatutor.android.data.model.LessonStep(
                title = "Java Implementation & Trade-Offs",
                body = "Walk through clean Java idioms, edge cases, and complexity for $title.",
            ),
            typed = com.ankitatutor.android.data.model.TypedExplainSpec(
                prompt = "Explain $title in your own words: what problem does it solve, how does it work, and what is its trade-off?",
                rubric = listOf(
                    com.ankitatutor.android.data.model.RubricPoint("Explains core problem / bottleneck", listOf("problem", "slow", "fast", "bottleneck", "scale")),
                    com.ankitatutor.android.data.model.RubricPoint("Explains mechanism / invariant", listOf("step", "store", "check", "split", "hash", "tree", "graph", "window")),
                    com.ankitatutor.android.data.model.RubricPoint("Mentions complexity or trade-off", listOf("o(", "time", "space", "memory", "trade")),
                ),
                modelAnswer = "$title solves a concrete latency or scale bottleneck using a clear invariant, balancing time complexity against space/operational trade-offs.",
                altExample = "Break $title down into a 3-element everyday analogy before scaling up.",
                retryPrompt = "Summarize $title in 2 crisp interview sentences.",
            ),
        )
        _ui.update {
            it.copy(
                customTopics = (listOf(skeleton) + it.customTopics.filterNot { c -> c.id == slug }),
                tab = MainTab.LEARN,
                openDayId = null,
                teacher = TeacherSessionState(topic = skeleton),
            )
        }
        prepareDeepMasterclass(skeleton)
    }

    /**
     * Builds an openpilot-style "Disengagement Replay" brief from the learner's real Competency
     * Intelligence Graph (weakest axes, recurring struggle tags, failed paper scans & redo DSA items).
     */
    private fun buildDisengagementReplayContext(progress: UserProgress): String {
        val g = progress.competencyGraph
        val weakAxes = g.axes.entries
            .filter { it.value < 70 }
            .sortedBy { it.value }
            .take(3)
            .joinToString(", ") { "${it.key.uppercase()} (${it.value}%)" }
        val topStruggles = g.struggles.entries
            .sortedByDescending { it.value }
            .take(6)
            .joinToString(", ") { "${it.key} (x${it.value})" }
        val recentMisses = g.scanHistory
            .filter { it.verdict != "alone" || it.score < 80 }
            .takeLast(3)
            .joinToString("; ") { "${it.question} (${it.score}%${if (it.struggles.isNotEmpty()) ": ${it.struggles.take(2).joinToString()}" else ""})" }
        val failedDsa = progress.qstat.entries
            .filter { it.value == "failed" }
            .take(4)
            .joinToString(", ") { it.key }
        return buildList {
            if (weakAxes.isNotBlank()) add("Weakest competency axes: $weakAxes")
            if (topStruggles.isNotBlank()) add("Recurring struggle tags: $topStruggles")
            if (recentMisses.isNotBlank()) add("Recent notebook scan misses: $recentMisses")
            if (failedDsa.isNotBlank()) add("DSA problems needing redo: $failedDsa")
        }.joinToString("\n")
    }

    /**
     * openpilot 1.0–Inspired 3-Stage Core Lesson Engine running in a true Android WorkManager
     * foreground background service — keeps authoring, auditing, and caching offline audio even
     * if you switch apps, lock your screen, or close PrepBoard!
     */
    fun prepareDeepMasterclass(topic: TeacherTopic, forceRefresh: Boolean = false) {
        if (_ui.value.prepActive) {
            prepJob?.cancel()
            BackgroundWorkScheduler.cancelMasterclassPrep(getApplication())
            _ui.update { it.copy(prepActive = false, prepStatusLabel = "") }
            showToast("Stopped background lesson preparation.")
            return
        }
        val cfg = _ui.value.keyConfig
        if (!cfg.hasAnyKey) {
            showToast("Add a free Gemini or Groq key first to prepare a deep Masterclass.")
            toggleKeySettings(true)
            return
        }
        val hinglish = _ui.value.progress.hinglish
        _ui.update {
            it.copy(
                prepActive = true,
                prepDone = 0,
                prepTotal = topic.animation.frames.size + 3,
                prepStatusLabel = if (forceRefresh) "Re-authoring fresh Masterclass from your Intelligence Graph..." else "Starting background Masterclass prep...",
            )
        }
        prepJob = viewModelScope.launch {
            repository.savePendingTopic(topic)
            BackgroundWorkScheduler.enqueueMasterclassPrep(
                context = getApplication(),
                topicId = topic.id,
                topicTitle = topic.title,
                hinglish = hinglish,
                forceRefresh = forceRefresh,
            )
            showToast(
                if (forceRefresh) "Refreshing '${topic.title}' with your latest Intelligence Graph — safe to lock screen!"
                else "Preparing '${topic.title}' in background — safe to lock screen or switch apps!",
            )
        }
    }

    fun startTeacherForDay(dayId: Int) {
        val topics = _ui.value.curriculum.topics
        if (topics.isEmpty()) return
        val best = topics.minByOrNull { kotlin.math.abs(it.day - dayId) } ?: topics.first()
        startTeacher(best.id)
    }

    fun startDiagnostic() {
        val firstTopic = _ui.value.curriculum.topics.firstOrNull() ?: return
        stopSpeaking()
        _ui.update {
            it.copy(
                tab = MainTab.LEARN,
                openDayId = null,
                teacher = TeacherSessionState(topic = firstTopic, stage = "diag"),
            )
        }
    }

    fun exitTeacher() {
        stopSpeaking()
        stopListening()
        _ui.update { it.copy(teacher = null) }
    }

    fun pickTeacherOption(opt: Int) {
        _ui.update { st ->
            val t = st.teacher ?: return@update st
            st.copy(teacher = t.copy(pickedOption = opt))
        }
    }

    fun advanceDiagnostic() {
        val st = _ui.value
        val t = st.teacher ?: return
        val diag = st.curriculum.diagnostic
        val item = diag.getOrNull(t.diagAt) ?: return
        val q = st.curriculum.quiz.getOrNull(item.quizIndex) ?: return
        val right = t.pickedOption == q.correctIndex
        val newScore = t.diagScore + if (right) 1 else 0
        val existingM = AdaptiveEngine.masteryOf(st.progress, item.topicId)
        if (existingM.status == "new") {
            updateProgress { p ->
                p.copy(
                    mastery = p.mastery + (
                        item.topicId to existingM.copy(
                            score = if (right) 45 else 15,
                            status = "learning",
                            attempts = 1,
                            correct = if (right) 1 else 0,
                            due = AdaptiveEngine.addDaysIso(if (right) 3 else 1),
                            last = AdaptiveEngine.todayIso(),
                        )
                    ),
                )
            }
        }
        val nextAt = t.diagAt + 1
        if (nextAt >= diag.size) {
            val lvl = when {
                newScore >= 6 -> "strong"
                newScore >= 4 -> "developing"
                else -> "foundation"
            }
            updateProgress { p ->
                p.copy(diag = DiagnosticResult(newScore, diag.size, lvl, AdaptiveEngine.todayIso()))
            }
            _ui.update {
                it.copy(teacher = t.copy(stage = "diagDone", diagAt = nextAt, diagScore = newScore, pickedOption = null))
            }
        } else {
            _ui.update { it.copy(teacher = t.copy(diagAt = nextAt, diagScore = newScore, pickedOption = null)) }
        }
    }

    fun goTeacherStage(stage: String) {
        stopSpeaking()
        _ui.update { st ->
            val t = st.teacher ?: return@update st
            st.copy(teacher = t.copy(stage = stage, pickedOption = null), fullscreenFrameIndex = 0)
        }
        if (stage == "summary") saveTeacherSessionMastery()
    }

    fun afterCheck1() {
        val t = _ui.value.teacher ?: return
        val right = t.pickedOption == t.topic.check.correctIndex
        _ui.update {
            it.copy(
                teacher = t.copy(
                    check1Outcome = if (right) "first" else t.check1Outcome,
                    stage = if (right) "harder1" else "reteach1",
                    pickedOption = null,
                ),
            )
        }
    }

    fun afterHarder1() {
        val t = _ui.value.teacher ?: return
        val bonus = if (t.pickedOption == t.topic.check.harder.correctIndex) 1 else 0
        _ui.update {
            it.copy(teacher = t.copy(harderCorrect = t.harderCorrect + bonus, stage = "teach2", pickedOption = null))
        }
    }

    fun afterRecheck1() {
        val t = _ui.value.teacher ?: return
        val right = t.pickedOption == t.topic.check.retry.correctIndex
        _ui.update {
            it.copy(
                teacher = t.copy(
                    check1Outcome = if (right) "reteach" else "weak",
                    stage = if (right) "teach2" else "simple1",
                    pickedOption = null,
                ),
            )
        }
    }

    fun updateTeacherTypedText(text: String) {
        _ui.update { st ->
            val t = st.teacher ?: return@update st
            st.copy(teacher = t.copy(typedText = text))
        }
    }

    fun evaluateTypedRubric(unsure: Boolean = false) {
        val t = _ui.value.teacher ?: return
        val text = if (unsure) "" else t.typedText
        val eval = AdaptiveEngine.evaluateTypedExplanation(text, t.topic.typed.rubric)
        _ui.update { it.copy(teacher = t.copy(typedText = text, typedEval = eval)) }
    }

    fun afterTypedStage() {
        val t = _ui.value.teacher ?: return
        val pass = t.typedEval?.passed == true
        if (t.stage == "typed") {
            _ui.update {
                it.copy(
                    teacher = t.copy(
                        typedOutcome = if (pass) "first" else t.typedOutcome,
                        stage = if (pass) "practice" else "reteach2",
                        typedText = if (pass) t.typedText else "",
                        aiCritique = if (pass) t.aiCritique else "",
                        typedEval = null,
                    ),
                )
            }
        } else {
            _ui.update {
                it.copy(
                    teacher = t.copy(
                        typedOutcome = if (pass) "reteach" else "weak",
                        stage = "practice",
                        typedEval = null,
                    ),
                )
            }
        }
    }

    fun requestAiRubricCritique() {
        val t = _ui.value.teacher ?: return
        if (t.aiCritiqueBusy) return
        _ui.update { it.copy(teacher = t.copy(aiCritiqueBusy = true)) }
        viewModelScope.launch {
            val res = aiClient.gradeExplanationWithAi(
                config = _ui.value.keyConfig,
                topic = t.topic,
                userAnswer = t.typedText.ifBlank { "(unsure)" },
                hinglish = _ui.value.progress.hinglish,
            )
            val txt = res.fold(
                onSuccess = { it.text },
                onFailure = {
                    "Offline critique: Anchor on the missing rubric points above and tie your explanation to a concrete Java/Spring production scenario."
                },
            )
            _ui.update { st ->
                val cur = st.teacher ?: return@update st
                st.copy(teacher = cur.copy(aiCritique = txt, aiCritiqueBusy = false))
            }
        }
    }

    private fun saveTeacherSessionMastery() {
        val t = _ui.value.teacher ?: return
        if (t.saved) return
        val cur = AdaptiveEngine.masteryOf(_ui.value.progress, t.topic.id)
        val updated = AdaptiveEngine.computeUpdatedMastery(
            current = cur,
            check1Outcome = t.check1Outcome,
            typedOutcome = t.typedOutcome,
            harderCorrect = t.harderCorrect,
        )
        _ui.update { it.copy(teacher = t.copy(saved = true)) }
        val axis = axisForTopic(t.topic)
        val tag = t.topic.title.substringBefore(":").trim()
        recordCompetency(
            axis = axis,
            delta = when (updated.status) {
                "weak" -> -6
                "understood" -> 12
                else -> 6
            },
            strengths = if (updated.status == "understood") listOf(tag) else emptyList(),
            struggles = if (updated.status == "weak") listOf(tag) else emptyList(),
        )
        updateProgress { p ->
            p.copy(
                mastery = p.mastery + (t.topic.id to updated),
                teacherSessions = p.teacherSessions + 1,
            )
        }
    }

    // ===== Java Live-Coding Whiteboard =====
    fun openJavaWalkthrough(questionName: String) {
        stopSpeaking()
        stopLiveCode()
        val wt = JavaWalkthroughCatalog.forQuestion(questionName) ?: JavaWalkthroughCatalog.all.first()
        updateProgress { it.copy(activeTrack = "javacode") }
        _ui.update {
            it.copy(
                tab = MainTab.LEARN,
                learnView = LearnView.HUB,
                openDayId = null,
                teacher = null,
                liveCode = LiveCodeUiState(walkthroughId = wt.id, stepIndex = 0),
            )
        }
    }

    fun selectLiveWalkthrough(id: String) {
        stopLiveCode()
        _ui.update { it.copy(liveCode = LiveCodeUiState(walkthroughId = id, stepIndex = 0)) }
    }

    fun stepLiveCode(delta: Int) {
        stopLiveCode()
        val wt = JavaWalkthroughCatalog.byId(_ui.value.liveCode.walkthroughId)
        val next = (_ui.value.liveCode.stepIndex + delta).coerceIn(0, wt.steps.lastIndex)
        _ui.update { it.copy(liveCode = it.liveCode.copy(stepIndex = next)) }
        if (_ui.value.narrateEnabled) {
            val st = wt.steps[next]
            speak(if (_ui.value.progress.hinglish) st.captionHi else st.captionEn)
        }
    }

    fun jumpLiveCode(idx: Int) {
        stopLiveCode()
        val wt = JavaWalkthroughCatalog.byId(_ui.value.liveCode.walkthroughId)
        _ui.update { it.copy(liveCode = it.liveCode.copy(stepIndex = idx.coerceIn(0, wt.steps.lastIndex))) }
    }

    fun answerLiveCheckpoint(optIndex: Int) {
        val lc = _ui.value.liveCode
        val wt = JavaWalkthroughCatalog.byId(lc.walkthroughId)
        val step = wt.steps.getOrNull(lc.stepIndex) ?: return
        val cp = step.checkpoint ?: return
        val key = "${wt.id}_${lc.stepIndex}"
        val right = optIndex == cp.correctIndex
        _ui.update { it.copy(liveCode = lc.copy(answers = lc.answers + (key to optIndex))) }
        recordCompetency(
            axis = "coding",
            delta = if (right) 7 else -4,
            strengths = if (right) listOf(wt.pattern.substringBefore("·").trim()) else emptyList(),
            struggles = if (right) emptyList() else listOf("${wt.question} edge case"),
        )
        val fb = if (_ui.value.progress.hinglish) {
            if (right) cp.rightHi else cp.wrongHi
        } else {
            if (right) cp.rightEn else cp.wrongEn
        }
        if (_ui.value.narrateEnabled) speak(fb)
    }

    fun toggleLiveCodePlay() {
        if (_ui.value.liveCode.playing) {
            stopLiveCode()
            return
        }
        val wt = JavaWalkthroughCatalog.byId(_ui.value.liveCode.walkthroughId)
        val startIdx = if (_ui.value.liveCode.stepIndex >= wt.steps.lastIndex) 0 else _ui.value.liveCode.stepIndex
        _ui.update { it.copy(liveCode = it.liveCode.copy(stepIndex = startIdx, playing = true)) }
        playCurrentLiveCodeStep()
    }

    private fun playCurrentLiveCodeStep() {
        val lc = _ui.value.liveCode
        if (!lc.playing) return
        val wt = JavaWalkthroughCatalog.byId(lc.walkthroughId)
        val idx = lc.stepIndex
        val step = wt.steps.getOrNull(idx) ?: return
        val ansKey = "${wt.id}_$idx"
        val hasUnanswered = step.checkpoint != null && !lc.answers.containsKey(ansKey)
        val onStepDone: () -> Unit = {
            if (_ui.value.liveCode.playing && _ui.value.liveCode.stepIndex == idx) {
                if (hasUnanswered) {
                    _ui.update { it.copy(liveCode = it.liveCode.copy(playing = false)) }
                    showToast("Your turn — answer the teacher's checkpoint!")
                } else if (idx >= wt.steps.lastIndex) {
                    _ui.update { it.copy(liveCode = it.liveCode.copy(playing = false)) }
                } else {
                    liveCodeJob = viewModelScope.launch {
                        delay(800)
                        if (_ui.value.liveCode.playing && _ui.value.liveCode.stepIndex == idx) {
                            _ui.update { it.copy(liveCode = it.liveCode.copy(stepIndex = idx + 1)) }
                            playCurrentLiveCodeStep()
                        }
                    }
                }
            }
        }
        if (_ui.value.narrateEnabled) {
            speak(if (_ui.value.progress.hinglish) step.captionHi else step.captionEn, onDone = onStepDone)
        } else {
            liveCodeJob = viewModelScope.launch {
                delay(3000)
                onStepDone()
            }
        }
    }

    fun stopLiveCode() {
        liveCodeJob?.cancel()
        liveCodeJob = null
        _ui.update { it.copy(liveCode = it.liveCode.copy(playing = false)) }
        stopSpeaking()
    }

    // ===== Course Day, DSA Hints, Doubt Solver & In-App Article Reader =====
    fun markDsaQuestion(question: String, outcome: String) {
        updateProgress { p ->
            val updatedSched = AdaptiveEngine.updateRedoSchedule(p.redoSchedule[question], question, outcome)
            p.copy(
                qstat = p.qstat + (question to outcome),
                redoSchedule = p.redoSchedule + (question to updatedSched),
            )
        }
        showToast(
            when (outcome) {
                "alone" -> "Marked Solved Alone"
                "hint" -> "Queued for SRS Redo (+3d)"
                else -> "Queued for SRS Redo (+3d)"
            },
        )
    }

    fun toggleDayCheck(dayId: Int, idx: Int, checked: Boolean) {
        val dk = dayId.toString()
        updateProgress { p ->
            val cur = (p.checks[dk] ?: emptyMap()).toMutableMap()
            cur[idx.toString()] = checked
            p.copy(checks = p.checks + (dk to cur))
        }
    }

    fun saveDayNote(dayId: Int, note: String) {
        updateProgress { p -> p.copy(notes = p.notes + (dayId.toString() to note)) }
        showToast("Day notes saved")
    }

    fun toggleDayDone(dayId: Int) {
        val dk = dayId.toString()
        val nowDone = !(_ui.value.progress.done[dk] ?: false)
        updateProgress { p -> p.copy(done = p.done + (dk to nowDone)) }
        showToast(if (nowDone) "Day complete! Great consistency." else "Marked incomplete")
    }

    fun hintsForQuestion(question: String): List<String> {
        val g = AdaptiveEngine.guideFor(_ui.value.curriculum, question)
        // Visible hints are ALWAYS clean English (never typed Hindi script)
        return listOf(
            "Start by clarifying input constraints and stating the brute-force complexity for \"$question\". Spot where repeated work happens — that points to ${g.pattern}.",
            "Pattern: ${g.pattern}. Core idea: ${g.approach}",
            "Write clean, idiomatic Java, verify the target complexity (${g.complexity}), and dry-run empty, single-element, and duplicate edge cases.",
        )
    }

    fun nextHintForDsa(question: String) {
        val cur = _ui.value.dsaHintLevels[question] ?: 0
        val next = (cur + 1).coerceAtMost(3)
        _ui.update { it.copy(dsaHintLevels = it.dsaHintLevels + (question to next)) }
        val hints = hintsForQuestion(question)
        hints.getOrNull(next - 1)?.let { speak(it) }
    }

    fun toggleDsaDoubt(question: String) {
        _ui.update { st ->
            val next = if (question in st.dsaDoubtOpen) st.dsaDoubtOpen - question else st.dsaDoubtOpen + question
            st.copy(dsaDoubtOpen = next)
        }
    }

    fun updateDsaDoubtDraft(question: String, text: String) {
        _ui.update { it.copy(dsaDoubtDrafts = it.dsaDoubtDrafts + (question to text)) }
    }

    fun askDsaDoubt(question: String) {
        val draft = _ui.value.dsaDoubtDrafts[question]?.trim().orEmpty()
        if (draft.isBlank() || question in _ui.value.dsaDoubtBusy) return
        _ui.update { it.copy(dsaDoubtBusy = it.dsaDoubtBusy + question) }
        val g = AdaptiveEngine.guideFor(_ui.value.curriculum, question)
        val stmt = _ui.value.curriculum.dsaStatements[question]?.statement.orEmpty()
        val hinglish = _ui.value.progress.hinglish
        val sys = aiClient.buildSystemPrompt(
            "DSA Problem: $question. Statement: $stmt. Pattern: ${g.pattern}. Target: ${g.complexity}.",
            hinglish,
        )
        viewModelScope.launch {
            val res = aiClient.sendChat(
                config = _ui.value.keyConfig,
                messages = listOf(ChatMessage("user", "For DSA problem \"$question\", my doubt is: $draft")),
                systemPrompt = sys,
            )
            val reply = res.fold(
                onSuccess = { it.text },
                onFailure = { "Offline mentor tip (${g.pattern}): ${g.approach} Target: ${g.complexity}." },
            )
            _ui.update {
                it.copy(
                    dsaDoubtBusy = it.dsaDoubtBusy - question,
                    dsaDoubtReplies = it.dsaDoubtReplies + (question to reply),
                )
            }
            if (_ui.value.progress.ttsEnabled) speak(reply)
        }
    }

    fun openArticleReader(title: String, url: String, topicContext: String = "") {
        val cacheKey = "$url|${_ui.value.progress.hinglish}"
        val cached = articleCache[cacheKey]
        if (cached != null) {
            _ui.update {
                it.copy(
                    articleReader = ArticleReaderUiState(
                        open = true,
                        title = title,
                        url = url,
                        busy = false,
                        text = cached.first,
                        provider = cached.second,
                    ),
                )
            }
            return
        }
        _ui.update {
            it.copy(
                articleReader = ArticleReaderUiState(
                    open = true,
                    title = title,
                    url = url,
                    busy = true,
                ),
            )
        }
        viewModelScope.launch {
            val res = aiClient.explainExternalUrl(
                config = _ui.value.keyConfig,
                title = title,
                url = url,
                topicContext = topicContext,
                hinglish = _ui.value.progress.hinglish,
            )
            res.onSuccess { reply ->
                articleCache[cacheKey] = reply.text to reply.provider
                _ui.update {
                    it.copy(
                        articleReader = it.articleReader.copy(
                            busy = false,
                            text = reply.text,
                            provider = reply.provider,
                            error = "",
                        ),
                    )
                }
            }.onFailure { err ->
                _ui.update {
                    it.copy(
                        articleReader = it.articleReader.copy(
                            busy = false,
                            error = err.message ?: "Add a free Gemini or Groq key in AI Tutor -> Keys to read articles inside PrepBoard.",
                        ),
                    )
                }
            }
        }
    }

    fun closeArticleReader() {
        stopSpeaking()
        _ui.update { it.copy(articleReader = it.articleReader.copy(open = false)) }
    }

    // ===== Practice: Red-Pen Paper Code Scanner + Missing Complexity Voice Check =====
    fun selectPracticeSub(sub: PracticeSubTab) {
        stopSpeaking()
        stopListening()
        _ui.update { it.copy(practiceSub = sub) }
    }

    fun openPaperScannerFor(question: String) {
        stopSpeaking()
        _ui.update {
            val sameQ = it.paperScan.question == question
            it.copy(
                tab = MainTab.PRACTICE,
                teacher = null,
                practiceSub = PracticeSubTab.SCAN,
                paperScan = it.paperScan.copy(
                    question = question,
                    bitmap = if (sameQ) it.paperScan.bitmap else null,
                    base64Jpeg = if (sameQ) it.paperScan.base64Jpeg else "",
                    result = null,
                    error = "",
                    complexityAnswer = "",
                    complexityFeedback = "",
                    complexityVerified = false,
                    followupReply = "",
                ),
            )
        }
    }

    fun setPaperQuestion(q: String) {
        _ui.update {
            val sameQ = it.paperScan.question == q
            it.copy(
                paperScan = it.paperScan.copy(
                    question = q,
                    bitmap = if (sameQ) it.paperScan.bitmap else null,
                    base64Jpeg = if (sameQ) it.paperScan.base64Jpeg else "",
                    result = null,
                    error = "",
                    complexityAnswer = "",
                    complexityFeedback = "",
                    complexityVerified = false,
                    followupReply = "",
                ),
            )
        }
    }

    fun togglePaperMarks() {
        _ui.update { it.copy(paperScan = it.paperScan.copy(showPenMarks = !it.paperScan.showPenMarks)) }
    }

    fun loadPaperPhotoUri(uri: Uri) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    val orientation = resolver.openInputStream(uri)?.use { stream ->
                        runCatching {
                            ExifInterface(stream).getAttributeInt(
                                ExifInterface.TAG_ORIENTATION,
                                ExifInterface.ORIENTATION_NORMAL,
                            )
                        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                    } ?: ExifInterface.ORIENTATION_NORMAL

                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    resolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, boundsOpts)
                    } ?: throw IllegalStateException("Could not read selected image.")
                    if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
                        throw IllegalStateException("Empty or unreadable photo — please try again.")
                    }
                    val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
                    var sample = 1
                    while (maxDim / sample > 1600) sample *= 2

                    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                    val decoded = resolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, decodeOpts)
                    } ?: throw IllegalStateException("Unable to decode image.")

                    val rotDegrees = when (orientation) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                    val upright = if (rotDegrees != 0f) {
                        val mat = Matrix().apply { postRotate(rotDegrees) }
                        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, mat, true).also {
                            if (it !== decoded) decoded.recycle()
                        }
                    } else {
                        decoded
                    }

                    val scale = minOf(1f, 1400f / maxOf(upright.width, upright.height).toFloat())
                    val finalBmp = if (scale < 1f) {
                        Bitmap.createScaledBitmap(
                            upright,
                            (upright.width * scale).toInt().coerceAtLeast(1),
                            (upright.height * scale).toInt().coerceAtLeast(1),
                            true,
                        ).also { if (it !== upright) upright.recycle() }
                    } else {
                        upright
                    }
                    val baos = ByteArrayOutputStream()
                    finalBmp.compress(Bitmap.CompressFormat.JPEG, 86, baos)
                    val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                    finalBmp to b64
                }
            }
            loaded.onSuccess { (bmp, b64) ->
                _ui.update {
                    it.copy(
                        paperScan = it.paperScan.copy(
                            bitmap = bmp,
                            base64Jpeg = b64,
                            result = null,
                            error = "",
                            complexityAnswer = "",
                            complexityFeedback = "",
                            complexityVerified = false,
                            followupReply = "",
                        ),
                    )
                }
                showToast("Notebook photo loaded — tap Grade Paper Code!")
            }.onFailure { err ->
                showToast(err.message ?: "Failed to load photo")
            }
        }
    }

    fun gradePaperPhoto() {
        val scan = _ui.value.paperScan
        if (scan.base64Jpeg.isBlank() || scan.busy) return
        val hadResultAlready = scan.result != null
        val g = AdaptiveEngine.guideFor(_ui.value.curriculum, scan.question)
        val hinglish = _ui.value.progress.hinglish
        _ui.update {
            it.copy(
                paperScan = scan.copy(
                    busy = true,
                    error = "",
                    complexityFeedback = "",
                    complexityVerified = false,
                    followupReply = "",
                ),
            )
        }
        viewModelScope.launch {
            val res = aiClient.reviewHandwrittenCodeStructured(
                config = _ui.value.keyConfig,
                questionTitle = scan.question,
                expectedPattern = g.pattern,
                expectedComplexity = g.complexity,
                imageBase64 = scan.base64Jpeg,
                mimeType = "image/jpeg",
                hinglish = hinglish,
            )
            res.onSuccess { rawReview ->
                val missingT = !rawReview.timeComplexityWritten
                val missingS = !rawReview.spaceComplexityWritten
                val review = if (missingT || missingS) {
                    rawReview.copy(
                        complexityPrompt = rawReview.complexityPrompt.ifBlank {
                            buildMissingComplexityPrompt(missingT, missingS, hinglish)
                        },
                    )
                } else {
                    rawReview.copy(complexityPrompt = "")
                }
                _ui.update { it.copy(paperScan = it.paperScan.copy(busy = false, result = review)) }
                if (!hadResultAlready) {
                    recordPaperCompetency(scan.question, review)
                }
                val fullSpeech = buildString {
                    append(review.spokenFeedback)
                    if (review.complexityPrompt.isNotBlank()) {
                        append(" ")
                        append(review.complexityPrompt)
                    }
                }
                speak(fullSpeech)
            }.onFailure { err ->
                _ui.update {
                    it.copy(
                        paperScan = it.paperScan.copy(
                            busy = false,
                            error = err.message ?: "Vision grading failed. Check your Gemini key in AI Tutor -> Keys.",
                        ),
                    )
                }
            }
        }
    }

    fun updateComplexityAnswer(text: String) {
        _ui.update { it.copy(paperScan = it.paperScan.copy(complexityAnswer = text)) }
    }

    fun submitSpokenComplexity() {
        val scan = _ui.value.paperScan
        val review = scan.result ?: return
        val answer = scan.complexityAnswer.trim()
        if (answer.isBlank() || scan.complexityBusy || scan.complexityVerified) return
        val missingT = !review.timeComplexityWritten
        val missingS = !review.spaceComplexityWritten
        val hinglish = _ui.value.progress.hinglish
        _ui.update { it.copy(paperScan = scan.copy(complexityBusy = true)) }
        viewModelScope.launch {
            val res = aiClient.evaluateSpokenComplexity(
                config = _ui.value.keyConfig,
                questionTitle = scan.question,
                expectedTime = review.timeComplexity,
                expectedSpace = review.spaceComplexity,
                missingTime = missingT,
                missingSpace = missingS,
                learnerAnswer = answer,
                hinglish = hinglish,
            )
            val (passed, feedback) = res.getOrElse {
                val lower = answer.lowercase()
                val ok = Regex("o\\s*\\(|\\bo\\s+n\\b|\\boh\\s+of\\b|big\\s*o|order\\s+of|linear|constant|log|n\\s*square|n2").containsMatchIn(lower)
                val fb = if (ok) {
                    "Well done! You explained the complexity clearly — target is Time ${review.timeComplexity} and Space ${review.spaceComplexity}."
                } else {
                    "Good attempt — for this solution, the expected complexity is Time ${review.timeComplexity} and Space ${review.spaceComplexity}."
                }
                ok to fb
            }
            recordCompetency(
                axis = "complexity",
                delta = if (passed) 8 else -4,
                strengths = if (passed) listOf("Big-O complexity analysis") else emptyList(),
                struggles = if (passed) emptyList() else listOf("Big-O complexity (${scan.question})"),
            )
            _ui.update {
                it.copy(
                    paperScan = it.paperScan.copy(
                        complexityBusy = false,
                        complexityFeedback = feedback,
                        complexityVerified = passed,
                    ),
                )
            }
            speak(feedback)
        }
    }

    fun updatePaperFollowupDraft(text: String) {
        _ui.update { it.copy(paperScan = it.paperScan.copy(followupDraft = text)) }
    }

    fun askPaperFollowup() {
        val scan = _ui.value.paperScan
        val review = scan.result ?: return
        val q = scan.followupDraft.trim()
        if (q.isBlank() || scan.followupBusy) return
        val hinglish = _ui.value.progress.hinglish
        _ui.update { it.copy(paperScan = scan.copy(followupBusy = true)) }
        val annDesc = review.annotations.joinToString("; ") { "${it.type}: ${it.label} (fix: ${it.fix})" }
        val sys = aiClient.buildSystemPrompt(
            "Discussing handwritten Java code review for ${scan.question}. Verdict: ${review.verdict} (${review.score}/100). Time: ${review.timeComplexity}, Space: ${review.spaceComplexity}. Annotations: $annDesc. Feedback: ${review.spokenFeedback}",
            hinglish,
        )
        viewModelScope.launch {
            val res = aiClient.sendChat(
                config = _ui.value.keyConfig,
                messages = listOf(ChatMessage("user", q)),
                systemPrompt = sys,
            )
            val reply = res.fold(
                onSuccess = { it.text },
                onFailure = { "Tip: Re-check the red/amber markers on your notebook photo and dry-run edge cases." },
            )
            _ui.update { it.copy(paperScan = it.paperScan.copy(followupBusy = false, followupReply = reply)) }
            speak(reply)
        }
    }

    // ===== Voice & Guided Interview Timers =====
    fun selectTimerPreset(id: String) {
        stopTimer()
        _ui.update { it.copy(timerPresetId = id, timerElapsed = 0) }
    }

    fun toggleTimer() {
        if (_ui.value.timerRunning) {
            stopTimer()
            return
        }
        val preset = InterviewTimerPresets.all.firstOrNull { it.id == _ui.value.timerPresetId }
            ?: InterviewTimerPresets.pitch90
        if (_ui.value.timerElapsed >= preset.totalSeconds) {
            _ui.update { it.copy(timerElapsed = 0) }
        }
        _ui.update { it.copy(timerRunning = true) }
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000)
                val next = _ui.value.timerElapsed + 1
                if (next >= preset.totalSeconds) {
                    _ui.update { it.copy(timerElapsed = preset.totalSeconds, timerRunning = false) }
                    showToast("Time's up! Wrap up cleanly.")
                    break
                } else {
                    _ui.update { it.copy(timerElapsed = next) }
                }
            }
        }
    }

    fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
        _ui.update { it.copy(timerRunning = false) }
    }

    fun resetTimer() {
        stopTimer()
        _ui.update { it.copy(timerElapsed = 0) }
    }

    fun updateVoiceTranscript(text: String) {
        _ui.update { it.copy(voiceTranscript = text) }
    }

    // ===== Leitner Flashcards =====
    fun selectFlashCategory(cat: String) {
        val list = filteredFlashcards(cat)
        _ui.update { it.copy(flashCategory = cat, flashOrder = list.map { f -> f.id }, flashIndex = 0, flashFlipped = false) }
    }

    private fun filteredFlashcards(cat: String) = when (cat) {
        "All" -> _ui.value.curriculum.flashcards
        "Due" -> {
            val today = AdaptiveEngine.todayIso()
            _ui.value.curriculum.flashcards.filter { fc ->
                val srs = _ui.value.progress.flashcardSrs[fc.id.toString()]
                srs == null || srs.nextDueDate.isBlank() || srs.nextDueDate <= today
            }
        }
        else -> _ui.value.curriculum.flashcards.filter { it.category == cat }
    }

    fun flipFlashcard() = _ui.update { it.copy(flashFlipped = !it.flashFlipped) }

    fun stepFlashcard(delta: Int) {
        val size = _ui.value.flashOrder.size
        if (size == 0) return
        val next = (_ui.value.flashIndex + delta + size) % size
        _ui.update { it.copy(flashIndex = next, flashFlipped = false) }
    }

    fun shuffleFlashcards() {
        _ui.update { it.copy(flashOrder = it.flashOrder.shuffled(), flashIndex = 0, flashFlipped = false) }
    }

    fun rateFlashcard(knewIt: Boolean) {
        val st = _ui.value
        val id = st.flashOrder.getOrNull(st.flashIndex) ?: return
        val key = id.toString()
        updateProgress { p ->
            val updatedSrs = AdaptiveEngine.updateFlashcardSrs(p.flashcardSrs[key], knewIt)
            val updatedKnown = if (knewIt) p.known + (key to true) else p.known - key
            p.copy(
                known = updatedKnown,
                flashcardSrs = p.flashcardSrs + (key to updatedSrs),
            )
        }
        if (st.flashCategory == "Due" && knewIt) {
            val remaining = st.flashOrder.filter { it != id }
            val nextIdx = if (remaining.isEmpty()) 0 else st.flashIndex.coerceAtMost(remaining.lastIndex)
            _ui.update { it.copy(flashOrder = remaining, flashIndex = nextIdx, flashFlipped = false) }
        } else {
            stepFlashcard(1)
        }
    }

    // ===== Rapid-Fire Quiz =====
    fun startQuiz() {
        val total = _ui.value.curriculum.quiz.size
        if (total == 0) return
        val order = (0 until total).shuffled().take(10)
        _ui.update { it.copy(quiz = QuizUiState(order = order, at = 0, score = 0, picked = -1)) }
    }

    fun answerQuiz(optIndex: Int) {
        val qz = _ui.value.quiz ?: return
        if (qz.picked != -1) return
        val q = _ui.value.curriculum.quiz.getOrNull(qz.order.getOrNull(qz.at) ?: -1) ?: return
        val right = optIndex == q.correctIndex
        val newScore = qz.score + if (right) 1 else 0
        recordCompetency(
            axis = classifyQuizAxis(q.question),
            delta = if (right) 4 else -3,
            strengths = emptyList(),
            struggles = if (right) emptyList() else listOf(q.question.take(32)),
        )
        _ui.update { it.copy(quiz = qz.copy(picked = optIndex, score = newScore)) }
    }

    fun nextQuizQuestion() {
        val qz = _ui.value.quiz ?: return
        val nextAt = qz.at + 1
        if (nextAt >= qz.order.size) {
            if (qz.score > _ui.value.progress.quizBest) {
                updateProgress { it.copy(quizBest = qz.score) }
            }
        }
        _ui.update { it.copy(quiz = qz.copy(at = nextAt, picked = -1)) }
    }

    // ===== Question Bank =====
    fun updateBankQuery(q: String) = _ui.update { it.copy(bankQuery = q) }

    fun toggleBankQuestion(key: String) {
        updateProgress { p ->
            val next = !(p.bank[key] ?: false)
            p.copy(bank = p.bank + (key to next))
        }
    }

    // ===== AI Tutor Chat & Key Settings =====
    fun updateChatDraft(text: String) = _ui.update { it.copy(chatDraft = text) }

    fun sendChatPrompt(customText: String? = null) {
        val text = (customText ?: _ui.value.chatDraft).trim()
        if (text.isBlank() || _ui.value.chatBusy) return
        val userMsg = ChatMessage(role = "user", text = text, timestampIso = Instant.now().toString())
        val history = (_ui.value.progress.chatHistory + userMsg).takeLast(24)
        updateProgress { it.copy(chatHistory = history) }
        _ui.update { it.copy(chatDraft = if (customText == null) "" else it.chatDraft, chatBusy = true, chatError = "") }

        val st = _ui.value
        val ctx = aiClient.buildContextSummary(st.curriculum, st.progress, st.teacher?.topic, st.teacher?.stage)
        val sys = aiClient.buildSystemPrompt(ctx, st.progress.hinglish)

        viewModelScope.launch {
            val res = aiClient.sendChat(st.keyConfig, history, sys)
            res.onSuccess { reply ->
                val graphRegex = Regex("\\[GRAPH:axis=([a-z]+),\\s*delta=([+-]?\\d+),\\s*tag=([^\\]]+)\\]", RegexOption.IGNORE_CASE)
                val match = graphRegex.find(reply.text)
                val cleanText = reply.text.replace(graphRegex, "").trim()
                if (match != null) {
                    val axis = match.groupValues[1].lowercase().takeIf {
                        it in setOf("dsa", "complexity", "coding", "java", "data", "design")
                    } ?: "dsa"
                    val delta = (match.groupValues[2].toIntOrNull() ?: 0).coerceIn(-6, 8)
                    val tag = match.groupValues[3].trim().take(36)
                    if (delta != 0) {
                        recordCompetency(
                            axis = axis,
                            delta = delta,
                            strengths = if (delta > 0 && tag.isNotBlank()) listOf(tag) else emptyList(),
                            struggles = if (delta < 0 && tag.isNotBlank()) listOf(tag) else emptyList(),
                        )
                        val sign = if (delta > 0) "+$delta" else "$delta"
                        showToast("Intelligence Graph updated · ${axis.uppercase()} $sign ($tag)")
                    }
                }
                val aiMsg = ChatMessage(
                    role = "assistant",
                    text = cleanText,
                    provider = reply.provider,
                    timestampIso = Instant.now().toString(),
                )
                updateProgress { p -> p.copy(chatHistory = (p.chatHistory + aiMsg).takeLast(24)) }
                _ui.update { it.copy(chatBusy = false) }
                if (_ui.value.progress.ttsEnabled) speak(cleanText)
            }.onFailure { err ->
                _ui.update { it.copy(chatBusy = false, chatError = err.message ?: "AI request failed.") }
            }
        }
    }

    fun clearChatHistory() {
        updateProgress(pushOnly = true) { it.copy(chatHistory = emptyList()) }
        showToast("Chat history cleared")
    }

    fun toggleFeedbackSheet(show: Boolean) = _ui.update {
        it.copy(feedback = it.feedback.copy(open = show, error = ""))
    }

    fun updateFeedbackDraft(text: String) = _ui.update {
        it.copy(feedback = it.feedback.copy(rawTranscript = text, error = "", uploadedUrl = ""))
    }

    fun refineFeedbackWithAi() {
        val raw = _ui.value.feedback.rawTranscript.trim()
        if (raw.isBlank() || _ui.value.feedback.refining) return
        val ctx = "${_ui.value.tab.name} / ${_ui.value.teacher?.topic?.title ?: _ui.value.practiceSub.name}"
        _ui.update { it.copy(feedback = it.feedback.copy(refining = true, error = "", uploadedUrl = "")) }
        viewModelScope.launch {
            val res = aiClient.refineSpokenFeedback(_ui.value.keyConfig, raw, ctx)
            val refined = res.getOrElse {
                RefinedFeedback(
                    title = "[Feedback] ${raw.take(60)}",
                    category = "User Feedback",
                    markdownBody = "### Refined Feedback\n- $raw\n\n---\n*Submitted from PrepBoard Android · Context: $ctx*",
                )
            }
            _ui.update { it.copy(feedback = it.feedback.copy(refining = false, refined = refined)) }
        }
    }

    fun submitFeedbackToGithub() {
        val ref = _ui.value.feedback.refined ?: return
        if (_ui.value.feedback.uploading) return
        _ui.update { it.copy(feedback = it.feedback.copy(uploading = true, error = "")) }
        viewModelScope.launch {
            val res = aiClient.submitGithubFeedbackIssue(_ui.value.keyConfig.githubToken, ref)
            res.onSuccess { url ->
                _ui.update { it.copy(feedback = it.feedback.copy(uploading = false, uploadedUrl = url)) }
                showToast("Feedback uploaded to GitHub!")
            }.onFailure { err ->
                _ui.update { it.copy(feedback = it.feedback.copy(uploading = false, error = err.message ?: "Upload failed")) }
            }
        }
    }

    fun buildGithubFeedbackUrl(): String {
        val ref = _ui.value.feedback.refined ?: RefinedFeedback(
            title = "[Feedback] ${_ui.value.feedback.rawTranscript.trim().take(60)}",
            category = "Feedback",
            markdownBody = _ui.value.feedback.rawTranscript.trim(),
        )
        val encTitle = java.net.URLEncoder.encode(ref.title, "UTF-8")
        val encBody = java.net.URLEncoder.encode("**Category:** ${ref.category}\n\n${ref.markdownBody}", "UTF-8")
        return "https://github.com/kaushal349/ankita_tutor/issues/new?labels=feedback&title=$encTitle&body=$encBody"
    }

    fun saveApiKeys(geminiKey: String, groqKey: String, geminiModel: String, groqModel: String, githubToken: String = _ui.value.keyConfig.githubToken) {
        val next = _ui.value.keyConfig.copy(
            geminiKey = geminiKey.trim(),
            groqKey = groqKey.trim(),
            githubToken = githubToken.trim(),
            geminiModel = geminiModel.trim().ifBlank { AiKeyConfig.DEFAULT_GEMINI_MODEL },
            groqModel = groqModel.trim().ifBlank { AiKeyConfig.DEFAULT_GROQ_MODEL },
        )
        _ui.update { it.copy(keyConfig = next, showKeySettings = false) }
        viewModelScope.launch {
            withContext(Dispatchers.IO) { keyStore.save(next) }
            // Authoritative pushOnly so removing/updating a single key updates Drive without resurrecting old keys
            scheduleDriveAutoSync(pushOnly = true)
        }
        showToast(
            if (_ui.value.cloudSync.hasDriveLink) "Keys saved in Keystore & backed up to private Google Drive"
            else "Keys saved securely in Android Keystore",
        )
    }

    fun clearApiKeys() {
        viewModelScope.launch {
            val reloaded = withContext(Dispatchers.IO) {
                keyStore.clearKeys()
                keyStore.load()
            }
            _ui.update { it.copy(keyConfig = reloaded) }
            // Authoritative pushOnly so cleared keys are also wiped from Drive backup (never resurrected!)
            scheduleDriveAutoSync(pushOnly = true)
            showToast("API keys cleared locally & from Drive backup")
        }
    }

    // ===== Progress, Reminders & JSON Export/Import =====
    fun setReminderConfig(enabled: Boolean, hour: Int) {
        val clamped = hour.coerceIn(6, 22)
        StudyReminderScheduler.scheduleOrCancel(getApplication(), enabled, clamped)
        updateProgress { it.copy(reminderEnabled = enabled, reminderHour = clamped) }
        showToast(if (enabled) "Daily reminder set for $clamped:00" else "Daily reminder paused")
    }

    fun exportProgressJson(): String = repository.encodeExportJson(_ui.value.progress)

    fun importProgressJson(raw: String) {
        val res = repository.parseAndMergeImport(_ui.value.progress, raw)
        res.onSuccess { merged ->
            updateProgress { merged }
            val systemDark = (getApplication<Application>().resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            val resolvedTheme = if (merged.themeMode.equals("SYSTEM", ignoreCase = true)) {
                if (systemDark) AppThemeId.EMERALD_DARK else AppThemeId.EMERALD_LIGHT
            } else {
                AppThemeId.fromKey(merged.themeMode)
            }
            _ui.update { it.copy(appTheme = resolvedTheme) }
            showToast("Progress merged cleanly!")
        }.onFailure { err ->
            showToast("Invalid progress JSON: ${err.message}")
        }
    }

    fun resetAllProgress() {
        val fresh = UserProgress(themeMode = _ui.value.appTheme.key, hinglish = _ui.value.progress.hinglish)
        updateProgress(pushOnly = true) { fresh }
        selectFlashCategory(_ui.value.flashCategory)
        showToast("Progress reset cleanly")
    }

    // ===== Competency Intelligence Graph Helpers =====
    private fun axisForTopic(topic: TeacherTopic): String {
        val p = topic.pillar.lowercase()
        val id = topic.id.lowercase()
        return when {
            id.contains("bigo") || id.contains("complex") -> "complexity"
            p.contains("dsa") -> "dsa"
            p.contains("java") || p.contains("spring") || id == "spring" -> "java"
            p.contains("mysql") || p.contains("sql") || p.contains("data") || p.contains("redis") || id == "sql" -> "data"
            p.contains("system") || p.contains("payment") || p.contains("k8s") || p.contains("devops") || p.contains("design") || id == "k8s" || id == "lld" -> "design"
            else -> "coding"
        }
    }

    private fun classifyQuizAxis(qText: String): String {
        val s = qText.lowercase()
        return when {
            Regex("big-o|o\\(|time complex|space complex|master theorem|amortized").containsMatchIn(s) -> "complexity"
            Regex("mysql|index|mvcc|acid|isolat|b\\+tree|sql|redis|cache|lock|deadlock").containsMatchIn(s) -> "data"
            Regex("design|idempoten|outbox|kafka|webhook|shard|rate limit|circuit|k8s|kubernetes|microservice|payment").containsMatchIn(s) -> "design"
            Regex("java|jvm|gc|spring|bean|transactional|thread|volatile|hashmap|concurrent|stream|virtual").containsMatchIn(s) -> "java"
            Regex("two sum|sliding window|dp|dynamic|bfs|dfs|heap|tree|graph|stack|linked|binary search|subarray|interval").containsMatchIn(s) -> "dsa"
            else -> "coding"
        }
    }

    private fun recordCompetency(
        axis: String,
        delta: Int,
        strengths: List<String> = emptyList(),
        struggles: List<String> = emptyList(),
        scanSummary: GradedScanSummary? = null,
    ) {
        updateProgress { p ->
            val cg = p.competencyGraph
            val curVal = cg.axes[axis] ?: 30
            val nextAxes = cg.axes + (axis to (curVal + delta).coerceIn(5, 100))
            val nextStrengths = cg.strengths.toMutableMap()
            strengths.forEach { tag ->
                val clean = tag.trim()
                if (clean.isNotBlank()) nextStrengths[clean] = (nextStrengths[clean] ?: 0) + 1
            }
            val nextStruggles = cg.struggles.toMutableMap()
            struggles.forEach { tag ->
                val clean = tag.trim()
                if (clean.isNotBlank()) nextStruggles[clean] = (nextStruggles[clean] ?: 0) + 1
            }
            val nextHistory = if (scanSummary != null) {
                (listOf(scanSummary) + cg.scanHistory).take(15)
            } else {
                cg.scanHistory
            }
            p.copy(
                competencyGraph = cg.copy(
                    axes = nextAxes,
                    strengths = nextStrengths,
                    struggles = nextStruggles,
                    scanHistory = nextHistory,
                ),
            )
        }
    }

    private fun recordPaperCompetency(question: String, review: AnnotatedPaperReview) {
        val delta = when (review.verdict) {
            "alone" -> 10
            "hint" -> 2
            else -> -6
        }
        val summary = GradedScanSummary(
            question = question,
            date = AdaptiveEngine.todayIso(),
            score = review.score,
            verdict = review.verdict,
            struggles = review.struggleTags,
        )
        recordCompetency(
            axis = "coding",
            delta = delta,
            strengths = review.strengthTags,
            struggles = review.struggleTags,
            scanSummary = summary,
        )
        if (!review.timeComplexityWritten || !review.spaceComplexityWritten) {
            recordCompetency(axis = "complexity", delta = -4, struggles = listOf("Write Time & Space Big-O on paper"))
        } else {
            recordCompetency(axis = "complexity", delta = 4)
        }
    }

    fun buildMissingComplexityPrompt(missingTime: Boolean, missingSpace: Boolean, hinglish: Boolean): String {
        // Always clean English on screen!
        return when {
            missingTime && missingSpace -> "Quick check: Time Complexity and Space Complexity were not written on the page. Could you tell me aloud what the Time and Space complexity of your solution is?"
            missingTime -> "You wrote Space Complexity, but Time Complexity is missing from the page. Could you state the Time Complexity aloud?"
            else -> "You wrote Time Complexity, but Space Complexity is missing from the page. Could you state the Space Complexity aloud?"
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopTimer()
        stopLiveCode()
        prepJob?.cancel()
        stopSpeaking()
        voiceCoach.release()
    }
}
