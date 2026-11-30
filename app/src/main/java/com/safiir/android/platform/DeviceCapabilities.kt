package com.safiir.android.platform

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build

class DeviceCapabilities(private val context: Context) {

    data class DeviceInfo(
        val manufacturer: String,
        val model: String,
        val androidVersion: String,
        val apiLevel: Int,
        val hardware: String,
        val glEsVersion: String,
        val memoryClassMb: Int,
        val availableMemMb: Long,
        val encoderDraft: Boolean,
        val encoderStandard: Boolean,
        val encoderHigh: Boolean,
    )

    fun info(): DeviceInfo {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memory)
        val gl = try {
            am.deviceConfigurationInfo.glEsVersion
        } catch (t: Throwable) {
            "unknown"
        }
        return DeviceInfo(
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            androidVersion = Build.VERSION.RELEASE,
            apiLevel = Build.VERSION.SDK_INT,
            hardware = Build.HARDWARE,
            glEsVersion = gl,
            memoryClassMb = am.memoryClass,
            availableMemMb = memory.availMem / (1024L * 1024L),
            encoderDraft = encoderSupported(960, 540) || encoderSupported(540, 960),
            encoderStandard = encoderSupported(1280, 720) || encoderSupported(720, 1280),
            encoderHigh = encoderSupported(1920, 1080) || encoderSupported(1080, 1920),
        )
    }

    fun encoderSupported(width: Int, height: Int): Boolean = try {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        list.codecInfos.any { info ->
            if (!info.isEncoder) return@any false
            if (!info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) }) return@any false
            val caps = try {
                info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
            } catch (t: Throwable) {
                return@any false
            }
            if (!caps.colorFormats.contains(MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)) return@any false
            caps.videoCapabilities?.isSizeSupported(width, height) == true
        }
    } catch (t: Throwable) {
        false
    }
}
