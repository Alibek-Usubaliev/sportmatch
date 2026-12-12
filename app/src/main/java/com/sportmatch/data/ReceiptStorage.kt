package com.sportmatch.data

import io.github.jan.supabase.storage.storage
import java.io.IOException
import java.security.MessageDigest
import java.time.Instant

object ReceiptStorage {
    private const val BUCKET = "receipts"
    const val MAX_BYTES = 8 * 1024 * 1024

    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes)
        .joinToString("") { byte -> "%02x".format(byte) }

    suspend fun upload(userId: String, bytes: ByteArray, contentType: String): String {
        if (bytes.isEmpty()) throw IOException("Выбранный файл пуст.")
        if (bytes.size > MAX_BYTES) throw IOException("Файл чека слишком большой.")
        val extension = when (contentType.lowercase()) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }
        val path = "$userId/${Instant.now().toEpochMilli()}-${sha256(bytes).take(8)}.$extension"
        SupabaseClient.getInstance().storage.from(BUCKET).upload(path, bytes)
        return path
    }

    suspend fun download(path: String): ByteArray =
        SupabaseClient.getInstance().storage.from(BUCKET).downloadAuthenticated(path)
}
