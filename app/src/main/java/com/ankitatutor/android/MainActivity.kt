package com.ankitatutor.android

import android.Manifest
import android.accounts.AccountManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.ankitatutor.android.ui.components.AppIcons
import com.ankitatutor.android.ui.components.WhiteboardPlayer
import com.ankitatutor.android.ui.screens.AiTutorScreen
import com.ankitatutor.android.ui.screens.ApiKeySettingsDialog
import com.ankitatutor.android.ui.screens.LearnScreen
import com.ankitatutor.android.ui.screens.PracticeScreen
import com.ankitatutor.android.ui.screens.ProgressScreen
import com.ankitatutor.android.ui.theme.AnkitaTutorTheme
import com.ankitatutor.android.ui.theme.AppThemeId
import com.ankitatutor.android.ui.theme.TutorTheme
import com.ankitatutor.android.ui.viewmodel.LearnView
import com.ankitatutor.android.ui.viewmodel.MainTab
import com.ankitatutor.android.ui.viewmodel.PrepBoardUiState
import com.ankitatutor.android.ui.viewmodel.PrepBoardViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {

    private val vm: PrepBoardViewModel by viewModels()

    private var pendingCameraUri: Uri? = null
    private var pendingMicTarget: String? = null
    private var pendingMicCallback: ((String) -> Unit)? = null

    private val requestNotifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ -> }

    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { saved ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (saved && uri != null) {
            vm.loadPaperPhotoUri(uri)
        } else if (!saved) {
            vm.showToast("Camera capture cancelled")
        }
    }

    private val pickGalleryLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) vm.loadPaperPhotoUri(uri)
    }

    private val exportJsonLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val payload = vm.exportProgressJson()
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Unable to open destination file")
                }
            }
            res.onSuccess { vm.showToast("Progress exported to JSON") }
                .onFailure { vm.showToast("Export failed: ${it.message}") }
        }
    }

    private val importJsonLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw IllegalStateException("Empty file")
                }
            }
            res.onSuccess { raw -> vm.importProgressJson(raw) }
                .onFailure { vm.showToast("Import failed: ${it.message}") }
        }
    }

    private val linkDriveCreateLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) vm.linkGoogleDriveUri(uri)
    }

    private val linkDriveOpenLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) vm.linkGoogleDriveUri(uri)
    }

    private val googleAccountLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { res ->
        val email = res.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        if (!email.isNullOrBlank()) {
            vm.setGoogleAccount(email)
        }
    }

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val target = pendingMicTarget
        val cb = pendingMicCallback
        pendingMicTarget = null
        pendingMicCallback = null
        if (granted && target != null && cb != null) {
            vm.startListening(target, cb)
        } else if (!granted) {
            vm.showToast("Microphone permission is needed for voice practice")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.getString(KEY_PENDING_CAMERA_URI)?.let { raw ->
            pendingCameraUri = Uri.parse(raw)
        }
        enableEdgeToEdge()

        setContent {
            LaunchedEffect(Unit) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    requestNotifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            val ui by vm.ui.collectAsStateWithLifecycle()
            val isFullscreen = ui.fullscreenSpec != null

            // Sync status/nav bar appearance with theme & immersive cinema fullscreen
            LaunchedEffect(ui.appTheme.isDark, isFullscreen) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !ui.appTheme.isDark && !isFullscreen
                controller.isAppearanceLightNavigationBars = !ui.appTheme.isDark && !isFullscreen
                if (isFullscreen) {
                    controller.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
            }

            // Auto-rotate to landscape + keep screen awake in Movie Fullscreen mode, restore on exit!
            DisposableEffect(isFullscreen) {
                requestedOrientation = if (isFullscreen) {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
                if (isFullscreen) {
                    window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    if (isFullscreen) {
                        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
            }

            AnkitaTutorTheme(appTheme = ui.appTheme) {
                PrepBoardRoot(
                    ui = ui,
                    vm = vm,
                    onLaunchCamera = { launchCameraForPaperScan() },
                    onLaunchGallery = { pickGalleryLauncher.launch("image/*") },
                    onRequestMic = { target, cb -> requestMicAndListen(target, cb) },
                    onExportJson = { exportJsonLauncher.launch("prepboard-progress.json") },
                    onImportJson = { importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    onGoogleSignIn = { launchGoogleAccountPicker() },
                    onLinkDriveNew = { linkDriveCreateLauncher.launch("prepboard-drive-sync.json") },
                    onLinkDriveExisting = { linkDriveOpenLauncher.launch(arrayOf("application/json", "*/*")) },
                    onOpenExternalUrl = { url ->
                        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            .onFailure { vm.showToast("Could not open browser") }
                    },
                    onMoveToBackground = { moveTaskToBack(true) },
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pendingCameraUri?.let { outState.putString(KEY_PENDING_CAMERA_URI, it.toString()) }
    }

    override fun onPause() {
        super.onPause()
        vm.stopListening()
    }

    override fun onStop() {
        super.onStop()
        vm.stopSpeaking()
        vm.stopLiveCode()
    }

    private fun launchGoogleAccountPicker() {
        runCatching {
            val intent = AccountManager.newChooseAccountIntent(
                null,
                null,
                arrayOf("com.google"),
                null,
                null,
                null,
                null,
            )
            googleAccountLauncher.launch(intent)
        }.onFailure {
            vm.showToast("Add a Google account in Android Settings to sign in")
        }
    }

    private fun launchCameraForPaperScan() {
        runCatching {
            val dir = File(cacheDir, "camera_scans").apply { mkdirs() }
            dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(4)?.forEach { runCatching { it.delete() } }
            val photoFile = File(dir, "paper_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", photoFile)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        }.onFailure { err ->
            vm.showToast("Camera unavailable: ${err.message}")
        }
    }

    private fun requestMicAndListen(target: String, onText: (String) -> Unit) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            vm.startListening(target, onText)
        } else {
            pendingMicTarget = target
            pendingMicCallback = onText
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    companion object {
        private const val KEY_PENDING_CAMERA_URI = "prepboard_pending_camera_uri"
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PrepBoardRoot(
    ui: PrepBoardUiState,
    vm: PrepBoardViewModel,
    onLaunchCamera: () -> Unit,
    onLaunchGallery: () -> Unit,
    onRequestMic: (target: String, onText: (String) -> Unit) -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onLinkDriveNew: () -> Unit,
    onLinkDriveExisting: () -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onMoveToBackground: () -> Unit,
) {
    val fullscreenSpec = ui.fullscreenSpec
    // Immersive theater mode hides TopAppBar & Bottom NavigationBar during lessons & galleries!
    val hideChrome = fullscreenSpec != null ||
        (ui.tab == MainTab.LEARN && (ui.teacher != null || ui.galleryTopicId != null))

    BackHandler {
        when {
            fullscreenSpec != null -> vm.closeFullscreenBoard()
            ui.feedback.open -> vm.toggleFeedbackSheet(false)
            ui.articleReader.open -> vm.closeArticleReader()
            ui.showThemeSheet -> vm.toggleThemeSheet(false)
            ui.showVoiceSheet -> vm.toggleVoiceSheet(false)
            ui.showKeySettings -> vm.toggleKeySettings(false)
            ui.tab == MainTab.LEARN && ui.teacher != null -> vm.exitTeacher()
            ui.tab == MainTab.LEARN && ui.openDayId != null -> vm.closeCourseDay()
            ui.tab == MainTab.LEARN && ui.galleryTopicId != null -> vm.openGalleryTopic(null)
            ui.tab == MainTab.LEARN && ui.learnView != LearnView.HUB -> vm.openLearnView(LearnView.HUB)
            ui.tab != MainTab.LEARN -> vm.selectTab(MainTab.LEARN)
            else -> onMoveToBackground()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                if (!hideChrome) {
                    TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "P",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                }
                            }
                            Column {
                                Text("PrepBoard", style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    },
                    actions = {
                        // Crisp monochrome HI / EN language pill
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (ui.progress.hinglish) MaterialTheme.colorScheme.primaryContainer else TutorTheme.colors.surface2,
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .clickable { vm.toggleHinglish() },
                        ) {
                            Text(
                                text = if (ui.progress.hinglish) "Voice: IN" else "Voice: EN",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (ui.progress.hinglish) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            )
                        }
                        IconButton(onClick = { vm.toggleThemeSheet(true) }) {
                            Icon(
                                imageVector = AppIcons.Palette,
                                contentDescription = "Themes",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        IconButton(onClick = { vm.toggleVoiceSheet(true) }) {
                            Icon(
                                imageVector = AppIcons.VolumeUp,
                                contentDescription = "Voice Studio",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (!hideChrome) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                ) {
                    val tabs = listOf(
                        Triple(MainTab.LEARN, AppIcons.Learn, "Learn"),
                        Triple(MainTab.PRACTICE, AppIcons.Practice, "Practice"),
                        Triple(MainTab.AI, AppIcons.AiSpark, "AI Mentor"),
                        Triple(MainTab.PROGRESS, AppIcons.Analytics, "Progress"),
                    )
                    tabs.forEach { (tab, icon, label) ->
                        NavigationBarItem(
                            selected = ui.tab == tab,
                            onClick = { vm.selectTab(tab) },
                            icon = {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding(),
        ) {
            if (!ui.loaded) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                when (ui.tab) {
                    MainTab.LEARN -> LearnScreen(ui = ui, vm = vm, onRequestMic = onRequestMic)
                    MainTab.PRACTICE -> PracticeScreen(
                        ui = ui,
                        vm = vm,
                        onLaunchCamera = onLaunchCamera,
                        onLaunchGallery = onLaunchGallery,
                        onRequestMic = onRequestMic,
                    )
                    MainTab.AI -> AiTutorScreen(ui = ui, vm = vm, onRequestMic = onRequestMic)
                    MainTab.PROGRESS -> ProgressScreen(
                        ui = ui,
                        vm = vm,
                        onExportJson = onExportJson,
                        onImportJson = onImportJson,
                        onGoogleSignIn = onGoogleSignIn,
                        onLinkDriveNew = onLinkDriveNew,
                        onLinkDriveExisting = onLinkDriveExisting,
                    )
                }
            }
        }
    }

        // Dedicated Fullscreen Landscape Cinema Whiteboard Overlay with safe display-cutout & corner margins!
        if (fullscreenSpec != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (ui.chalkMode) Color(0xFF06110E) else Color(0xFF101816))
                    .displayCutoutPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 14.dp),
            ) {
                WhiteboardPlayer(
                    spec = fullscreenSpec,
                    hinglish = ui.progress.hinglish,
                    chalkMode = ui.chalkMode,
                    narrateEnabled = ui.narrateEnabled,
                    speechRate = ui.progress.speechRate,
                    prepActive = ui.prepActive,
                    prepDone = ui.prepDone,
                    prepTotal = ui.prepTotal,
                    isFullscreen = true,
                    autoPlayOnStart = true,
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
                    onToggleFullscreen = { vm.closeFullscreenBoard() },
                    onPrepareLesson = { slides -> vm.prepareLessonAudio(slides) },
                    onSpeak = { txt, done -> vm.speak(txt, onDone = done) },
                    onStopSpeaking = { vm.stopSpeaking() },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Floating Toast Pill (visible in BOTH portrait & Landscape Cinema Fullscreen!)
        ui.toastMessage?.let { msg ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }

    // Global API Key Settings Dialog (accessible from ANY screen — zero dead-ends!)
    if (ui.showKeySettings) {
        ApiKeySettingsDialog(ui = ui, vm = vm)
    }

    // Voice-to-AI-Refined GitHub Feedback Sheet
    if (ui.feedback.open) {
        val fb = ui.feedback
        ModalBottomSheet(
            onDismissRequest = { vm.toggleFeedbackSheet(false) },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Voice Feedback -> GitHub", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "Speak your feedback in Hinglish or English. AI refines it into structured bullets and uploads it under the `feedback` label on GitHub.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TutorTheme.colors.muted,
                )
                androidx.compose.material3.OutlinedTextField(
                    value = fb.rawTranscript,
                    onValueChange = { vm.updateFeedbackDraft(it) },
                    label = { Text("Speak or type your raw feedback...") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            onRequestMic("voice_feedback") { spoken -> vm.updateFeedbackDraft(spoken) }
                        },
                    ) {
                        Icon(AppIcons.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (ui.isListening && ui.listeningTarget == "voice_feedback") "Stop Mic" else "Speak Feedback")
                    }
                    Button(
                        onClick = { vm.refineFeedbackWithAi() },
                        enabled = !fb.refining && fb.rawTranscript.isNotBlank(),
                    ) {
                        Text(if (fb.refining) "Refining..." else "Refine with AI")
                    }
                }

                fb.refined?.let { ref ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = TutorTheme.colors.surface2,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${ref.category.uppercase()} · LABEL: feedback", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(ref.title, style = MaterialTheme.typography.titleSmall)
                            com.ankitatutor.android.ui.components.RichFormattedText(
                                raw = ref.markdownBody,
                                baseStyle = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (ui.keyConfig.githubToken.isNotBlank()) {
                            Button(
                                onClick = { vm.submitFeedbackToGithub() },
                                enabled = !fb.uploading,
                            ) {
                                Text(if (fb.uploading) "Uploading..." else "Upload Directly to GitHub")
                            }
                        }
                        Button(onClick = { onOpenExternalUrl(vm.buildGithubFeedbackUrl()) }) {
                            Text("Submit on GitHub (Pre-filled)")
                        }
                    }
                }

                if (fb.uploadedUrl.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Uploaded to GitHub under `feedback`!", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(fb.uploadedUrl, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }
                if (fb.error.isNotBlank()) {
                    Text(fb.error, color = TutorTheme.colors.rose, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }

    // Theme Picker Modal Bottom Sheet
    if (ui.showThemeSheet) {
        ModalBottomSheet(
            onDismissRequest = { vm.toggleThemeSheet(false) },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Appearance", style = MaterialTheme.typography.titleLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AppThemeId.entries.forEach { theme ->
                        val sel = ui.appTheme == theme
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (sel) MaterialTheme.colorScheme.primaryContainer else TutorTheme.colors.surface2,
                            border = BorderStroke(
                                if (sel) 2.dp else 1.dp,
                                if (sel) MaterialTheme.colorScheme.primary else TutorTheme.colors.hairline,
                            ),
                            modifier = Modifier.clickable {
                                vm.setTheme(theme)
                                vm.toggleThemeSheet(false)
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(theme.swatchPrimary),
                                )
                                Column {
                                    Text(theme.label, style = MaterialTheme.typography.labelLarge)
                                    Text(theme.modeLabel, style = MaterialTheme.typography.labelSmall, color = TutorTheme.colors.muted)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Voice Studio Modal Bottom Sheet
    if (ui.showVoiceSheet) {
        ModalBottomSheet(
            onDismissRequest = { vm.toggleVoiceSheet(false) },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Teacher Voice Studio", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = if (ui.keyConfig.geminiKey.isNotBlank()) {
                        "Using Gemini 3.8 Neural Voice (cached offline on disk) with Google hi-IN / en-IN neural fallback."
                    } else {
                        "Using on-device Google Neural Voice (hi-IN for Hindi/Hinglish, en-IN for pure English). Add a free Gemini key for ultra-natural studio voice."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TutorTheme.colors.muted,
                )

                Text("Voice Persona", style = MaterialTheme.typography.labelLarge)
                val voices = listOf("Kore", "Aoede", "Puck", "Charon", "Fenrir", "Leda")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    voices.forEach { v ->
                        val sel = ui.keyConfig.tutorVoice.equals(v, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (sel) MaterialTheme.colorScheme.primary else TutorTheme.colors.surface2,
                            modifier = Modifier.clickable {
                                vm.updateVoiceSettings(v, ui.keyConfig.tutorStyle)
                            },
                        ) {
                            Text(
                                text = v,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Playback Speed", style = MaterialTheme.typography.titleSmall)
                    OutlinedButton(onClick = { vm.cycleSpeechRate() }) {
                        Text("${String.format("%.2f", ui.progress.speechRate).trimEnd('0').trimEnd('.')}x")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Auto-read AI Mentor replies", style = MaterialTheme.typography.titleSmall)
                    Switch(
                        checked = ui.progress.ttsEnabled,
                        onCheckedChange = { vm.toggleAutoTts(it) },
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { vm.auditionVoice() }) {
                        Icon(AppIcons.Play, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Audition Voice")
                    }
                    OutlinedButton(onClick = { vm.stopSpeaking() }) { Text("Stop") }
                    if (ui.keyConfig.geminiKey.isBlank()) {
                        OutlinedButton(onClick = {
                            vm.toggleVoiceSheet(false)
                            vm.toggleKeySettings(true)
                        }) {
                            Text("Add Key")
                        }
                    }
                }
            }
        }
    }
}
