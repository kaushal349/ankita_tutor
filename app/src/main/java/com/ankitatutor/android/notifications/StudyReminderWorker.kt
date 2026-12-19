package com.ankitatutor.android.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ankitatutor.android.MainActivity
import com.ankitatutor.android.data.repository.TutorRepository
import com.ankitatutor.android.domain.AdaptiveEngine
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

class StudyReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = TutorRepository(applicationContext)
        val curriculum = runCatching { repo.loadCurriculum() }.getOrNull() ?: return Result.success()
        val progress = runCatching { repo.loadProgressReadOnly() }.getOrNull() ?: return Result.success()
        if (!StudyReminderScheduler.isEnabled(applicationContext) || !progress.reminderEnabled) {
            return Result.success()
        }

        val today = LocalDate.now()
        val dueTopics = AdaptiveEngine.dueTopics(curriculum, progress, today)
        val dueRedos = AdaptiveEngine.dueRedoQuestions(progress, today)
            .count { it.nextDueDate <= AdaptiveEngine.todayIso(today) }
        val nextDayId = AdaptiveEngine.nextUnfinishedDayId(progress, curriculum.allDays.size)
        val nextDay = curriculum.allDays.getOrNull(nextDayId)

        val title = when {
            dueTopics.isNotEmpty() -> "Revision due: ${dueTopics.first().title}"
            dueRedos > 0 -> "$dueRedos DSA redo${if (dueRedos > 1) "s" else ""} ready for blank-editor review"
            nextDay != null -> "Week ${nextDay.week} · Day ${nextDay.day} is ready on PrepBoard"
            else -> "Keep your PrepBoard interview streak alive"
        }

        val body = buildString {
            if (dueTopics.isNotEmpty()) {
                append("Re-confirm ${dueTopics.first().title} with a quick cross-question. ")
            }
            if (dueRedos > 0) {
                append("$dueRedos spaced-repetition redo question(s) due today. ")
            }
            if (nextDay != null) {
                append("Up next: ${nextDay.backend}.")
            }
        }.trim()

        showNotification(title, body)
        return Result.success()
    }

    private fun showNotification(title: String, body: String) {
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
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            1001,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(applicationContext, StudyReminderScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val NOTIFICATION_ID = 4201
    }
}

object StudyReminderScheduler {
    const val CHANNEL_ID = "ankita_tutor_daily_reminder"
    private const val WORK_NAME = "ankita_tutor_daily_study_reminder"
    private const val PREFS_NAME = "prepboard_reminder_prefs"
    private const val KEY_CONFIGURED = "configured"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_HOUR = "hour"

    fun isEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ENABLED, true)
    }

    fun scheduleDefaultIfUnset(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_CONFIGURED, false)) {
            scheduleOrCancel(context, enabled = true, hourOfDay = 19)
        }
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Daily Interview Study Reminders",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Daily nudge for due revisions, DSA redos, and today's backend topic."
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    fun scheduleOrCancel(context: Context, enabled: Boolean, hourOfDay: Int = 19) {
        val clampedHour = hourOfDay.coerceIn(6, 22)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_CONFIGURED, true)
            .putBoolean(KEY_ENABLED, enabled)
            .putInt(KEY_HOUR, clampedHour)
            .apply()
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }
        ensureChannel(context)
        val now = LocalDateTime.now()
        var target = now.withHour(clampedHour).withMinute(0).withSecond(0)
        if (!target.isAfter(now)) {
            target = target.plusDays(1)
        }
        val initialDelayMinutes = Duration.between(now, target).toMinutes().coerceAtLeast(15)

        val request = PeriodicWorkRequestBuilder<StudyReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
            .build()

        workManager.enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }
}
