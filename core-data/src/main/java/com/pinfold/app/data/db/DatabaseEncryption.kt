package com.pinfold.app.data.db

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import com.pinfold.app.crypto.AtRest
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File

/**
 * Migrates the legacy plaintext Room database to a SQLCipher database keyed from the
 * Keystore-wrapped master key. Idempotent and marker-driven: the plaintext file is only
 * removed after the encrypted copy has been verified.
 */
object DatabaseEncryption {
    private const val MARKER = "encryption.db.v1"

    fun ensure(context: Context) {
        System.loadLibrary("sqlcipher")
        AtRest.init(context)
        val marker = File(context.filesDir, MARKER)
        if (marker.exists()) return
        val dbFile = context.getDatabasePath("pinfold.db")
        if (!dbFile.exists()) {
            marker.writeText("1")
            return
        }

        // A previous attempt may have swapped the file but crashed before the marker.
        val header = dbFile.inputStream().use { input ->
            val out = ByteArray(16)
            var offset = 0
            while (offset < out.size) {
                val read = input.read(out, offset, out.size - offset)
                if (read < 0) break
                offset += read
            }
            if (offset == out.size) out else out.copyOf(offset)
        }
        val plaintext = header.size >= 15 && String(header, 0, 15) == "SQLite format 3"
        if (!plaintext) {
            marker.writeText("1")
            return
        }

        val passphrase = AtRest.subkey(AtRest.Purpose.DB)
        val work = File(dbFile.parentFile, "pinfold-enc.db")
        val backup = File(dbFile.parentFile, "pinfold.db.plain.bak")
        work.delete()
        dbFile.parentFile?.mkdirs()

        val plainHelper: SupportSQLiteOpenHelper = SupportOpenHelperFactory(ByteArray(0))
            .create(helperConfig(context, dbFile))
        val plain = plainHelper.writableDatabase
        plain.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        val expectedBookmarks = count(plain, "bookmarks")
        plain.execSQL(
            "ATTACH DATABASE '${work.absolutePath.replace("'", "''")}' AS encrypted KEY \"x'${hex(passphrase)}'\"",
        )
        plain.execSQL("SELECT sqlcipher_export('encrypted')")
        plain.execSQL("DETACH DATABASE encrypted")
        plain.close()
        plainHelper.close()

        val checkHelper = SupportOpenHelperFactory(passphrase)
            .create(helperConfig(context, work))
        val check = checkHelper.writableDatabase
        val integrity = check.query("PRAGMA integrity_check").use { c ->
            if (c.moveToFirst()) c.getString(0) else "no result"
        }
        require(integrity == "ok") { "encrypted database failed integrity_check: $integrity" }
        require(count(check, "bookmarks") == expectedBookmarks) { "encrypted database row count mismatch" }
        check.close()
        checkHelper.close()

        if (!dbFile.renameTo(backup)) throw IllegalStateException("Could not move the plaintext database")
        if (!work.renameTo(dbFile)) {
            backup.renameTo(dbFile)
            throw IllegalStateException("Could not install the encrypted database")
        }
        File(dbFile.path + "-wal").delete()
        File(dbFile.path + "-shm").delete()
        backup.delete()
        marker.writeText("1")
    }

    private fun count(db: SupportSQLiteDatabase, table: String): Int =
        db.query("SELECT count(*) FROM $table").use { if (it.moveToFirst()) it.getInt(0) else 0 }

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    private fun noopCallback(): SupportSQLiteOpenHelper.Callback =
        object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {}
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
        }

    private fun helperConfig(context: Context, file: File): SupportSQLiteOpenHelper.Configuration =
        SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(file.absolutePath)
            .callback(noopCallback())
            .build()
}
