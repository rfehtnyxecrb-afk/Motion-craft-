package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.MediaStorageHelper
import com.example.model.EditorLayer
import com.example.model.ExportCodec
import com.example.model.ExportQuality
import com.example.model.ExportResolution
import com.example.model.LayerType
import com.example.model.MotionProject
import com.example.ui.ExportStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object VideoExporter {

    suspend fun exportProject(
        context: Context,
        project: MotionProject,
        resolution: ExportResolution,
        fps: Int,
        codec: ExportCodec,
        quality: ExportQuality,
        mediaHelper: MediaStorageHelper,
        onProgress: (Float, String) -> Unit
    ): ExportStatus = withContext(Dispatchers.Default) {
        val tempFile = File(context.cacheDir, "mc_export_${System.currentTimeMillis()}.mp4")
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var inputSurface: android.view.Surface? = null
        val videoRetrievers = mutableMapOf<String, MediaMetadataRetriever>()
        val imageBitmaps = mutableMapOf<String, Bitmap>()

        try {
            val (outW, outH) = computeEncodedSize(project.aspectWidth, project.aspectHeight, resolution)
            val totalDurationMs = project.durationMs.coerceAtLeast(1000L)
            val totalFrames = ((totalDurationMs / 1000.0) * fps).toInt().coerceAtLeast(1)
            val frameDurationUs = 1_000_000L / fps

            // Preload image bitmaps and video retrievers cleanly
            for (layer in project.layers) {
                val path = layer.mediaUri ?: continue
                if (!File(path).exists()) continue
                if (layer.type == LayerType.IMAGE) {
                    mediaHelper.loadImageBitmap(path, maxOf(outW, outH))?.let {
                        imageBitmaps[layer.id] = it
                    }
                } else if (layer.type == LayerType.VIDEO) {
                    runCatching {
                        val r = MediaMetadataRetriever()
                        r.setDataSource(path)
                        videoRetrievers[layer.id] = r
                    }
                }
            }

            val baseBitrate = when (resolution) {
                ExportResolution.HD_720 -> 5_000_000
                ExportResolution.FHD_1080 -> 9_000_000
                ExportResolution.QHD_2K -> 16_000_000
                ExportResolution.UHD_4K -> 28_000_000
            }
            val bitrate = (baseBitrate * quality.bitrateMultiplier * (fps / 30f)).toInt()

            val format = MediaFormat.createVideoFormat(codec.mimeType, outW, outH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            encoder = MediaCodec.createEncoderByType(codec.mimeType)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
            encoder.start()

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            var muxerStarted = false
            val bufferInfo = MediaCodec.BufferInfo()
            var encodedFrameCount = 0L
            val fontRegistry = FontRegistry(context)

            fun drainEncoder(endOfStream: Boolean) {
                val enc = encoder ?: return
                val mx = muxer ?: return
                if (endOfStream) {
                    enc.signalEndOfInputStream()
                }
                while (true) {
                    val outIdx = enc.dequeueOutputBuffer(bufferInfo, 10_000L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (muxerStarted) break
                            trackIndex = mx.addTrack(enc.outputFormat)
                            mx.start()
                            muxerStarted = true
                        }
                        outIdx >= 0 -> {
                            val encodedData = enc.getOutputBuffer(outIdx)
                            if (encodedData != null && bufferInfo.size > 0 && muxerStarted) {
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                    encodedData.position(bufferInfo.offset)
                                    encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                    val ptsUs = encodedFrameCount * frameDurationUs
                                    val writeInfo = MediaCodec.BufferInfo().apply {
                                        set(bufferInfo.offset, bufferInfo.size, ptsUs, bufferInfo.flags)
                                    }
                                    mx.writeSampleData(trackIndex, encodedData, writeInfo)
                                    encodedFrameCount++
                                }
                            }
                            enc.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                break
                            }
                        }
                    }
                }
            }

            var lastVideoFrameLayerId: String? = null
            var lastVideoBucket: Long = -1L
            var lastVideoBmp: Bitmap? = null

            for (frameIdx in 0 until totalFrames) {
                currentCoroutineContext().ensureActive()
                val timeMs = (frameIdx * 1000L) / fps

                val canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    inputSurface.lockHardwareCanvas()
                } else {
                    inputSurface.lockCanvas(null)
                }

                try {
                    FrameCanvasRenderer.drawFrame(
                        canvas = canvas,
                        width = outW.toFloat(),
                        height = outH.toFloat(),
                        project = project,
                        timeMs = timeMs,
                        fontRegistry = fontRegistry,
                        bitmapLookup = { layer: EditorLayer, nowMs: Long ->
                            when (layer.type) {
                                LayerType.IMAGE -> imageBitmaps[layer.id]
                                LayerType.VIDEO -> {
                                    val retriever = videoRetrievers[layer.id]
                                    if (retriever != null) {
                                        val mediaMs = (nowMs - layer.startTimeMs + layer.mediaTrimStartMs).coerceAtLeast(0L)
                                        val bucket = (mediaMs / 66L) * 66L
                                        if (lastVideoFrameLayerId != layer.id || lastVideoBucket != bucket || lastVideoBmp == null) {
                                            lastVideoBmp?.recycle()
                                            lastVideoBmp = runCatching {
                                                retriever.getFrameAtTime(bucket * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                            }.getOrNull()
                                            lastVideoFrameLayerId = layer.id
                                            lastVideoBucket = bucket
                                        }
                                        lastVideoBmp
                                    } else null
                                }
                                else -> null
                            }
                        },
                        selectedLayerId = null,
                        drawSelectionOutline = false
                    )
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }

                drainEncoder(endOfStream = false)

                if (frameIdx % 4 == 0 || frameIdx == totalFrames - 1) {
                    val pct = (frameIdx + 1).toFloat() / totalFrames.toFloat()
                    onProgress(pct.coerceIn(0f, 0.96f), "Rendering frame ${frameIdx + 1} / $totalFrames")
                }
            }

            lastVideoBmp?.recycle()
            drainEncoder(endOfStream = true)

            onProgress(0.98f, "Saving MP4 to device gallery...")
            if (muxerStarted) {
                muxer.stop()
            }
            muxer.release()
            muxer = null
            encoder.stop()
            encoder.release()
            encoder = null
            inputSurface.release()
            inputSurface = null

            val safeName = project.name.replace(Regex("[^a-zA-Z0-9_ -]"), "").ifBlank { "MotionCraft" }
            val fileName = "${safeName}_${resolution.label}_${fps}fps_${System.currentTimeMillis() % 10000}.mp4"
            val savedUri = saveMp4ToDevice(context, tempFile, fileName)
            tempFile.delete()

            ExportStatus.Success(fileName = fileName, savedUri = savedUri)
        } catch (oom: OutOfMemoryError) {
            tempFile.delete()
            mediaHelper.clearCache()
            ExportStatus.Error(
                "Device ran low on memory at ${resolution.label}. Close other apps or export at 720p / 1080p."
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            tempFile.delete()
            throw e
        } catch (e: Exception) {
            tempFile.delete()
            ExportStatus.Error(
                "Export failed on this device (${e.localizedMessage ?: "codec error"}). Try 720p/1080p H.264."
            )
        } finally {
            videoRetrievers.values.forEach { runCatching { it.release() } }
            runCatching { inputSurface?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { muxer?.release() }
        }
    }

    private fun computeEncodedSize(aspectW: Int, aspectH: Int, res: ExportResolution): Pair<Int, Int> {
        val longSide = maxOf(res.width, res.height)
        val shortSide = minOf(res.width, res.height)
        val rawW: Int
        val rawH: Int
        if (aspectW == aspectH) {
            rawW = shortSide
            rawH = shortSide
        } else if (aspectW > aspectH) {
            rawW = longSide
            rawH = shortSide
        } else {
            rawW = shortSide
            rawH = longSide
        }
        // Align to multiples of 16 for universal hardware MediaCodec compatibility
        return ((rawW / 16) * 16).coerceAtLeast(320) to ((rawH / 16) * 16).coerceAtLeast(320)
    }

    private fun saveMp4ToDevice(context: Context, sourceFile: File, fileName: String): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Motion Craft")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                return uri.toString()
            }
        }
        val moviesDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "Motion Craft").apply {
            mkdirs()
        }
        val dest = File(moviesDir, fileName)
        FileInputStream(sourceFile).use { input ->
            FileOutputStream(dest).use { out -> input.copyTo(out) }
        }
        return dest.absolutePath
    }
}
