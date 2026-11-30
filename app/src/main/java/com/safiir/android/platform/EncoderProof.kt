package com.safiir.android.platform

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.GLES30
import com.safiir.android.graphics.engine.EglCore
import java.io.File

object EncoderProof {

    data class Result(val success: Boolean, val message: String)

    fun run(context: Context, width: Int = 960, height: Int = 540, fps: Int = 24, seconds: Int = 1): Result {
        val file = File(context.cacheDir, "safiir_proof_" + System.currentTimeMillis() + ".mp4")
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var egl: EglCore? = null
        var inputSurface: android.view.Surface? = null
        var eglSurface: android.opengl.EGLSurface? = null
        val info = MediaCodec.BufferInfo()
        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height)
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            format.setInteger(MediaFormat.KEY_BIT_RATE, 2_000_000)
            format.setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            val c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codec = c
            c.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val input = c.createInputSurface()
            inputSurface = input
            c.start()
            val m = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = m
            val e = EglCore()
            egl = e
            val s = e.createWindowSurface(input)
            eglSurface = s
            e.makeCurrent(s)
            var trackIndex = -1
            var muxerStarted = false
            fun drain(endOfStream: Boolean) {
                val timeout = if (endOfStream) 10_000L else 0L
                var safety = 0
                while (safety++ < 10_000) {
                    val idx = c.dequeueOutputBuffer(info, timeout)
                    when {
                        idx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) return
                        idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            trackIndex = m.addTrack(c.outputFormat)
                            m.start()
                            muxerStarted = true
                        }
                        idx >= 0 -> {
                            val buf = c.getOutputBuffer(idx) ?: throw IllegalStateException("null output buffer")
                            if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                            if (info.size != 0) {
                                if (!muxerStarted) throw IllegalStateException("muxer not started")
                                buf.position(info.offset)
                                buf.limit(info.offset + info.size)
                                m.writeSampleData(trackIndex, buf, info)
                            }
                            c.releaseOutputBuffer(idx, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                        }
                    }
                }
            }
            val frames = (fps * seconds).coerceAtLeast(1)
            for (frame in 0 until frames) {
                e.setPresentationTime(s, frame * 1_000_000_000L / fps)
                GLES30.glViewport(0, 0, width, height)
                val t = frame.toFloat() / frames
                GLES30.glClearColor(0.1f + 0.4f * t, 0.2f, 0.5f - 0.3f * t, 1f)
                GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
                GLES30.glFinish()
                e.swapBuffers(s)
                drain(false)
            }
            c.signalEndOfInputStream()
            drain(true)
        } catch (th: Throwable) {
            return Result(false, th.message ?: "Encoder proof failed")
        } finally {
            runCatching { val s = eglSurface; val e = egl; if (s != null && e != null) e.releaseSurface(s) }
            runCatching { egl?.release() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { inputSurface?.release() }
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
        }
        val result = verify(file)
        file.delete()
        return result
    }

    private fun verify(file: File): Result {
        return try {
            val extractor = MediaExtractor()
            extractor.setDataSource(file.absolutePath)
            var found = false
            var description = ""
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/")) {
                    found = mime == MediaFormat.MIMETYPE_VIDEO_AVC
                    val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
                    val w = if (format.containsKey(MediaFormat.KEY_WIDTH)) format.getInteger(MediaFormat.KEY_WIDTH) else 0
                    val h = if (format.containsKey(MediaFormat.KEY_HEIGHT)) format.getInteger(MediaFormat.KEY_HEIGHT) else 0
                    description = mime + ", " + w + "x" + h + ", " + (durationUs / 1000L) + " ms"
                }
            }
            extractor.release()
            if (found) Result(true, "valid H.264 MP4 (" + description + ")") else Result(false, "no H.264 video track (" + description + ")")
        } catch (th: Throwable) {
            Result(false, th.message ?: "verification failed")
        }
    }
}
