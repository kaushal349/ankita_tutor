package com.ankitatutor.android.data.repository

import android.content.Context
import com.ankitatutor.android.data.model.AiKeyConfig
import com.ankitatutor.android.data.model.CloudKeyBackup
import com.ankitatutor.android.data.model.CurriculumData
import com.ankitatutor.android.data.model.ProgressExportEnvelope
import com.ankitatutor.android.data.model.UserProgress
import com.ankitatutor.android.domain.AdaptiveEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import java.io.File
import java.time.Instant

class TutorRepository(private val context: Context) {

    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
        coerceInputValues = true
    }

    private val progressFile: File
        get() = File(context.filesDir, PROGRESS_FILE_NAME)

    suspend fun loadCurriculum(): CurriculumData = withContext(Dispatchers.IO) {
        val raw = context.assets.open(CURRICULUM_ASSET).bufferedReader().use { it.readText() }
        json.decodeFromString<CurriculumData>(raw)
    }

    suspend fun loadProgressReadOnly(): UserProgress = withContext(Dispatchers.IO) {
        if (progressFile.exists()) {
            runCatching {
                json.decodeFromString<UserProgress>(progressFile.readText())
            }.getOrDefault(UserProgress())
        } else {
            UserProgress()
        }
    }

    suspend fun loadProgress(): UserProgress = withContext(Dispatchers.IO) {
        val loaded = loadProgressReadOnly()
        val today = AdaptiveEngine.todayIso()
        if (today !in loaded.visits) {
            val updated = loaded.copy(visits = (loaded.visits + today).distinct().sorted())
            saveProgress(updated)
            updated
        } else {
            loaded
        }
    }

    suspend fun saveProgress(progress: UserProgress) = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            val tmp = File(context.filesDir, "$PROGRESS_FILE_NAME.${System.nanoTime()}.tmp")
            val serialized = json.encodeToString(progress)
            tmp.writeText(serialized)
            if (!tmp.renameTo(progressFile)) {
                progressFile.writeText(serialized)
                tmp.delete()
            }
        }
    }

    /**
     * Manual shareable export JSON — intentionally NEVER includes API keys.
     */
    fun encodeExportJson(progress: UserProgress): String {
        val envelope = ProgressExportEnvelope(
            app = "ankita-interview-tutor",
            exportedAt = Instant.now().toString(),
            progress = progress,
            keyBackup = null,
        )
        return json.encodeToString(envelope)
    }

    /**
     * Private Google Drive cloud sync bundle — backs up progress AND the user's BYOK keys
     * inside their own Google Drive account so keys auto-load on sign-in / device switch.
     */
    fun encodeCloudSyncBundle(progress: UserProgress, keyConfig: AiKeyConfig): String {
        val backup = if (keyConfig.hasAnyKey || keyConfig.githubToken.isNotBlank()) {
            CloudKeyBackup(
                geminiKey = keyConfig.geminiKey,
                groqKey = keyConfig.groqKey,
                githubToken = keyConfig.githubToken,
                geminiModel = keyConfig.geminiModel,
                groqModel = keyConfig.groqModel,
                tutorVoice = keyConfig.tutorVoice,
            )
        } else {
            null
        }
        val envelope = ProgressExportEnvelope(
            app = "ankita-interview-tutor",
            exportedAt = Instant.now().toString(),
            progress = progress,
            keyBackup = backup,
        )
        return json.encodeToString(envelope)
    }

    /**
     * Extracts backed-up API keys from the user's private Google Drive sync bundle (if present).
     */
    fun extractCloudKeyBackup(rawJson: String): CloudKeyBackup? = runCatching {
        val element = json.parseToJsonElement(rawJson)
        if (element is JsonObject && "keyBackup" in element && element["keyBackup"] is JsonObject) {
            json.decodeFromJsonElement<CloudKeyBackup>(element["keyBackup"]!!)
        } else {
            null
        }
    }.getOrNull()

    /**
     * Parses either a wrapped `{ "app": "...", "progress": { ... } }` export
     * OR a raw `UserProgress` JSON payload, then merges without losing local data.
     */
    fun parseAndMergeImport(local: UserProgress, rawJson: String): Result<UserProgress> = runCatching {
        val element = json.parseToJsonElement(rawJson)
        val remote = if (element is JsonObject && "progress" in element) {
            json.decodeFromJsonElement<UserProgress>(element["progress"]!!)
        } else {
            json.decodeFromJsonElement<UserProgress>(element)
        }
        AdaptiveEngine.mergeProgress(local, remote)
    }

    private fun preparedLessonDir(): File = File(context.filesDir, "prepboard_lessons").apply { mkdirs() }

    suspend fun loadPreparedLesson(topicId: String): com.ankitatutor.android.data.model.TeacherTopic? =
        withContext(Dispatchers.IO) {
            val file = File(preparedLessonDir(), "${topicId.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.json")
            if (!file.exists()) return@withContext null
            runCatching { json.decodeFromString<com.ankitatutor.android.data.model.TeacherTopic>(file.readText()) }.getOrNull()
        }

    suspend fun savePreparedLesson(topic: com.ankitatutor.android.data.model.TeacherTopic) =
        withContext(Dispatchers.IO) {
            fileMutex.withLock {
                val safeName = "${topic.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.json"
                val file = File(preparedLessonDir(), safeName)
                val tmp = File(preparedLessonDir(), "$safeName.${System.nanoTime()}.tmp")
                val serialized = json.encodeToString(topic)
                tmp.writeText(serialized)
                if (!tmp.renameTo(file)) {
                    file.writeText(serialized)
                    tmp.delete()
                }
            }
        }

    suspend fun savePendingTopic(topic: com.ankitatutor.android.data.model.TeacherTopic) =
        withContext(Dispatchers.IO) {
            fileMutex.withLock {
                val dir = File(context.cacheDir, "prepboard_pending").apply { mkdirs() }
                val safeName = "${topic.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.json"
                val file = File(dir, safeName)
                val tmp = File(dir, "$safeName.${System.nanoTime()}.tmp")
                val serialized = json.encodeToString(topic)
                tmp.writeText(serialized)
                if (!tmp.renameTo(file)) {
                    file.writeText(serialized)
                    tmp.delete()
                }
            }
        }

    suspend fun loadPendingTopic(topicId: String): com.ankitatutor.android.data.model.TeacherTopic? =
        withContext(Dispatchers.IO) {
            val file = File(File(context.cacheDir, "prepboard_pending"), "${topicId.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.json")
            if (!file.exists()) return@withContext null
            runCatching { json.decodeFromString<com.ankitatutor.android.data.model.TeacherTopic>(file.readText()) }.getOrNull()
        }

    suspend fun clearPendingTopic(topicId: String) =
        withContext(Dispatchers.IO) {
            val file = File(File(context.cacheDir, "prepboard_pending"), "${topicId.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.json")
            runCatching { file.delete() }
        }

    suspend fun listPreparedLessonIds(): Set<String> = withContext(Dispatchers.IO) {
        preparedLessonDir().listFiles()
            ?.filter { it.isFile && it.name.endsWith(".json") }
            ?.map { it.name.removeSuffix(".json") }
            ?.toSet()
            ?: emptySet()
    }

    suspend fun loadAllPreparedLessons(): List<com.ankitatutor.android.data.model.TeacherTopic> =
        withContext(Dispatchers.IO) {
            preparedLessonDir().listFiles()
                ?.filter { it.isFile && it.name.endsWith(".json") }
                ?.mapNotNull { f ->
                    runCatching {
                        json.decodeFromString<com.ankitatutor.android.data.model.TeacherTopic>(f.readText())
                    }.getOrNull()
                }
                .orEmpty()
        }

    companion object {
        val fileMutex = Mutex()
        private const val CURRICULUM_ASSET = "curriculum.json"
        private const val PROGRESS_FILE_NAME = "ankita_tutor_progress.json"
    }
}
