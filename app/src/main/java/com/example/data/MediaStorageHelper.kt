package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class ImportedMediaInfo(
    val localPath: String,
    val displayName: String,
    val durationMs: Long,
    val isVideo: Boolean
)

class MediaStorageHelper(private val context: Context) {

    private val mediaDir: File by lazy {
        File(context.filesDir, "imported_media").apply { mkdirs() }
    }

    // Memory-bounded frame cache for smooth editing on phones
    private val frameCache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun clearCache() {
        frameCache.evictAll()
    }

    suspend fun importMediaUri(uri: Uri, isVideoHint: Boolean? = null): ImportedMediaInfo? =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val mime = resolver.getType(uri) ?: ""
                val isVideo = isVideoHint ?: mime.startsWith("video/")
                val displayName = queryDisplayName(uri) ?: "Clip_${System.currentTimeMillis() % 10000}"
                val ext = when {
                    mime.contains("png") -> "png"
                    mime.contains("webp") -> "webp"
                    mime.contains("mp4") -> "mp4"
                    mime.contains("mp3") || mime.contains("mpeg") -> "mp3"
                    mime.contains("wav") -> "wav"
                    mime.contains("m4a") || mime.contains("aac") -> "m4a"
                    isVideo -> "mp4"
                    mime.startsWith("audio/") -> "m4a"
                    else -> "jpg"
                }
                val destFile = File(mediaDir, "${UUID.randomUUID()}.$ext")
                resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: return@withContext null

                var durationMs = 5000L
                if (isVideo || mime.startsWith("audio/")) {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(destFile.absolutePath)
                        val durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        durationMs = durStr?.toLongOrNull()?.coerceAtLeast(1000L) ?: 5000L
                    } catch (_: Exception) {
                        durationMs = 5000L
                    } finally {
                        try {
                            retriever.release()
                        } catch (_: Exception) {
                        }
                    }
                }

                ImportedMediaInfo(
                    localPath = destFile.absolutePath,
                    displayName = displayName.substringBeforeLast('.').ifBlank { "Clip" },
                    durationMs = durationMs,
                    isVideo = isVideo
                )
            } catch (_: Exception) {
                null
            }
        }

    suspend fun loadImageBitmap(path: String, maxDim: Int): Bitmap? = withContext(Dispatchers.IO) {
        val key = "img:$path:$maxDim"
        frameCache.get(key)?.let { if (!it.isRecycled) return@withContext it }
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bmp = BitmapFactory.decodeFile(path, opts) ?: return@withContext null
            frameCache.put(key, bmp)
            bmp
        } catch (_: OutOfMemoryError) {
            frameCache.evictAll()
            null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun loadVideoFrame(path: String, timeMs: Long, maxDim: Int): Bitmap? = withContext(Dispatchers.IO) {
        // Quantize to 120ms buckets while scrubbing/editing to keep memory & CPU low on phones
        val quantizedMs = (timeMs / 120L) * 120L
        val key = "vid:$path:$quantizedMs:$maxDim"
        frameCache.get(key)?.let { if (!it.isRecycled) return@withContext it }

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(path)
            val raw = retriever.getFrameAtTime(
                quantizedMs * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            ) ?: retriever.frameAtTime ?: return@withContext null
            val scaled = scaleDownIfNeeded(raw, maxDim)
            if (scaled !== raw) {
                raw.recycle()
            }
            frameCache.put(key, scaled)
            scaled
        } catch (_: OutOfMemoryError) {
            frameCache.evictAll()
            null
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
        val nw = (w * ratio).toInt().coerceAtLeast(1)
        val nh = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, nw, nh, true)
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        } catch (_: Exception) {
            null
        }
    }
}
