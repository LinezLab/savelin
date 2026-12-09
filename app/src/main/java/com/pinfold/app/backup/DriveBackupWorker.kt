package com.pinfold.app.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.pinfold.app.crypto.AtRest
import com.pinfold.app.crypto.RecoveryKey
import com.pinfold.app.data.settings.SettingsRepository
import com.pinfold.app.sync.DriveRest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Builds the same encrypted snapshot as a manual export (using the Keystore-wrapped recovery
 * key), uploads it to the Drive app-data folder and keeps the newest seven backups. In
 * opportunistic mode it skips silently when there is no valid token or a backup is recent.
 */
class DriveBackupWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val force = inputData.getBoolean(KEY_FORCE, false)
        val settingsRepository = SettingsRepository(applicationContext)
        val settings = settingsRepository.settings.first()
        if (!settings.driveAutoBackup && !force) return@withContext Result.success()
        val token = DriveTokenStore.valid(applicationContext)?.token ?: return@withContext Result.success()
        if (!force && System.currentTimeMillis() - settings.driveLastBackupAt < DAY_MS) {
            return@withContext Result.success()
        }
        if (!AtRest.isReady()) return@withContext Result.success()

        val passphrase = RecoveryKey.encode(AtRest.ensureBackupKey()).toCharArray()
        val temp = File(applicationContext.cacheDir, "drive-backup.enc")
        try {
            FileOutputStream(temp).use { output ->
                BackupManager(applicationContext, settingsRepository).export(passphrase, output).getOrThrow()
            }
            val name = "sonil-${System.currentTimeMillis()}.zip.enc"
            DriveRest.uploadAppdata(token, name, temp.readBytes()).getOrThrow()
            DriveRest.listBackups(token).getOrNull()?.let { files ->
                DriveRest.retentionPlan(files, KEEP_NEWEST).forEach { old ->
                    DriveRest.deleteAppdata(token, old.id)
                }
            }
            val now = System.currentTimeMillis()
            settingsRepository.set("driveLastBackupAt", now)
            settingsRepository.set("driveLastBackupStatus", "Backed up ${stamp(now)}")
            Result.success()
        } catch (t: Throwable) {
            settingsRepository.set(
                "driveLastBackupStatus",
                "Backup failed: " + (t.message ?: t.javaClass.simpleName),
            )
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        } finally {
            temp.delete()
        }
    }

    companion object {
        const val KEY_FORCE = "force"
        const val KEEP_NEWEST = 7
        private const val DAY_MS = 24L * 60 * 60 * 1000

        fun stamp(epochMs: Long): String =
            LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(epochMs), java.time.ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm"))
    }
}
