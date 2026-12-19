package com.ankitatutor.android

import android.app.Application
import com.ankitatutor.android.notifications.StudyReminderScheduler

class AnkitaTutorApp : Application() {
    override fun onCreate() {
        super.onCreate()
        StudyReminderScheduler.ensureChannel(this)
        runCatching {
            StudyReminderScheduler.scheduleDefaultIfUnset(this)
        }
    }
}
