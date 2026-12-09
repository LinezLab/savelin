package com.pinfold.app.backup

import android.content.Context
import com.pinfold.app.crypto.PassphraseCrypto
import com.pinfold.app.data.db.PinfoldDatabase
import com.pinfold.app.data.model.Bookmark
import com.pinfold.app.data.model.BookmarkTag
import com.pinfold.app.data.model.Collection
import com.pinfold.app.data.model.Reminder
import com.pinfold.app.data.model.Tag
import com.pinfold.app.data.settings.SettingsRepository
import com.pinfold.app.network.image.EncryptedMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

internal const val BACKUP_FORMAT = 2

@Serializable
data class BackupFile(val format: Int = BACKUP_FORMAT, val bookmarks: List<Bookmark>)

@Serializable
data class Pref(val name: String, val kind: String, val value: String)

@Serializable
data class SettingsFile(val settings: List<Pref> = emptyList())

@Serializable
data class LibraryFile(
    val tags: List<Tag> = emptyList(),
    val bookmarkTags: List<BookmarkTag> = emptyList(),
    val collections: List<Collection> = emptyList(),
    val reminders: List<Reminder> = emptyList(),
)

sealed interface ImportOutcome {
    data class Success(val added: Int) : ImportOutcome
    data object PassphraseRequired : ImportOutcome
    data object WrongPassphrase : ImportOutcome
    data object LegacyNeedsConfirmation : ImportOutcome
    data class Failure(val message: String) : ImportOutcome
}

/**
 * Exports the library as a ZIP that is sealed with the user's passphrase (or the recovery key
 * text) unless plaintext was explicitly requested. Images are decrypted into the archive and
 * sealed again when imported, so the backup carries readable WebP entries under one envelope.
 */
class BackupManager(
    private val context: Context,
    private val settingsRepository: SettingsRepository = SettingsRepository(context),
) {
    private val db = PinfoldDatabase.get(context)
    private val json = Json { ignoreUnknownKeys = true }

    fun export(passphrase: CharArray?, output: OutputStream): Result<Unit> = runCatching {
        val bookmarks = runBlocking(Dispatchers.IO) { db.bookmarkDao().getAll() }
        val settings = runBlocking(Dispatchers.IO) { settingsRepository.exportAll() }
        val library = runBlocking(Dispatchers.IO) {
            LibraryFile(
                tags = db.tagDao().observeAll().first(),
                bookmarkTags = bookmarks.flatMap { db.tagDao().linksFor(it.id) },
                collections = db.collectionDao().observeAll().first(),
                reminders = db.reminderDao().observeAll().first(),
            )
        }
        val prefs = settings.map { (name, value) ->
            val (kind, text) = when (value) {
                is Boolean -> "boolean" to value.toString()
                is String -> "string" to value
                is Int -> "int" to value.toString()
                is Long -> "long" to value.toString()
                is Float -> "float" to value.toString()
                else -> "string" to (value?.toString() ?: "")
            }
            Pref(name, kind, text)
        }

        // The ZIP is written straight into the envelope; no plaintext archive touches disk.
        val pass = passphrase?.takeIf { it.isNotEmpty() }
        val sink: OutputStream = if (pass == null) {
            CloseShieldOutputStream(output)
        } else {
            PassphraseCrypto.sealOutput(pass, CloseShieldOutputStream(output))
        }
        ZipOutputStream(BufferedOutputStream(sink)).use { zip ->
            writeJson(zip, "bookmarks.json", json.encodeToString(BackupFile(BACKUP_FORMAT, bookmarks)))
            writeJson(zip, "settings.json", json.encodeToString(SettingsFile(prefs)))
            writeJson(zip, "library.json", json.encodeToString(library))
            val imagesDir = java.io.File(context.filesDir, "images")
            imagesDir.listFiles()
                ?.filter { it.isFile && !it.name.endsWith(".tmp") }
                ?.sortedBy { it.name }
                ?.forEach { image ->
                    val bytes = EncryptedMedia.read(image) ?: return@forEach
                    zip.putNextEntry(ZipEntry("images/" + image.name))
                    zip.write(bytes)
                    zip.closeEntry()
                }
        }
        output.flush()
    }

    fun import(input: InputStream, passphrase: CharArray?, allowLegacy: Boolean): ImportOutcome {
        val raw = BufferedInputStream(input)
        val head = ByteArray(5)
        raw.mark(8)
        val read = raw.read(head)
        raw.reset()
        val encrypted = read >= 5 && PassphraseCrypto.isEnvelope(head)
        val legacyZip = read >= 2 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()
        if (!encrypted && !legacyZip) return ImportOutcome.Failure("This file is not a Sonil backup")
        if (!encrypted && !allowLegacy) return ImportOutcome.LegacyNeedsConfirmation
        if (encrypted && (passphrase == null || passphrase.isEmpty())) return ImportOutcome.PassphraseRequired

        val stream: InputStream = try {
            if (encrypted) PassphraseCrypto.openInput(passphrase!!, raw) else raw
        } catch (t: Throwable) {
            return if (encrypted) ImportOutcome.WrongPassphrase else ImportOutcome.Failure(t.message ?: "Could not read the backup")
        }
        return try {
            val added = applyZip(stream)
            if (added == null) {
                ImportOutcome.Failure("The backup contains no readable bookmarks")
            } else {
                ImportOutcome.Success(added)
            }
        } catch (t: Throwable) {
            if (encrypted) ImportOutcome.WrongPassphrase
            else ImportOutcome.Failure(t.message ?: "Could not read the backup")
        }
    }

    /** Returns the number of imported bookmarks, or null when the payload was not a backup. */
    private fun applyZip(stream: InputStream): Int? {
        var backup: BackupFile? = null
        var settingsFile: SettingsFile? = null
        var libraryFile: LibraryFile? = null
        val staging = java.io.File(context.cacheDir, "backup-import")
        staging.deleteRecursively()
        staging.mkdirs()
        try {
            ZipInputStream(stream.buffered()).use { zip ->
                var entry: ZipEntry?
                while (zip.nextEntry.also { entry = it } != null) {
                    val name = entry!!.name
                    if (!safeEntry(name)) {
                        zip.closeEntry()
                        continue
                    }
                    when (name) {
                        "bookmarks.json" -> backup = runCatching {
                            json.decodeFromString<BackupFile>(zip.bufferedReader().readText())
                        }.getOrNull()
                        "settings.json" -> settingsFile = runCatching {
                            json.decodeFromString<SettingsFile>(zip.bufferedReader().readText())
                        }.getOrNull()
                        "library.json" -> libraryFile = runCatching {
                            json.decodeFromString<LibraryFile>(zip.bufferedReader().readText())
                        }.getOrNull()
                        else -> {
                            val fileName = name.removePrefix("images/")
                            if (fileName.isNotBlank() && !fileName.contains("/") && !fileName.contains("\\")) {
                                java.io.File(staging, fileName).outputStream().use { zip.copyTo(it) }
                            }
                        }
                    }
                    zip.closeEntry()
                }
                // Force the GCM tag check: ZipInputStream stops at the central directory and
                // would otherwise leave the trailing ciphertext unauthenticated.
                val drain = ByteArray(8 * 1024)
                while (stream.read(drain) >= 0) Unit
            }
            val parsed = backup ?: return null
            if (parsed.format !in 1..BACKUP_FORMAT) return null

            val added = runBlocking(Dispatchers.IO) { applyParsed(parsed, libraryFile, settingsFile, staging) }
            return added
        } finally {
            staging.deleteRecursively()
        }
    }

    private suspend fun applyParsed(
        parsed: BackupFile,
        libraryFile: LibraryFile?,
        settingsFile: SettingsFile?,
        staging: java.io.File,
    ): Int {
        val dao = db.bookmarkDao()
        val idMap = mutableMapOf<Long, Long>()
        var added = 0
        for (bookmark in parsed.bookmarks) {
            if (dao.findByNormalizedUrl(bookmark.normalizedUrl) != null) continue
            val newId = dao.insert(bookmark.copy(id = 0, imagePath = null))
            if (newId > 0) {
                idMap[bookmark.id] = newId
                added++
            }
        }

        val collectionMap = mutableMapOf<Long, Long>()
        libraryFile?.collections?.forEach { collection ->
            val newId = db.collectionDao().insert(collection.copy(id = 0))
            if (newId > 0) collectionMap[collection.id] = newId
        }
        for ((oldId, newId) in idMap) {
            val original = parsed.bookmarks.firstOrNull { it.id == oldId } ?: continue
            val current = dao.findById(newId) ?: continue
            val mapped = original.collectionId?.let { collectionMap[it] }
            if (mapped != current.collectionId) dao.update(current.copy(collectionId = mapped))
        }
        val imagesDir = java.io.File(context.filesDir, "images").apply { mkdirs() }
        staging.listFiles()?.filter { it.isFile }?.forEach { image ->
            val name = image.name
            val rawId = name.substringBefore(".").substringBefore("-").toLongOrNull() ?: return@forEach
            val newId = idMap[rawId] ?: return@forEach
            val suffix = if (name.contains("-blur")) "-blur.webp" else ".webp"
            val target = java.io.File(imagesDir, newId.toString() + suffix)
            if (!target.exists()) {
                EncryptedMedia.write(target, image.readBytes())
            }
            image.delete()
        }
        for ((oldId, newId) in idMap) {
            val original = parsed.bookmarks.firstOrNull { it.id == oldId } ?: continue
            val current = dao.findById(newId) ?: continue
            val newPath = java.io.File(imagesDir, newId.toString() + ".webp").absolutePath
            if (java.io.File(newPath).isFile) {
                dao.updateImage(
                    newId,
                    newPath,
                    original.imageWidth,
                    original.imageHeight,
                    original.blurhash,
                    original.remoteImageUrl,
                    original.fetchStatus,
                )
                dao.findById(newId)?.let { updated ->
                    dao.update(updated.copy(customImage = original.customImage, fetchError = original.fetchError))
                }
            } else {
                dao.update(current.copy(imagePath = null, imageWidth = 0, imageHeight = 0, blurhash = null))
            }
        }

        val tagMap = mutableMapOf<Long, Long>()
        libraryFile?.tags?.forEach { tag ->
            val newId = db.tagDao().findByName(tag.name)?.id ?: db.tagDao().insert(tag.copy(id = 0))
            if (newId > 0) tagMap[tag.id] = newId
        }
        libraryFile?.bookmarkTags?.forEach { link ->
            val bookmarkId = idMap[link.bookmarkId] ?: return@forEach
            val tagId = tagMap[link.tagId] ?: return@forEach
            db.tagDao().link(BookmarkTag(bookmarkId, tagId))
        }
        libraryFile?.reminders?.forEach { reminder ->
            val bookmarkId = idMap[reminder.bookmarkId] ?: return@forEach
            db.reminderDao().insert(reminder.copy(id = 0, bookmarkId = bookmarkId))
        }
        val values = settingsFile?.settings?.mapNotNull { pref ->
            val value: Any? = when (pref.kind) {
                "boolean" -> pref.value.toBooleanStrictOrNull()
                "int" -> pref.value.toIntOrNull()
                "long" -> pref.value.toLongOrNull()
                "float" -> pref.value.toFloatOrNull()
                else -> pref.value
            }
            value?.let { pref.name to it }
        }?.toMap()
        if (!values.isNullOrEmpty()) settingsRepository.importAll(values)
        return added
    }

    private fun writeJson(zip: ZipOutputStream, name: String, text: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(text.toByteArray())
        zip.closeEntry()
    }

    private fun safeEntry(name: String): Boolean {
        if (name.startsWith("/") || name.contains("..") || name.contains("\\")) return false
        return name == "bookmarks.json" || name == "settings.json" || name == "library.json" || name.startsWith("images/")
    }

    /** Leaves the caller's stream open so SAF handles stay valid. */
    private class CloseShieldOutputStream(private val delegate: OutputStream) : OutputStream() {
        override fun write(b: Int) = delegate.write(b)
        override fun write(b: ByteArray, off: Int, len: Int) = delegate.write(b, off, len)
        override fun flush() = delegate.flush()
        override fun close() = Unit
    }
}
