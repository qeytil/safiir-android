package com.safiir.android.ui.preflight

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class FpsProbeView(context: Context, private val onResult: (Float, String) -> Unit) : GLSurfaceView(context), GLSurfaceView.Renderer {

    private var frames = 0
    private var startNanos = 0L
    private var reported = false
    private var rendererName = ""

    init {
        setEGLContextClientVersion(3)
        setRenderer(this)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        rendererName = GLES30.glGetString(GLES30.GL_RENDERER) ?: ""
        startNanos = System.nanoTime()
        frames = 0
        reported = false
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glClearColor(0.1f, 0.12f, 0.16f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        frames++
        val now = System.nanoTime()
        if (!reported && startNanos > 0 && now - startNanos >= 3_000_000_000L) {
            reported = true
            val fps = frames * 1_000_000_000f / (now - startNanos)
            post { onResult(fps, rendererName) }
        }
    }
}
