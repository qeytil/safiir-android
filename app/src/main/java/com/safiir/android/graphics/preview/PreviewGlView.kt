package com.safiir.android.graphics.preview

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import com.safiir.android.graphics.animation.SceneEvaluator
import com.safiir.android.graphics.document.SceneDocument
import com.safiir.android.graphics.engine.GlSceneRenderer
import com.safiir.android.graphics.engine.PlaybackClock
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class PreviewState {
    @Volatile
    var document: SceneDocument? = null
    val clock = PlaybackClock()
}

class PreviewGlView(context: Context, private val state: PreviewState) : GLSurfaceView(context) {

    init {
        setEGLContextClientVersion(3)
        setRenderer(PreviewRenderer(state))
        renderMode = RENDERMODE_WHEN_DIRTY
        preserveEGLContextOnPause = true
    }

    fun setPlaybackActive(active: Boolean) {
        val targetMode = if (active) RENDERMODE_CONTINUOUSLY else RENDERMODE_WHEN_DIRTY
        if (renderMode != targetMode) renderMode = targetMode
        if (!active) requestRender()
    }
}

private class PreviewRenderer(private val state: PreviewState) : GLSurfaceView.Renderer {

    private var renderer: GlSceneRenderer? = null
    private var width = 1
    private var height = 1

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        renderer?.release()
        renderer = GlSceneRenderer().also { it.init() }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        this.width = width.coerceAtLeast(1)
        this.height = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, this.width, this.height)
    }

    override fun onDrawFrame(gl: GL10?) {
        val r = renderer ?: return
        val doc = state.document
        if (doc == null) {
            GLES30.glClearColor(0.05f, 0.06f, 0.085f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            return
        }
        val t = state.clock.currentMs(doc.project.durationMs)
        val scene = SceneEvaluator.evaluate(doc, t)
        r.draw(scene, width, height)
    }
}
