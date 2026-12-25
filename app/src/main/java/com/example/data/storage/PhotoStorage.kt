package com.example.data.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

data class SavedPhoto(
    val path: String,
    val hash: String,
    val sizeBytes: Long
)

class PhotoStorage(private val context: Context) {
    private val photosDir: File
        get() = File(context.filesDir, "scale_photos").apply { if (!exists()) mkdirs() }

    suspend fun saveBitmap(bitmap: Bitmap, quality: Int = 86): SavedPhoto = withContext(Dispatchers.IO) {
        val resized = resizeIfNeeded(bitmap, maxWidth = 1280, maxHeight = 960)
        val fileName = "scale_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg"
        val file = File(photosDir, fileName)

        val baos = ByteArrayOutputStream()
        resized.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        val bytes = baos.toByteArray()

        FileOutputStream(file).use { it.write(bytes) }
        val hash = sha256(bytes)

        SavedPhoto(
            path = file.absolutePath,
            hash = hash,
            sizeBytes = bytes.size.toLong()
        )
    }

    suspend fun decodeFromUri(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, 1600, 1600)
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return@runCatching null

            val rotation = readExifRotation(uri)
            if (rotation != 0f) {
                val matrix = Matrix().apply { postRotate(rotation) }
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            } else {
                raw
            }
        }.getOrNull()
    }

    private fun readExifRotation(uri: Uri): Float {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        }.getOrDefault(0f)
    }

    suspend fun deletePhoto(path: String?) = withContext(Dispatchers.IO) {
        if (path.isNullOrBlank()) return@withContext
        runCatching { File(path).takeIf { it.exists() }?.delete() }
    }

    suspend fun clearAllPhotos(): Int = withContext(Dispatchers.IO) {
        val files = photosDir.listFiles() ?: return@withContext 0
        var removed = 0
        files.forEach { file ->
            if (file.delete()) removed++
        }
        removed
    }

    suspend fun totalStorageBytes(): Long = withContext(Dispatchers.IO) {
        val files = photosDir.listFiles() ?: return@withContext 0L
        files.sumOf { it.length() }
    }

    suspend fun photoCount(): Int = withContext(Dispatchers.IO) {
        photosDir.listFiles()?.size ?: 0
    }

    fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> String.format("%.1f KB", bytes / 1024.0)
            else -> String.format("%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }

    private fun resizeIfNeeded(source: Bitmap, maxWidth: Int, maxHeight: Int): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= maxWidth && h <= maxHeight) return source
        val scale = minOf(maxWidth.toFloat() / w, maxHeight.toFloat() / h)
        val nw = (w * scale).toInt().coerceAtLeast(1)
        val nh = (h * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, nw, nh, true)
    }

    private fun computeInSampleSize(width: Int, height: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (height > reqH || width > reqW) {
            val halfH = height / 2
            val halfW = width / 2
            while (halfH / inSampleSize >= reqH && halfW / inSampleSize >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }
}
