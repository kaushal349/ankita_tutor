package com.ankitatutor.android

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.WebViewAssetLoader
import com.ankitatutor.android.data.model.AiKeyConfig
import com.ankitatutor.android.data.storage.SecureKeyStore
import com.ankitatutor.android.notifications.StudyReminderScheduler
import com.ankitatutor.android.ui.theme.AnkitaTutorTheme
import com.ankitatutor.android.voice.VoiceCoachManager
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {

    private lateinit var voiceCoach: VoiceCoachManager
    private lateinit var assetLoader: WebViewAssetLoader
    private lateinit var secureKeyStore: SecureKeyStore
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private var webView: WebView? = null

    private val surfaceBgColor = mutableStateOf(Color(0xFFF4F7F5))

    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var pendingCameraUri: Uri? = null
    private var pendingCameraFile: File? = null
    private var pendingMicTargetId: String? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val callback = filePathCallback
        filePathCallback = null
        val camUri = pendingCameraUri
        val camFile = pendingCameraFile
        pendingCameraUri = null
        pendingCameraFile = null
        if (callback == null) return@registerForActivityResult

        val uris: Array<Uri>? = when {
            result.resultCode != Activity.RESULT_OK -> null
            result.data?.clipData != null -> {
                val clip = result.data!!.clipData!!
                Array(clip.itemCount) { i -> clip.getItemAt(i).uri }
            }
            result.data?.data != null -> arrayOf(result.data!!.data!!)
            camUri != null && camFile != null && camFile.exists() && camFile.length() > 0L -> arrayOf(camUri)
            else -> null
        }
        if (uris == null || uris.firstOrNull() != camUri) {
            runCatching { camFile?.delete() }
        }
        callback.onReceiveValue(uris)
    }

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val target = pendingMicTargetId
        pendingMicTargetId = null
        if (granted && target != null) {
            beginNativeMic(target)
        } else {
            notifyMicError("Microphone permission denied.")
            notifyMicEnded()
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Best effort for Android 13+ daily study nudges */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        voiceCoach = VoiceCoachManager(this)
        secureKeyStore = SecureKeyStore(applicationContext)
        assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        // Clean up any leftover camera capture temp files from prior sessions
        ioExecutor.execute {
            runCatching {
                cacheDir.listFiles { f -> f.name.startsWith("prepboard_paper_") }?.forEach { it.delete() }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    val wv = webView
                    if (wv == null) {
                        moveTaskToBack(true)
                        return
                    }
                    wv.evaluateJavascript(
                        "(function(){ return window.__handleAndroidBack ? window.__handleAndroidBack() : false; })()",
                    ) { result ->
                        if (result != "true") {
                            moveTaskToBack(true)
                        }
                    }
                }
            },
        )

        setContent {
            AnkitaTutorTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = surfaceBgColor.value,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .safeDrawingPadding(),
                    ) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                createPrepBoardWebView(ctx).also { webView = it }
                            },
                        )
                    }
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createPrepBoardWebView(context: android.content.Context): WebView {
        return WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                allowFileAccess = false
                allowContentAccess = true
                cacheMode = WebSettings.LOAD_DEFAULT
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            }

            addJavascriptInterface(PrepBoardAndroidBridge(), "AndroidBridge")

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest,
                ): WebResourceResponse? {
                    return assetLoader.shouldInterceptRequest(request.url)
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest,
                ): Boolean {
                    val uri = request.url
                    if (uri.host == "appassets.androidplatform.net") {
                        return false
                    }
                    runCatching {
                        startActivity(Intent(Intent.ACTION_VIEW, uri))
                    }
                    return true
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest?) {
                    val req = request ?: return
                    if (req.origin?.host != "appassets.androidplatform.net") {
                        req.deny()
                        return
                    }
                    val allowed = req.resources.filter { res ->
                        when (res) {
                            PermissionRequest.RESOURCE_AUDIO_CAPTURE ->
                                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) ==
                                    PackageManager.PERMISSION_GRANTED
                            else -> false
                        }
                    }.toTypedArray()
                    if (allowed.isNotEmpty()) req.grant(allowed) else req.deny()
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    callback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?,
                ): Boolean {
                    filePathCallback?.onReceiveValue(null)
                    filePathCallback = callback
                    pendingCameraUri = null
                    pendingCameraFile = null

                    val acceptTypes = fileChooserParams?.acceptTypes.orEmpty()
                    val wantsImage = acceptTypes.any { it.contains("image", ignoreCase = true) }

                    val contentIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = if (wantsImage) "image/*" else "*/*"
                    }

                    val chooserIntent = Intent.createChooser(
                        contentIntent,
                        if (wantsImage) "Snap or pick notebook photo" else "Select PrepBoard JSON file",
                    )

                    if (wantsImage) {
                        runCatching {
                            val photoFile = File.createTempFile("prepboard_paper_", ".jpg", cacheDir)
                            val photoUri = FileProvider.getUriForFile(
                                this@MainActivity,
                                "${packageName}.fileprovider",
                                photoFile,
                            )
                            pendingCameraFile = photoFile
                            pendingCameraUri = photoUri
                            val captureIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                                putExtra(MediaStore.EXTRA_OUTPUT, photoUri)
                                clipData = ClipData.newRawUri("notebook_photo", photoUri)
                                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            val resolved = packageManager.queryIntentActivities(
                                captureIntent,
                                PackageManager.MATCH_DEFAULT_ONLY,
                            )
                            resolved.forEach { info ->
                                grantUriPermission(
                                    info.activityInfo.packageName,
                                    photoUri,
                                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION,
                                )
                            }
                            chooserIntent.putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(captureIntent))
                        }
                    }

                    return runCatching {
                        fileChooserLauncher.launch(chooserIntent)
                        true
                    }.getOrElse {
                        filePathCallback?.onReceiveValue(null)
                        filePathCallback = null
                        pendingCameraUri = null
                        pendingCameraFile = null
                        false
                    }
                }
            }

            loadUrl("https://appassets.androidplatform.net/assets/www/index.html")
        }
    }

    private fun beginNativeMic(targetId: String) {
        runOnUiThread {
            voiceCoach.startListening(
                onPartial = { partial ->
                    val js = "window.__onAndroidMicResult && window.__onAndroidMicResult(${JSONObject.quote(targetId)}, ${JSONObject.quote(partial)}, false);"
                    webView?.evaluateJavascript(js, null)
                },
                onError = { msg ->
                    notifyMicError(msg)
                },
                onEnded = {
                    notifyMicEnded()
                },
                onResult = { finalText ->
                    val js = "window.__onAndroidMicResult && window.__onAndroidMicResult(${JSONObject.quote(targetId)}, ${JSONObject.quote(finalText)}, true);"
                    webView?.evaluateJavascript(js, null)
                },
            )
        }
    }

    private fun notifyMicError(msg: String) {
        runOnUiThread {
            val js = "window.__onAndroidMicError && window.__onAndroidMicError(${JSONObject.quote(msg)});"
            webView?.evaluateJavascript(js, null)
        }
    }

    private fun notifyMicEnded() {
        runOnUiThread {
            webView?.evaluateJavascript("window.__onAndroidMicEnded && window.__onAndroidMicEnded();", null)
        }
    }

    private inner class PrepBoardAndroidBridge {

        @JavascriptInterface
        fun isAndroidApp(): Boolean = true

        @JavascriptInterface
        fun speak(text: String, hinglish: Boolean, rate: Float, seqId: Int) {
            runOnUiThread {
                voiceCoach.speak(
                    text = text,
                    hinglishMode = hinglish,
                    rate = rate,
                    onDone = {
                        runOnUiThread {
                            webView?.evaluateJavascript(
                                "window.__onAndroidTtsDone && window.__onAndroidTtsDone($seqId);",
                                null,
                            )
                        }
                    },
                )
            }
        }

        @JavascriptInterface
        fun stopSpeaking() {
            runOnUiThread {
                voiceCoach.stopSpeaking()
            }
        }

        @JavascriptInterface
        fun startMic(targetId: String) {
            runOnUiThread {
                if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED
                ) {
                    beginNativeMic(targetId)
                } else {
                    pendingMicTargetId = targetId
                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }

        @JavascriptInterface
        fun stopMic() {
            runOnUiThread {
                voiceCoach.stopListening()
                notifyMicEnded()
            }
        }

        @JavascriptInterface
        fun exportProgress(jsonPayload: String) {
            runOnUiThread {
                runCatching {
                    val outFile = File(cacheDir, "prepboard-progress.json")
                    outFile.writeText(jsonPayload)
                    val uri = FileProvider.getUriForFile(
                        this@MainActivity,
                        "${packageName}.fileprovider",
                        outFile,
                    )
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, "PrepBoard Progress Backup")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(shareIntent, "Save or share PrepBoard backup"))
                }
            }
        }

        @JavascriptInterface
        fun updateReminder(enabled: Boolean, hour: Int) {
            runCatching {
                StudyReminderScheduler.scheduleOrCancel(
                    context = applicationContext,
                    enabled = enabled,
                    hourOfDay = hour,
                )
            }
        }

        @JavascriptInterface
        fun setThemeAppearance(isDark: Boolean, bgHex: String) {
            runOnUiThread {
                runCatching {
                    val parsed = android.graphics.Color.parseColor(bgHex)
                    surfaceBgColor.value = Color(parsed)
                    val ctrl = WindowInsetsControllerCompat(window, window.decorView)
                    ctrl.isAppearanceLightStatusBars = !isDark
                    ctrl.isAppearanceLightNavigationBars = !isDark
                }
            }
        }

        @JavascriptInterface
        fun getAiKeysJson(): String {
            return runCatching {
                val cfg = secureKeyStore.load()
                JSONObject().apply {
                    put("geminiKey", cfg.geminiKey)
                    put("groqKey", cfg.groqKey)
                    put("geminiModel", cfg.geminiModel)
                    put("groqModel", cfg.groqModel)
                    put("geminiTtsModel", cfg.geminiTtsModel)
                }.toString()
            }.getOrDefault("{}")
        }

        @JavascriptInterface
        fun saveAiKeysJson(jsonStr: String) {
            runCatching {
                val obj = JSONObject(jsonStr)
                val existing = secureKeyStore.load()
                secureKeyStore.save(
                    AiKeyConfig(
                        geminiKey = obj.optString("geminiKey", existing.geminiKey),
                        groqKey = obj.optString("groqKey", existing.groqKey),
                        geminiModel = obj.optString("geminiModel", existing.geminiModel),
                        groqModel = obj.optString("groqModel", existing.groqModel),
                        geminiTtsModel = obj.optString("geminiTtsModel", existing.geminiTtsModel),
                        tutorVoice = existing.tutorVoice,
                        tutorStyle = existing.tutorStyle,
                    ),
                )
            }
        }

        @JavascriptInterface
        fun syncProgressSnapshot(jsonStr: String) {
            ioExecutor.execute {
                runCatching {
                    val out = File(filesDir, "ankita_tutor_progress.json")
                    val tmp = File(filesDir, "ankita_tutor_progress.json.tmp")
                    tmp.writeText(jsonStr)
                    if (!tmp.renameTo(out)) {
                        out.writeText(jsonStr)
                        tmp.delete()
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        voiceCoach.stopSpeaking()
        voiceCoach.stopListening()
        notifyMicEnded()
        runOnUiThread {
            webView?.evaluateJavascript("window.__onAndroidAppPaused && window.__onAndroidAppPaused();", null)
        }
    }

    override fun onDestroy() {
        voiceCoach.release()
        ioExecutor.shutdownNow()
        webView?.destroy()
        webView = null
        super.onDestroy()
    }
}
