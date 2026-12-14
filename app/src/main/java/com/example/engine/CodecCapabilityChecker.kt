package com.example.engine

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import com.example.model.ExportCodec
import com.example.model.ExportResolution

data class DeviceVideoCapabilities(
    val supports2K: Boolean,
    val supports4K: Boolean,
    val supportsHevc: Boolean,
    val maxSupportedWidth: Int,
    val maxSupportedHeight: Int
)

object CodecCapabilityChecker {

    fun inspectDevice(): DeviceVideoCapabilities {
        val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        var supportsHevc = false
        var maxW = 1080
        var maxH = 1920

        for (info in codecList.codecInfos) {
            if (!info.isEncoder) continue
            for (type in info.supportedTypes) {
                if (type.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, ignoreCase = true)) {
                    supportsHevc = true
                }
                if (type.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) ||
                    type.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, ignoreCase = true)
                ) {
                    val caps = runCatching { info.getCapabilitiesForType(type) }.getOrNull()
                    val videoCaps: MediaCodecInfo.VideoCapabilities? = caps?.videoCapabilities
                    if (videoCaps != null) {
                        val w = videoCaps.supportedWidths.upper
                        val h = videoCaps.supportedHeights.upper
                        if (w * h > maxW * maxH) {
                            maxW = w
                            maxH = h
                        }
                    }
                }
            }
        }

        val supports2K = isResolutionSupported(codecList, ExportCodec.H264.mimeType, 1440, 2560) ||
            isResolutionSupported(codecList, ExportCodec.H264.mimeType, 2560, 1440)
        val supports4K = isResolutionSupported(codecList, ExportCodec.H264.mimeType, 2160, 3840) ||
            isResolutionSupported(codecList, ExportCodec.H264.mimeType, 3840, 2160)

        return DeviceVideoCapabilities(
            supports2K = supports2K,
            supports4K = supports4K,
            supportsHevc = supportsHevc,
            maxSupportedWidth = maxW,
            maxSupportedHeight = maxH
        )
    }

    fun isResolutionSupported(resolution: ExportResolution, codec: ExportCodec): Boolean {
        if (resolution == ExportResolution.HD_720 || resolution == ExportResolution.FHD_1080) {
            return true
        }
        val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        return isResolutionSupported(codecList, codec.mimeType, resolution.width, resolution.height) ||
            isResolutionSupported(codecList, codec.mimeType, resolution.height, resolution.width)
    }

    private fun isResolutionSupported(
        codecList: MediaCodecList,
        mimeType: String,
        width: Int,
        height: Int
    ): Boolean {
        for (info in codecList.codecInfos) {
            if (!info.isEncoder) continue
            if (info.supportedTypes.none { it.equals(mimeType, ignoreCase = true) }) continue
            val caps = runCatching { info.getCapabilitiesForType(mimeType) }.getOrNull() ?: continue
            val vCaps = caps.videoCapabilities ?: continue
            if (vCaps.isSizeSupported(width, height)) return true
        }
        return false
    }
}
