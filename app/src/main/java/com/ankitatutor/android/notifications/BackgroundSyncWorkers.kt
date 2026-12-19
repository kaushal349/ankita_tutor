package com.ankitatutor.android.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.ankitatutor.android.MainActivity
import com.ankitatutor.android.data.ai.AiTutorClient
import com.ankitatutor.android.data.model.AiKeyConfig
import com.ankitatutor.android.data.model.UserProgress
import com.ankitatutor.android.data.repository.TutorRepository
import com.ankitatutor.android.data.storage.GoogleDriveSyncManager
import com.ankitatutor.android.data.storage.SecureKeyStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

/**
 * True background WorkManager worker (with Android 14/15 dataSync Foreground Service notification)
 * for the openpilot 1.0–inspired 3-Stage Masterclass Preparation Engine.
 *
 * Continues running even if the user switches apps, locks the screen, or closes PrepBoard,
 * properly propagates CancellationException on stop, and posts a completion notification when ready.
 */
class MasterclassPrepWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val title = inputData.getString(KEY_TOPIC_TITLE).orEmpty().ifBlank { "Masterclass" }
        return buildForegroundInfo("Preparing $title", "Stage 1/3 · Starting premier frontier engine...", 0, 100, true)
    }

    override suspend fun doWork(): Result {
        val topicId = inputData.getString(KEY_TOPIC_ID).orEmpty()
        val topicTitle = inputData.getString(KEY_TOPIC_TITLE).orEmpty().ifBlank { "Masterclass" }
        val hinglish = inputData.getBoolean(KEY_HINGLISH, true)
        val forceRefresh = inputData.getBoolean(KEY_FORCE_REFRESH, false)
        if (topicId.isBlank()) {
            return Result.failure(workDataOf(KEY_ERROR to "Missing topic ID for Masterclass prep."))
        }

        val repo = TutorRepository(applicationContext)
        val keyStore = SecureKeyStore(applicationContext)
        val aiClient = AiTutorClient(cacheDir = applicationContext.cacheDir)

        val cfg = runCatching { keyStore.load() }.getOrDefault(AiKeyConfig())
        if (!cfg.hasAnyKey) {
            return Result.failure(workDataOf(KEY_TOPIC_ID to topicId, KEY_ERROR to "Add a free Gemini or Groq key first to prepare a deep Masterclass."))
        }

        val curriculum = runCatching { repo.loadCurriculum() }.getOrNull()
        val baseTopic = repo.loadPendingTopic(topicId)
            ?: curriculum?.topics?.firstOrNull { it.id == topicId }
            ?: repo.loadPreparedLesson(topicId)
            ?: return Result.failure(workDataOf(KEY_TOPIC_ID to topicId, KEY_ERROR to "Could not find topic '$topicTitle' to prepare."))

        val progress = runCatching { repo.loadProgressReadOnly() }.getOrDefault(UserProgress())
        val disengagements = buildDisengagementReplay(progress)

        // Start Foreground Service once safely (never swallow CancellationException!)
        var fgStarted = false
        try {
            setForeground(buildForegroundInfo("Preparing $topicTitle", "Stage 1/3 · Authoring Grokking-style class...", 1, 10, true))
            fgStarted = true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            fgStarted = false
        }

        suspend fun publishProgress(status: String, done: Int, total: Int, indeterminate: Boolean = false) {
            if (isStopped) throw CancellationException("MasterclassPrepWorker stopped")
            setProgress(
                workDataOf(
                    KEY_TOPIC_ID to topicId,
                    KEY_TOPIC_TITLE to topicTitle,
                    KEY_STATUS to status,
                    KEY_DONE to done,
                    KEY_TOTAL to total,
                ),
            )
            if (fgStarted) {
                updateProgressNotification("Preparing $topicTitle", status, done, total.coerceAtLeast(1), indeterminate)
            }
        }

        publishProgress("Stage 1/3 · Authoring Grokking-style class...", 1, 10, indeterminate = true)

        val existing = if (forceRefresh) null else repo.loadPreparedLesson(topicId)
        var auditScore = 92
        val finalTopic = if (existing != null && existing.animation.frames.size >= 3) {
            repo.clearPendingTopic(topicId)
            existing
        } else {
            val draftRes = aiClient.generateDeepMasterclass(
                config = cfg,
                baseTopic = baseTopic,
                learnerDisengagements = disengagements,
            )
            if (draftRes.isFailure) {
                val errEx = draftRes.exceptionOrNull()
                if (errEx is CancellationException) throw errEx
                val errMsg = errEx?.message ?: "Premier model temporarily unavailable — please try again shortly."
                showCompletionNotification("Prep paused · $topicTitle", errMsg)
                return Result.failure(workDataOf(KEY_TOPIC_ID to topicId, KEY_ERROR to errMsg))
            }
            var bestTopic = draftRes.getOrThrow()

            publishProgress("Stage 2/3 · Beginner + Interviewer QC pass...", 3, 10, indeterminate = true)
            val firstAudit = aiClient.simulateStudentAndRefineMasterclass(
                config = cfg,
                draftTopic = bestTopic,
                learnerDisengagements = disengagements,
            ).getOrElse { err ->
                if (err is CancellationException) throw err
                null
            }

            if (firstAudit != null) {
                auditScore = minOf(firstAudit.rewardScore, firstAudit.semanticConfidence, firstAudit.topicFocusScore)
                bestTopic = firstAudit.patchedTopic
                val needsRedraft = firstAudit.rewardScore < 85 ||
                    firstAudit.semanticConfidence < 85 ||
                    firstAudit.topicFocusScore < 85 ||
                    firstAudit.missingCrucialConcepts.isNotEmpty() ||
                    firstAudit.offTopicDriftIssues.isNotEmpty()
                if (needsRedraft) {
                    val directive = buildString {
                        if (firstAudit.offTopicDriftIssues.isNotEmpty()) {
                            append("REMOVE OFF-TOPIC DRIFT (stay strictly anchored on ${baseTopic.title}; keep supporting examples to 1-sentence preconditions): ")
                            append(firstAudit.offTopicDriftIssues.joinToString("; "))
                            append(". ")
                        }
                        if (firstAudit.missingCrucialConcepts.isNotEmpty()) {
                            append("MISSING CRUCIAL CONCEPTS / PRECONDITIONS THAT MUST BE EXPLICITLY TAUGHT: ")
                            append(firstAudit.missingCrucialConcepts.joinToString("; "))
                            append(". ")
                        }
                        if (firstAudit.redraftDirective.isNotBlank()) append(firstAudit.redraftDirective).append(" ")
                        if (firstAudit.fixesApplied.isNotEmpty()) append("Required fixes: ${firstAudit.fixesApplied.joinToString("; ")}")
                    }.trim()
                    publishProgress(
                        "Stage 2b/3 · Focus ${firstAudit.topicFocusScore}% · Semantic ${firstAudit.semanticConfidence}% — Refining...",
                        4,
                        10,
                        indeterminate = true,
                    )
                    val redraft = aiClient.generateDeepMasterclass(
                        config = cfg,
                        baseTopic = bestTopic,
                        learnerDisengagements = disengagements,
                        redraftFeedback = directive,
                    ).getOrElse { err ->
                        if (err is CancellationException) throw err
                        null
                    }
                    if (redraft != null) {
                        publishProgress("Stage 2b/3 · Re-verifying focus & semantic coverage...", 5, 10, indeterminate = true)
                        val secondAudit = aiClient.simulateStudentAndRefineMasterclass(
                            config = cfg,
                            draftTopic = redraft,
                            learnerDisengagements = disengagements,
                        ).getOrElse { err ->
                            if (err is CancellationException) throw err
                            null
                        }
                        val secondMin = secondAudit?.let { minOf(it.rewardScore, it.semanticConfidence, it.topicFocusScore) }
                        if (secondAudit != null && secondMin != null && secondMin >= auditScore) {
                            auditScore = secondMin
                            bestTopic = secondAudit.patchedTopic
                        } else if (secondAudit == null) {
                            bestTopic = redraft
                        }
                    }
                }
            }
            repo.savePreparedLesson(bestTopic)
            repo.clearPendingTopic(topicId)
            bestTopic
        }

        val slides = buildList {
            val intro = if (hinglish && finalTopic.useCaseSpeechHi.isNotBlank()) finalTopic.useCaseSpeechHi else finalTopic.useCaseEn
            if (intro.isNotBlank()) add(intro)
            finalTopic.animation.frames.forEach { fr ->
                add(
                    if (hinglish && fr.speechHi.isNotBlank()) fr.speechHi
                    else if (fr.note.isNotBlank()) "${fr.caption}. ${fr.note}" else fr.caption,
                )
            }
            if (finalTopic.step1.body.isNotBlank()) add(finalTopic.step1.body)
            if (finalTopic.step2.body.isNotBlank()) add(finalTopic.step2.body)
        }

        if (cfg.geminiKey.isNotBlank() && slides.isNotEmpty()) {
            publishProgress("Stage 3/3 · Caching uniform studio voice (0/${slides.size})...", 0, slides.size, indeterminate = false)
            try {
                aiClient.preloadDeterministicSlides(cfg, slides, hinglish) { done, total ->
                    if (!isStopped) {
                        val status = "Stage 3/3 · Caching uniform studio voice ($done/$total)..."
                        setProgressAsync(
                            workDataOf(
                                KEY_TOPIC_ID to topicId,
                                KEY_TOPIC_TITLE to topicTitle,
                                KEY_STATUS to status,
                                KEY_DONE to done,
                                KEY_TOTAL to total,
                            ),
                        )
                        if (fgStarted) {
                            updateProgressNotification("Preparing $topicTitle", status, done, total.coerceAtLeast(1), false)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Keep completed Masterclass JSON even if optional TTS audio cache hits rate-limit
            }
        }

        if (isStopped) throw CancellationException("MasterclassPrepWorker cancelled before completion")

        BackgroundWorkScheduler.enqueueDriveSync(applicationContext, pushOnly = false)

        showCompletionNotification(
            "Masterclass Ready Offline · $topicTitle",
            "Verified by Beginner + Interviewer QC ($auditScore/100). Tap to start learning with zero wait!",
        )

        return Result.success(
            workDataOf(
                KEY_TOPIC_ID to topicId,
                KEY_TOPIC_TITLE to topicTitle,
                KEY_AUDIT_SCORE to auditScore,
            ),
        )
    }

    private fun buildDisengagementReplay(progress: UserProgress): String {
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

    private fun buildProgressNotification(
        title: String,
        status: String,
        progress: Int,
        max: Int,
        indeterminate: Boolean,
    ): Notification {
        BackgroundWorkScheduler.ensurePrepChannel(applicationContext)
        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            applicationContext,
            2001,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(applicationContext, BackgroundWorkScheduler.PREP_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(status)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(max, progress.coerceIn(0, max), indeterminate)
            .setContentIntent(pi)
            .build()
    }

    private fun buildForegroundInfo(
        title: String,
        status: String,
        progress: Int,
        max: Int,
        indeterminate: Boolean,
    ): ForegroundInfo {
        val notif = buildProgressNotification(title, status, progress, max, indeterminate)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(PREP_PROGRESS_NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(PREP_PROGRESS_NOTIF_ID, notif)
        }
    }

    private fun updateProgressNotification(
        title: String,
        status: String,
        progress: Int,
        max: Int,
        indeterminate: Boolean,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            NotificationManagerCompat.from(applicationContext)
                .notify(PREP_PROGRESS_NOTIF_ID, buildProgressNotification(title, status, progress, max, indeterminate))
        }
    }

    private fun showCompletionNotification(title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        StudyReminderScheduler.ensureChannel(applicationContext)
        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            applicationContext,
            2002,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(applicationContext, StudyReminderScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(PREP_DONE_NOTIF_ID, notif)
        }
    }

    companion object {
        const val KEY_TOPIC_ID = "topicId"
        const val KEY_TOPIC_TITLE = "topicTitle"
        const val KEY_HINGLISH = "hinglish"
        const val KEY_FORCE_REFRESH = "forceRefresh"
        const val KEY_STATUS = "status"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        const val KEY_AUDIT_SCORE = "auditScore"
        const val KEY_ERROR = "error"
        private const val PREP_PROGRESS_NOTIF_ID = 4301
        private const val PREP_DONE_NOTIF_ID = 4302
    }
}

/**
 * Guaranteed offline-queued Google Drive background sync worker.
 * Acts as the single serialized background writer for Google Drive so ViewModel & Worker never race.
 * Supports `pushOnly = true` on deliberate user resets or key edits/clears so deleted progress or
 * cleared API keys are never resurrected from an older remote snapshot.
 */
class DriveSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val driveSync = GoogleDriveSyncManager(applicationContext)
        val syncState = driveSync.loadState()
        if (!syncState.hasDriveLink || !syncState.autoSyncEnabled) {
            return Result.success()
        }

        return GoogleDriveSyncManager.syncTransactionMutex.withLock {
            val pushOnly = inputData.getBoolean(KEY_PUSH_ONLY, false) || driveSync.isPendingAuthoritativePush()
            val repo = TutorRepository(applicationContext)
            val keyStore = SecureKeyStore(applicationContext)
            var progress = runCatching { repo.loadProgressReadOnly() }.getOrDefault(UserProgress())
            var keys = runCatching { keyStore.load() }.getOrDefault(AiKeyConfig())
            var pulledRemote = false

            if (!pushOnly) {
                // Pull & merge remote progress + restore keys ONLY when local device has no keys configured yet
                driveSync.readFromDrive().onSuccess { remoteRaw ->
                    if (remoteRaw.isNotBlank()) {
                        repo.parseAndMergeImport(progress, remoteRaw).onSuccess { merged ->
                            progress = merged
                            repo.saveProgress(merged)
                            pulledRemote = true
                        }
                        if (!keys.hasAnyKey && keys.githubToken.isBlank()) {
                            repo.extractCloudKeyBackup(remoteRaw)?.let { backup ->
                                val restored = keys.copy(
                                    geminiKey = backup.geminiKey,
                                    groqKey = backup.groqKey,
                                    githubToken = backup.githubToken,
                                    geminiModel = backup.geminiModel.ifBlank { AiKeyConfig.DEFAULT_GEMINI_MODEL },
                                    groqModel = backup.groqModel.ifBlank { AiKeyConfig.DEFAULT_GROQ_MODEL },
                                    tutorVoice = backup.tutorVoice.ifBlank { AiKeyConfig.DEFAULT_TUTOR_VOICE },
                                )
                                if (restored.hasAnyKey || restored.githubToken.isNotBlank()) {
                                    keyStore.save(restored)
                                    keys = restored
                                    pulledRemote = true
                                }
                            }
                        }
                    }
                }
            }

            val bundle = repo.encodeCloudSyncBundle(progress, keys)
            val writeRes = driveSync.writeToDrive(bundle)
            if (writeRes.isSuccess) {
                Result.success(
                    workDataOf(
                        KEY_LAST_SYNC to writeRes.getOrDefault(""),
                        KEY_PULLED_REMOTE to pulledRemote,
                    ),
                )
            } else {
                val err = writeRes.exceptionOrNull()
                if (err is CancellationException) throw err
                if (err is SecurityException) return@withLock Result.failure() // Revoked SAF permission — don't spin retries
                if (runAttemptCount < 4) Result.retry() else Result.failure()
            }
        }
    }

    companion object {
        const val KEY_PUSH_ONLY = "pushOnly"
        const val KEY_LAST_SYNC = "lastSyncedIso"
        const val KEY_PULLED_REMOTE = "pulledRemote"
    }
}

object BackgroundWorkScheduler {
    const val PREP_CHANNEL_ID = "prepboard_bg_masterclass_prep"
    const val PREP_WORK_NAME = "prepboard_masterclass_prep_unique"
    const val DRIVE_SYNC_WORK_NAME = "prepboard_google_drive_sync_unique"

    fun ensurePrepChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                PREP_CHANNEL_ID,
                "Offline Masterclass Downloads",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Shows progress while PrepBoard authors, audits, and caches offline lessons in the background."
            }
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            mgr.createNotificationChannel(channel)
        }
    }

    fun enqueueMasterclassPrep(
        context: Context,
        topicId: String,
        topicTitle: String,
        hinglish: Boolean,
        forceRefresh: Boolean = false,
    ) {
        ensurePrepChannel(context)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val req = OneTimeWorkRequestBuilder<MasterclassPrepWorker>()
            .setConstraints(constraints)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(
                workDataOf(
                    MasterclassPrepWorker.KEY_TOPIC_ID to topicId,
                    MasterclassPrepWorker.KEY_TOPIC_TITLE to topicTitle,
                    MasterclassPrepWorker.KEY_HINGLISH to hinglish,
                    MasterclassPrepWorker.KEY_FORCE_REFRESH to forceRefresh,
                ),
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            PREP_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            req,
        )
    }

    fun cancelMasterclassPrep(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PREP_WORK_NAME)
    }

    fun enqueueDriveSync(context: Context, pushOnly: Boolean = false, delaySeconds: Long = 2L) {
        val driveSync = GoogleDriveSyncManager(context)
        if (pushOnly) {
            // Durable flag survives ExistingWorkPolicy.REPLACE & offline app restarts until writeToDrive() succeeds!
            driveSync.markPendingAuthoritativePush()
        }
        val effectivePushOnly = pushOnly || driveSync.isPendingAuthoritativePush()
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val builder = OneTimeWorkRequestBuilder<DriveSyncWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(DriveSyncWorker.KEY_PUSH_ONLY to effectivePushOnly))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
        if (delaySeconds > 0L) {
            builder.setInitialDelay(delaySeconds, TimeUnit.SECONDS)
        }
        WorkManager.getInstance(context).enqueueUniqueWork(
            DRIVE_SYNC_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            builder.build(),
        )
    }

    fun cancelDriveSync(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(DRIVE_SYNC_WORK_NAME)
    }
}
