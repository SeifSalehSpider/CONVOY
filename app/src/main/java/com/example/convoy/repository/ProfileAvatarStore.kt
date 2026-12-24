package com.example.convoy.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.File

/**
 * Stores driver avatars as small JPEG files inside the app's private files dir.
 * When Firebase is configured the same JPEG is mirrored to RTDB as base64
 * (users/{uid}/avatarBase64) so the photo follows the account to a new device.
 */
object ProfileAvatarStore {
    private const val AVATAR_SIZE = 256
    private const val JPEG_QUALITY = 82

    private fun avatarFile(context: Context, userId: String): File {
        val dir = File(context.filesDir, "avatars").apply { mkdirs() }
        val safeId = userId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return File(dir, "avatar_${safeId}.jpg")
    }

    /** Copies + downscales an image picked by the user. Returns the local file path or null. */
    fun saveFromUri(context: Context, userId: String, uri: Uri): String? {
        if (userId.isBlank()) return null
        return try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (bounds.outWidth / (sample * 2) >= AVATAR_SIZE &&
                bounds.outHeight / (sample * 2) >= AVATAR_SIZE
            ) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            val largeSide = maxOf(bitmap.width, bitmap.height)
            val scaled = if (largeSide > AVATAR_SIZE) {
                val ratio = AVATAR_SIZE.toFloat() / largeSide
                val w = (bitmap.width * ratio).toInt().coerceAtLeast(1)
                val h = (bitmap.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(bitmap, w, h, true)
            } else {
                bitmap
            }
            val file = avatarFile(context, userId)
            file.outputStream().use { out -> scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out) }
            if (scaled !== bitmap) scaled.recycle()
            bitmap.recycle()
            file.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    /** Decodes a previously saved local avatar. Remote URLs / missing files return null. */
    fun loadBitmap(path: String?): Bitmap? {
        if (path.isNullOrBlank() || path.startsWith("http", ignoreCase = true)) return null
        return try {
            val file = File(path)
            if (!file.exists()) null else BitmapFactory.decodeFile(path)
        } catch (_: Exception) {
            null
        }
    }

    fun deleteFor(context: Context, userId: String) {
        try {
            avatarFile(context, userId).delete()
        } catch (_: Exception) {
        }
    }

    fun encodeBase64(path: String?): String? {
        if (path.isNullOrBlank() || path.startsWith("http", ignoreCase = true)) return null
        return try {
            val file = File(path)
            if (!file.exists()) null else Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    fun saveBase64(context: Context, userId: String, base64: String): String? {
        if (userId.isBlank() || base64.isBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val file = avatarFile(context, userId)
            file.writeBytes(bytes)
            file.absolutePath
        } catch (_: Exception) {
            null
        }
    }
}
