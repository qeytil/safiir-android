package com.safiir.android.export

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.os.Build
import android.provider.MediaStore
import android.view.Surface
import com.safiir.android.graphics.animation.SceneEvaluator
import com.safiir.android.graphics.document.SceneDocument
import com.safiir.android.graphics.engine.EglCore
import com.safiir.android.graphics.engine.GlSceneRenderer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

class VideoExporter(private val context: Context) {

    data class Request(
        val document: SceneDocument,
        val profile: ExportProfile,
        val width: Int,
        val height: Int,
        val fps: Int,
        val bitrate: Int,
        val displayName: String,
    )

    data class Result(val success: Boolean, val uri: Uri?, val message: String)

    private class EncoderState {
        var trackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()
    }

    suspend fun export(request: Request, onProgress: (Int, Int) -> Unit): Result = withContext(Dispatchers.Default) {
        val durationMs = request.document.project.durationMs
        val totalFrames = ((durationMs.toLong() * request.fps) / 1000L).toInt().coerceAtLeast(1)
        val tempFile = File(context.cacheDir, "safiir_export_" + System.currentTimeMillis() + ".mp4")
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var egl: EglCore? = null
        var eglSurface: EGLSurface? = null
        var renderer: GlSceneRenderer? = null
        var inputSurface: Surface? = null
        var success = false
        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, request.width, request.height)
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            format.setInteger(MediaFormat.KEY_BIT_RATE, request.bitrate)
            format.setInteger(MediaFormat.KEY_FRAME_RATE, request.fps)
            format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            val c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codec = c
            c.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = c.createInputSurface()
            inputSurface = surface
            c.start()
            val m = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = m
            val e = EglCore()
            egl = e
            val s = e.createWindowSurface(surface)
            eglSurface = s
            e.makeCurrent(s)
            val r = GlSceneRenderer()
            renderer = r
            r.init()
            val state = EncoderState()
            for (frame in 0 until totalFrames) {
                coroutineContext.ensureActive()
                val timeUs = frame * 1_000_000L / request.fps
                e.setPresentationTime(s, timeUs * 1000L)
                GLES30.glViewport(0, 0, request.width, request.height)
                val sceneTimeMs = (frame * 1000L / request.fps).toInt()
                r.draw(SceneEvaluator.evaluate(request.document, sceneTimeMs), request.width, request.height)
                GLES30.glFinish()
                e.swapBuffers(s)
                drain(c, m, state, false)
                onProgress(frame + 1, totalFrames)
            }
            c.signalEndOfInputStream()
            drain(c, m, state, true)
            success = true
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (t: Throwable) {
            return@withContext Result(false, null, t.message ?: "Export failed")
        } finally {
            runCatching { renderer?.release() }
            runCatching {
                val s = eglSurface
                val e = egl
                if (s != null && e != null) e.releaseSurface(s)
            }
            runCatching { egl?.release() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { inputSurface?.release() }
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            if (!success) tempFile.delete()
        }
        val uri = publish(tempFile, request.displayName)
        tempFile.delete()
        if (uri == null) Result(false, null, "Could not save to Movies/Safiir") else Result(true, uri, "Exported to Movies/Safiir")
    }

    private fun drain(codec: MediaCodec, muxer: MediaMuxer, state: EncoderState, endOfStream: Boolean) {
        val timeout = if (endOfStream) 10_000L else 0L
        var safety = 0
        while (safety++ < 10_000) {
            val index = codec.dequeueOutputBuffer(state.bufferInfo, timeout)
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) return
                }
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (state.muxerStarted) throw IllegalStateException("format changed twice")
                    state.trackIndex = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                    state.muxerStarted = true
                }
                index >= 0 -> {
                    val buffer = codec.getOutputBuffer(index) ?: throw IllegalStateException("null output buffer")
                    if (state.bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                        state.bufferInfo.size = 0
                    }
                    if (state.bufferInfo.size != 0) {
                        if (!state.muxerStarted) throw IllegalStateException("muxer not started")
                        buffer.position(state.bufferInfo.offset)
                        buffer.limit(state.bufferInfo.offset + state.bufferInfo.size)
                        muxer.writeSampleData(state.trackIndex, buffer, state.bufferInfo)
                    }
                    codec.releaseOutputBuffer(index, false)
                    if (state.bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
    }

    private fun publish(tempFile: File, displayName: String): Uri? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, displayName + ".mp4")
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Safiir")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val uri = context.contentResolver.insert(collection, values) ?: return null
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    tempFile.inputStream().use { it.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                context.contentResolver.update(uri, values, null, null)
                uri
            } else {
                val dir = context.getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES) ?: context.cacheDir
                val target = File(dir, displayName + ".mp4")
                tempFile.inputStream().use { input -> target.outputStream().use { input.copyTo(it) } }
                Uri.fromFile(target)
            }
        } catch (t: Throwable) {
            null
        }
    }
}
