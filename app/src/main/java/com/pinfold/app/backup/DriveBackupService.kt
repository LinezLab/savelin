package com.pinfold.app.backup

import android.content.Context
import com.pinfold.app.sync.DriveFile
import com.pinfold.app.sync.DriveRest
import java.io.ByteArrayInputStream

/** Lists and restores the encrypted snapshots kept in the Drive app-data folder. */
object DriveBackupService {
    suspend fun list(context: Context): Result<List<DriveFile>> {
        val token = DriveTokenStore.valid(context)?.token
            ?: return Result.failure(IllegalStateException("Sign in to Google Drive first"))
        return DriveRest.listBackups(token).map { files -> files.sortedByDescending { it.modifiedTime } }
    }

    suspend fun restoreLatest(context: Context, recovery: String): Result<Int> {
        if (recovery.isBlank()) return Result.failure(IllegalArgumentException("Enter the recovery key"))
        val token = DriveTokenStore.valid(context)?.token
            ?: return Result.failure(IllegalStateException("Sign in to Google Drive first"))
        val files = DriveRest.listBackups(token).getOrThrow()
        val latest = files.maxByOrNull { it.modifiedTime }
            ?: return Result.failure(IllegalStateException("No Drive backups found"))
        val bytes = DriveRest.downloadAppdata(token, latest.id).getOrThrow()
        return when (
            val outcome = BackupManager(context)
                .import(ByteArrayInputStream(bytes), recovery.trim().toCharArray(), allowLegacy = false)
        ) {
            is ImportOutcome.Success -> Result.success(outcome.added)
            ImportOutcome.WrongPassphrase -> Result.failure(IllegalStateException("Wrong recovery key"))
            ImportOutcome.PassphraseRequired -> Result.failure(IllegalStateException("This backup needs a key"))
            ImportOutcome.LegacyNeedsConfirmation -> Result.failure(IllegalStateException("Unexpected plaintext backup"))
            is ImportOutcome.Failure -> Result.failure(IllegalStateException(outcome.message))
        }
    }
}
