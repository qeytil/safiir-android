package com.safiir.android.graphics.engine

import android.opengl.GLES30
import android.opengl.GLUtils
import com.safiir.android.graphics.animation.EvaluatedScene
import com.safiir.android.graphics.animation.Mat4
import com.safiir.android.graphics.document.LightType
import com.safiir.android.graphics.document.NodeType
import com.safiir.android.graphics.document.PrimitiveType
import com.safiir.android.graphics.document.Projection
import com.safiir.android.graphics.document.PathSpec
import com.safiir.android.graphics.document.TextSpec

class GlSceneRenderer {

    private class GlMesh(val vao: Int, val vbo: Int, val ebo: Int, val indexCount: Int)

    private var meshProgram = 0
    private var textProgram = 0
    private var particleProgram = 0
    private var initialized = false

    private val meshCache = HashMap<PrimitiveType, GlMesh>()
    private val pathMeshCache = HashMap<String, Pair<PathSpec, GlMesh>>()
    private val textCache = HashMap<String, Int>()
    private val textAspect = HashMap<Int, Float>()

    private var textVao = 0
    private var textVbo = 0
    private var particleVao = 0
    private var particleVbo = 0

    fun init() {
        if (initialized) return
        meshProgram = GlUtil.createProgram(GlShaders.MESH_VS, GlShaders.MESH_FS)
        textProgram = GlUtil.createProgram(GlShaders.TEXT_VS, GlShaders.TEXT_FS)
        particleProgram = GlUtil.createProgram(GlShaders.PARTICLE_VS, GlShaders.PARTICLE_FS)

        textVao = createVao()
        textVbo = createBuffer()
        GLES30.glBindVertexArray(textVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, textVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 80, null, GLES30.GL_DYNAMIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 20, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 20, 12)
        GLES30.glBindVertexArray(0)

        particleVao = createVao()
        particleVbo = createBuffer()
        GLES30.glBindVertexArray(particleVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, particleVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 2000 * 3 * 4, null, GLES30.GL_DYNAMIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 12, 0)
        GLES30.glBindVertexArray(0)

        initialized = true
    }

    fun draw(scene: EvaluatedScene, width: Int, height: Int) {
        if (!initialized) init()
        if (width <= 0 || height <= 0) return
        val aspect = width.toFloat() / height.toFloat()
        val cam = scene.camera
        val view = Mat4.lookAt(cam.position, cam.target, cam.up)
        val proj = if (cam.projection == Projection.ORTHOGRAPHIC) {
            Mat4.ortho(cam.orthoHeight, aspect, cam.near, cam.far)
        } else {
            Mat4.perspective(cam.fov, aspect, cam.near, cam.far)
        }
        val viewProj = Mat4.multiply(proj, view)

        val bg = scene.environment.backgroundColor
        GLES30.glViewport(0, 0, width, height)
        GLES30.glClearColor(bg.r, bg.g, bg.b, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        drawMeshes(scene, viewProj)
        drawTexts(scene, viewProj)
        drawParticles(scene, viewProj)

        GLES30.glBindVertexArray(0)
        GLES30.glUseProgram(0)
    }

    private fun drawMeshes(scene: EvaluatedScene, viewProj: FloatArray) {
        val meshNodes = scene.nodes.filter {
            it.node.visible && it.node.type != NodeType.TEXT && it.node.type != NodeType.PARTICLES &&
                it.node.type != NodeType.GROUP && (it.node.primitive != null || (it.node.type == NodeType.PATH && it.node.path != null))
        }
        val activePathIds = meshNodes.filter { it.node.type == NodeType.PATH }.map { it.node.id }.toSet()
        val stalePathIds = pathMeshCache.keys.filter { it !in activePathIds }
        for (id in stalePathIds) pathMeshCache.remove(id)?.second?.let(::deleteMesh)
        if (meshNodes.isEmpty()) return
        GLES30.glUseProgram(meshProgram)
        setMeshEnvironment(scene)
        val uMVP = GLES30.glGetUniformLocation(meshProgram, "uMVP")
        val uModel = GLES30.glGetUniformLocation(meshProgram, "uModel")
        val uColor = GLES30.glGetUniformLocation(meshProgram, "uColor")
        val uEmissive = GLES30.glGetUniformLocation(meshProgram, "uEmissive")
        val uMetallic = GLES30.glGetUniformLocation(meshProgram, "uMetallic")
        val uRoughness = GLES30.glGetUniformLocation(meshProgram, "uRoughness")
        for (node in meshNodes) {
            val pathSpec = if (node.node.type == NodeType.PATH) node.node.path else null
            val mesh = if (pathSpec != null) {
                val cached = pathMeshCache[node.node.id]
                if (cached != null && cached.first == pathSpec) cached.second else {
                    cached?.second?.let(::deleteMesh)
                    uploadMesh(MeshBuilder.buildPath(pathSpec.points, pathSpec.strokeWidth, pathSpec.closed)).also {
                        pathMeshCache[node.node.id] = pathSpec to it
                    }
                }
            } else {
                val type = node.node.primitive ?: continue
                meshCache.getOrPut(type) { uploadMesh(type) }
            }
            val mvp = Mat4.multiply(viewProj, node.worldMatrix)
            GLES30.glUniformMatrix4fv(uMVP, 1, false, mvp, 0)
            GLES30.glUniformMatrix4fv(uModel, 1, false, node.worldMatrix, 0)
            val c = node.color
            GLES30.glUniform4f(uColor, c.r, c.g, c.b, (node.opacity * c.a).coerceIn(0f, 1f))
            GLES30.glUniform1f(uEmissive, node.emissiveIntensity)
            if (uMetallic >= 0) GLES30.glUniform1f(uMetallic, node.node.material.metallic.coerceIn(0f, 1f))
            if (uRoughness >= 0) GLES30.glUniform1f(uRoughness, node.node.material.roughness.coerceIn(0f, 1f))
            GLES30.glBindVertexArray(mesh.vao)
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, mesh.indexCount, GLES30.GL_UNSIGNED_INT, 0)
            GLES30.glBindVertexArray(0)
        }
    }

    private fun setMeshEnvironment(scene: EvaluatedScene) {
        val env = scene.environment
        var ar = env.ambientColor.r * env.ambientIntensity
        var ag = env.ambientColor.g * env.ambientIntensity
        var ab = env.ambientColor.b * env.ambientIntensity
        val dirs = FloatArray(12)
        val positions = FloatArray(12)
        val colors = FloatArray(12)
        val ranges = FloatArray(4)
        val spotCosines = FloatArray(4)
        val types = IntArray(4)
        var count = 0
        for (l in scene.lights) {
            if (l.type == LightType.AMBIENT) {
                ar += l.color.r * l.intensity * 0.1f
                ag += l.color.g * l.intensity * 0.1f
                ab += l.color.b * l.intensity * 0.1f
                continue
            }
            if (count >= 4) break
            val d = l.direction.normalized()
            dirs[count * 3] = d.x
            dirs[count * 3 + 1] = d.y
            dirs[count * 3 + 2] = d.z
            positions[count * 3] = l.position.x
            positions[count * 3 + 1] = l.position.y
            positions[count * 3 + 2] = l.position.z
            colors[count * 3] = l.color.r * l.intensity
            colors[count * 3 + 1] = l.color.g * l.intensity
            colors[count * 3 + 2] = l.color.b * l.intensity
            ranges[count] = l.range.coerceAtLeast(0.01f)
            spotCosines[count] = Math.cos(Math.toRadians((l.spotAngleDeg * 0.5f).toDouble())).toFloat()
            types[count] = when (l.type) {
                LightType.DIRECTIONAL -> 0
                LightType.POINT -> 1
                LightType.SPOT -> 2
                LightType.AMBIENT -> 0
            }
            count++
        }
        val uAmbient = GLES30.glGetUniformLocation(meshProgram, "uAmbient")
        if (uAmbient >= 0) GLES30.glUniform3f(uAmbient, ar, ag, ab)
        val uLightCount = GLES30.glGetUniformLocation(meshProgram, "uLightCount")
        if (uLightCount >= 0) GLES30.glUniform1i(uLightCount, count)
        val uDirs = GLES30.glGetUniformLocation(meshProgram, "uLightDir[0]")
        if (uDirs >= 0) GLES30.glUniform3fv(uDirs, 4, dirs, 0)
        val uPositions = GLES30.glGetUniformLocation(meshProgram, "uLightPos[0]")
        if (uPositions >= 0) GLES30.glUniform3fv(uPositions, 4, positions, 0)
        val uColors = GLES30.glGetUniformLocation(meshProgram, "uLightColor[0]")
        if (uColors >= 0) GLES30.glUniform3fv(uColors, 4, colors, 0)
        val uRanges = GLES30.glGetUniformLocation(meshProgram, "uLightRange[0]")
        if (uRanges >= 0) GLES30.glUniform1fv(uRanges, 4, ranges, 0)
        val uSpotCos = GLES30.glGetUniformLocation(meshProgram, "uSpotCos[0]")
        if (uSpotCos >= 0) GLES30.glUniform1fv(uSpotCos, 4, spotCosines, 0)
        val uTypes = GLES30.glGetUniformLocation(meshProgram, "uLightType[0]")
        if (uTypes >= 0) GLES30.glUniform1iv(uTypes, 4, types, 0)
        val cam = scene.camera
        val uCam = GLES30.glGetUniformLocation(meshProgram, "uCamPos")
        if (uCam >= 0) GLES30.glUniform3f(uCam, cam.position.x, cam.position.y, cam.position.z)
        val fog = if (env.fogEnabled) 1f else 0f
        val uFog = GLES30.glGetUniformLocation(meshProgram, "uFogEnabled")
        if (uFog >= 0) GLES30.glUniform1f(uFog, fog)
        val uFogColor = GLES30.glGetUniformLocation(meshProgram, "uFogColor")
        if (uFogColor >= 0) GLES30.glUniform3f(uFogColor, env.fogColor.r, env.fogColor.g, env.fogColor.b)
        val uFogStart = GLES30.glGetUniformLocation(meshProgram, "uFogStart")
        if (uFogStart >= 0) GLES30.glUniform1f(uFogStart, env.fogStart)
        val uFogEnd = GLES30.glGetUniformLocation(meshProgram, "uFogEnd")
        if (uFogEnd >= 0) GLES30.glUniform1f(uFogEnd, env.fogEnd)
    }

    private fun drawTexts(scene: EvaluatedScene, viewProj: FloatArray) {
        val nodes = scene.nodes.filter { it.node.visible && it.node.type == NodeType.TEXT && it.node.text != null }
        if (nodes.isEmpty()) return
        GLES30.glUseProgram(textProgram)
        val uMVP = GLES30.glGetUniformLocation(textProgram, "uMVP")
        val uColor = GLES30.glGetUniformLocation(textProgram, "uColor")
        val uTex = GLES30.glGetUniformLocation(textProgram, "uTex")
        GLES30.glUniform1i(uTex, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        for (node in nodes) {
            val spec = node.node.text ?: continue
            if (spec.text.isBlank()) continue
            val key = spec.text + "|" + spec.sizeSp + "|" + spec.weight + "|" + spec.align + "|" + spec.tracking + "|" + spec.lineHeight
            val tex = textCache.getOrPut(key) { uploadText(spec) }
            val aspect = textAspect[tex] ?: 1f
            val h = (spec.sizeSp / 100f).coerceAtLeast(0.02f)
            val w = h * aspect
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, textVbo)
            GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, 80, textQuad(w, h).toFloatBuffer())
            val mvp = Mat4.multiply(viewProj, node.worldMatrix)
            GLES30.glUniformMatrix4fv(uMVP, 1, false, mvp, 0)
            val c = spec.color
            GLES30.glUniform4f(uColor, c.r, c.g, c.b, (c.a * node.opacity).coerceIn(0f, 1f))
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
            GLES30.glBindVertexArray(textVao)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
            GLES30.glBindVertexArray(0)
        }
    }

    private fun drawParticles(scene: EvaluatedScene, viewProj: FloatArray) {
        val nodes = scene.nodes.filter { it.node.visible && it.node.type == NodeType.PARTICLES && it.node.particles != null }
        if (nodes.isEmpty()) return
        GLES30.glUseProgram(particleProgram)
        val uMVP = GLES30.glGetUniformLocation(particleProgram, "uMVP")
        val uColor = GLES30.glGetUniformLocation(particleProgram, "uColor")
        val uSize = GLES30.glGetUniformLocation(particleProgram, "uSize")
        GLES30.glUniformMatrix4fv(uMVP, 1, false, viewProj, 0)
        GLES30.glBindVertexArray(particleVao)
        // Decorative particles should blend over geometry without writing depth,
        // so a dust cloud cannot turn into an opaque wall in front of the subject.
        GLES30.glDepthMask(false)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        for (node in nodes) {
            val spec = node.node.particles ?: continue
            val positions = ParticleMath.compute(spec, scene.timeMs, node.worldMatrix)
            if (positions.isEmpty()) continue
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, particleVbo)
            GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, positions.size * 4, positions.toFloatBuffer())
            val color = spec.color
            GLES30.glUniform4f(uColor, color.r, color.g, color.b, color.a.coerceIn(0f, 0.75f))
            GLES30.glUniform1f(uSize, (spec.size * 24f).coerceIn(1f, 24f))
            GLES30.glDrawArrays(GLES30.GL_POINTS, 0, positions.size / 3)
        }
        GLES30.glDepthMask(true)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glBindVertexArray(0)
    }

    private fun deleteMesh(mesh: GlMesh) {
        GLES30.glDeleteBuffers(1, intArrayOf(mesh.vbo), 0)
        GLES30.glDeleteBuffers(1, intArrayOf(mesh.ebo), 0)
        GLES30.glDeleteVertexArrays(1, intArrayOf(mesh.vao), 0)
    }

    private fun uploadMesh(type: PrimitiveType): GlMesh = uploadMesh(MeshBuilder.build(type))

    private fun uploadMesh(data: MeshData): GlMesh {
        val vao = createVao()
        val vbo = createBuffer()
        val ebo = createBuffer()
        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.vertices.size * 4, data.vertices.toFloatBuffer(), GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ebo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, data.indices.size * 4, data.indices.toIntBuffer(), GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 24, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 24, 12)
        GLES30.glBindVertexArray(0)
        return GlMesh(vao, vbo, ebo, data.indices.size)
    }

    private fun uploadText(spec: TextSpec): Int {
        val bitmap = TextTextureFactory.render(spec)
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        textAspect[id] = bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)
        bitmap.recycle()
        return id
    }

    private fun textQuad(w: Float, h: Float): FloatArray {
        val x = w / 2f
        val y = h / 2f
        return floatArrayOf(
            -x, -y, 0f, 0f, 0f,
            x, -y, 0f, 1f, 0f,
            -x, y, 0f, 0f, 1f,
            x, y, 0f, 1f, 1f,
        )
    }

    fun release() {
        if (!initialized) return
        for (m in meshCache.values) deleteMesh(m)
        meshCache.clear()
        for ((_, cached) in pathMeshCache.values) deleteMesh(cached)
        pathMeshCache.clear()
        for (t in textCache.values) GLES30.glDeleteTextures(1, intArrayOf(t), 0)
        textCache.clear()
        textAspect.clear()
        if (textVbo != 0) GLES30.glDeleteBuffers(1, intArrayOf(textVbo), 0)
        if (textVao != 0) GLES30.glDeleteVertexArrays(1, intArrayOf(textVao), 0)
        if (particleVbo != 0) GLES30.glDeleteBuffers(1, intArrayOf(particleVbo), 0)
        if (particleVao != 0) GLES30.glDeleteVertexArrays(1, intArrayOf(particleVao), 0)
        if (meshProgram != 0) GLES30.glDeleteProgram(meshProgram)
        if (textProgram != 0) GLES30.glDeleteProgram(textProgram)
        if (particleProgram != 0) GLES30.glDeleteProgram(particleProgram)
        meshProgram = 0
        textProgram = 0
        particleProgram = 0
        textVao = 0
        textVbo = 0
        particleVao = 0
        particleVbo = 0
        initialized = false
    }

    private fun createVao(): Int {
        val a = IntArray(1)
        GLES30.glGenVertexArrays(1, a, 0)
        return a[0]
    }

    private fun createBuffer(): Int {
        val b = IntArray(1)
        GLES30.glGenBuffers(1, b, 0)
        return b[0]
    }
}
