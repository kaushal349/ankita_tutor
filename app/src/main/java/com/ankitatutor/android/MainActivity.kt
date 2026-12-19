package com.ankitatutor.android

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.ankitatutor.android.ui.screens.AiTutorScreen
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
import java.io.File

class MainActivity : ComponentActivity() {

    private val vm: PrepBoardViewModel by viewModels()

    private var pendingCameraUri: Uri? = null
    private var pendingMicTarget: String? = null
    private var pendingMicCallback: ((String) -> Unit)? = null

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
            res.onSuccess { vm.showToast("Progress exported to JSON!") }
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

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ -> Unit }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.getString(KEY_PENDING_CAMERA_URI)?.let { raw ->
            pendingCameraUri = Uri.parse(raw)
        }
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val ui by vm.ui.collectAsStateWithLifecycle()

            LaunchedEffect(ui.appTheme.isDark) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !ui.appTheme.isDark
                controller.isAppearanceLightNavigationBars = !ui.appTheme.isDark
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

    companion object {
        private const val KEY_PENDING_CAMERA_URI = "prepboard_pending_camera_uri"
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
    onMoveToBackground: () -> Unit,
) {
    BackHandler {
        when {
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primary,
                        ) {
                            Text(
                                text = "PB",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        Text("PrepBoard", style = MaterialTheme.typography.titleLarge)
                    }
                },
                actions = {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (ui.progress.hinglish) MaterialTheme.colorScheme.primaryContainer else TutorTheme.colors.surface2,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clickable { vm.toggleHinglish() },
                    ) {
                        Text(
                            text = if (ui.progress.hinglish) "💬 Hinglish" else "💬 English",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (ui.progress.hinglish) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TutorTheme.colors.surface2,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clickable { vm.toggleThemeSheet(true) },
                    ) {
                        Text(
                            text = ui.appTheme.emoji,
                            fontSize = 18.sp,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TutorTheme.colors.surface2,
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .clickable { vm.toggleVoiceSheet(true) },
                    ) {
                        Text(
                            text = "🔊",
                            fontSize = 18.sp,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        )
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                val tabs = listOf(
                    Triple(MainTab.LEARN, "🎓", "Learn"),
                    Triple(MainTab.PRACTICE, "📷", "Practice"),
                    Triple(MainTab.AI, "✨", "AI Tutor"),
                    Triple(MainTab.PROGRESS, "📊", "Progress"),
                )
                tabs.forEach { (tab, emoji, label) ->
                    NavigationBarItem(
                        selected = ui.tab == tab,
                        onClick = { vm.selectTab(tab) },
                        icon = { Text(emoji, fontSize = 20.sp) },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                    )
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
                    )
                }
            }

            // Floating Toast Pill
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
                Text("Choose PrepBoard Theme", style = MaterialTheme.typography.titleLarge)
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
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(theme.swatchPrimary),
                                )
                                Column {
                                    Text("${theme.emoji} ${theme.label}", style = MaterialTheme.typography.labelLarge)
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
                Text("Voice Studio · Gemini 3.8 + Neural TTS", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "Select your teacher voice. Uses Gemini 3.8 TTS disk cache when a Gemini key is added, with instant fallback to Google's on-device neural voice.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TutorTheme.colors.muted,
                )
                val voices = listOf("Kore", "Aoede", "Puck", "Charon", "Fenrir", "Leda")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    voices.forEach { v ->
                        val sel = ui.keyConfig.tutorVoice.equals(v, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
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
                    Text("Auto-read AI replies aloud", style = MaterialTheme.typography.titleSmall)
                    Switch(
                        checked = ui.progress.ttsEnabled,
                        onCheckedChange = { vm.toggleAutoTts(it) },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { vm.auditionVoice() }) { Text("▶ Audition Voice") }
                    OutlinedButton(onClick = { vm.stopSpeaking() }) { Text("⏹ Stop") }
                }
            }
        }
    }
}
