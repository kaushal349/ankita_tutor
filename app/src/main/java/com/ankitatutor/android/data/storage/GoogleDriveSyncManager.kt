package com.ankitatutor.android.data.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant

data class CloudSyncState(
    val signedInEmail: String = "",
    val driveFileUri: String = "",
    val lastSyncedIso: String = "",
    val autoSyncEnabled: Boolean = true,
) {
    val isSignedIn: Boolean get() = signedInEmail.isNotBlank()
    val hasDriveLink: Boolean get() = driveFileUri.isNotBlank()
}

/**
 * Manages Google Account identity & persistent Google Drive file sync via Android's
 * Storage Access Framework (SAF) persistable URI permissions.
 *
 * Uses a process-wide Mutex so ViewModel and background DriveSyncWorker never race
 * on the same SAF document URI, and automatically clears revoked URIs after restore.
 */
class GoogleDriveSyncManager(private val context: Context) {

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun loadState(): CloudSyncState {
        var rawUri = prefs.getString(KEY_DRIVE_URI, "") ?: ""
        if (rawUri.isNotBlank()) {
            val hasPerm = runCatching {
                context.contentResolver.persistedUriPermissions.any {
                    it.uri.toString() == rawUri && it.isReadPermission && it.isWritePermission
                }
            }.getOrDefault(false)
            if (!hasPerm) {
                // Stale/revoked SAF URI (e.g., after reinstall or Drive revoke) — clear cleanly
                prefs.edit().remove(KEY_DRIVE_URI).remove(KEY_LAST_SYNC).apply()
                rawUri = ""
            }
        }
        return CloudSyncState(
            signedInEmail = prefs.getString(KEY_EMAIL, "") ?: "",
            driveFileUri = rawUri,
            lastSyncedIso = prefs.getString(KEY_LAST_SYNC, "") ?: "",
            autoSyncEnabled = prefs.getBoolean(KEY_AUTO_SYNC, true),
        )
    }

    fun saveAccount(email: String): CloudSyncState {
        prefs.edit().putString(KEY_EMAIL, email.trim()).apply()
        return loadState()
    }

    fun signOut(): CloudSyncState {
        releaseSavedUriPermission()
        prefs.edit().remove(KEY_EMAIL).remove(KEY_DRIVE_URI).remove(KEY_LAST_SYNC).remove(KEY_PENDING_AUTH_PUSH).apply()
        return loadState()
    }

    fun setAutoSync(enabled: Boolean): CloudSyncState {
        prefs.edit().putBoolean(KEY_AUTO_SYNC, enabled).apply()
        return loadState()
    }

    fun markPendingAuthoritativePush() {
        prefs.edit().putBoolean(KEY_PENDING_AUTH_PUSH, true).apply()
    }

    fun isPendingAuthoritativePush(): Boolean =
        prefs.getBoolean(KEY_PENDING_AUTH_PUSH, false)

    fun linkDriveUri(uri: Uri): CloudSyncState {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
        prefs.edit().putString(KEY_DRIVE_URI, uri.toString()).apply()
        return loadState()
    }

    fun unlinkDrive(): CloudSyncState {
        releaseSavedUriPermission()
        prefs.edit().remove(KEY_DRIVE_URI).remove(KEY_LAST_SYNC).remove(KEY_PENDING_AUTH_PUSH).apply()
        return loadState()
    }

    private fun releaseSavedUriPermission() {
        val rawUri = prefs.getString(KEY_DRIVE_URI, "").orEmpty()
        if (rawUri.isBlank()) return
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(rawUri), flags) }
    }

    suspend fun writeToDrive(jsonPayload: String): Result<String> = withContext(Dispatchers.IO) {
        driveMutex.withLock {
            val rawUri = prefs.getString(KEY_DRIVE_URI, "").orEmpty()
            if (rawUri.isBlank()) {
                return@withContext Result.failure(IllegalStateException("No Google Drive sync file linked yet."))
            }
            runCatching {
                val uri = Uri.parse(rawUri)
                context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(jsonPayload.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: throw IllegalStateException("Unable to write to Google Drive file.")
                val now = Instant.now().toString()
                prefs.edit()
                    .putString(KEY_LAST_SYNC, now)
                    .putBoolean(KEY_PENDING_AUTH_PUSH, false)
                    .apply()
                now
            }
        }
    }

    suspend fun readFromDrive(): Result<String> = withContext(Dispatchers.IO) {
        driveMutex.withLock {
            val rawUri = prefs.getString(KEY_DRIVE_URI, "").orEmpty()
            if (rawUri.isBlank()) {
                return@withContext Result.failure(IllegalStateException("No Google Drive sync file linked yet."))
            }
            runCatching {
                val uri = Uri.parse(rawUri)
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: throw IllegalStateException("Unable to read from Google Drive file.")
            }
        }
    }

    companion object {
        val driveMutex = Mutex()
        val syncTransactionMutex = Mutex()
        private const val PREFS_NAME = "prepboard_google_drive_sync"
        private const val KEY_EMAIL = "google_account_email"
        private const val KEY_DRIVE_URI = "google_drive_saf_uri"
        private const val KEY_LAST_SYNC = "last_synced_iso"
        private const val KEY_AUTO_SYNC = "auto_sync_enabled"
        private const val KEY_PENDING_AUTH_PUSH = "pending_authoritative_push"
    }
}
