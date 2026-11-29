package com.bubble.intelligence

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal data class MemoryNote(val id: Long, val text: String, val edited: Long)

internal class MemoryVault(
    context: Context,
    database: String = "bubble-vault.db",
    private val alias: String = "bubble.local.memory.v1"
) : SQLiteOpenHelper(context, database, null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE notes (id INTEGER PRIMARY KEY AUTOINCREMENT, payload BLOB NOT NULL, edited INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("No migration from $oldVersion to $newVersion")
    }

    fun list(): List<MemoryNote> = readableDatabase.query(
        "notes", arrayOf("id", "payload", "edited"), null, null, null, null, "edited DESC, id DESC"
    ).use { cursor ->
        val key = if (cursor.count > 0) secretKey(create = false) else return@use emptyList()
        buildList {
            while (cursor.moveToNext()) {
                val ciphertext = cursor.getBlob(1)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, ciphertext.copyOfRange(0, 12)))
                val text = cipher.doFinal(ciphertext.copyOfRange(12, ciphertext.size)).decodeToString()
                add(MemoryNote(cursor.getLong(0), text, cursor.getLong(2)))
            }
        }
    }

    @Synchronized fun save(id: Long?, text: String) {
        val db = writableDatabase
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey(create = true))
        val blob = cipher.iv + cipher.doFinal(text.encodeToByteArray())
        val values = ContentValues().apply {
            put("payload", blob)
            put("edited", System.currentTimeMillis())
        }
        if (id == null) db.insertOrThrow("notes", null, values)
        else check(db.update("notes", values, "id = ?", arrayOf(id.toString())) == 1)
    }

    fun delete(id: Long?) {
        if (id == null) {
            writableDatabase.delete("notes", null, null)
            keyStore().deleteEntry(alias)
        } else {
            writableDatabase.delete("notes", "id = ?", arrayOf(id.toString()))
        }
    }

    fun deleteDuplicates(ids: List<Long>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            ids.forEach { db.delete("notes", "id = ?", arrayOf(it.toString())) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun secretKey(create: Boolean): SecretKey {
        (keyStore().getKey(alias, null) as? SecretKey)?.let { return it }
        check(create) { "The vault encryption key is unavailable" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
            generateKey()
        }
    }

}
