package com.safiir.android.graphics.animation

import com.safiir.android.graphics.document.AnimTarget
import com.safiir.android.graphics.document.AnimationTrack
import com.safiir.android.graphics.document.Camera
import com.safiir.android.graphics.document.ColorRGBA
import com.safiir.android.graphics.document.Easing
import com.safiir.android.graphics.document.Keyframe
import com.safiir.android.graphics.document.Light
import com.safiir.android.graphics.document.SceneDocument
import com.safiir.android.graphics.document.SceneNode
import com.safiir.android.graphics.document.Vec3
import kotlin.math.max
import kotlin.math.pow

object Interpolation {
    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
    fun lerp(a: Vec3, b: Vec3, t: Float): Vec3 = Vec3(lerp(a.x, b.x, t), lerp(a.y, b.y, t), lerp(a.z, b.z, t))
    fun lerp(a: ColorRGBA, b: ColorRGBA, t: Float): ColorRGBA = ColorRGBA(
        lerp(a.r, b.r, t), lerp(a.g, b.g, t), lerp(a.b, b.b, t), lerp(a.a, b.a, t),
    )

    fun apply(easing: Easing, t: Float, bezier: List<Float>?): Float {
        val x = t.coerceIn(0f, 1f)
        return when (easing) {
            Easing.LINEAR -> x
            Easing.EASE_IN -> x * x
            Easing.EASE_OUT -> 1f - (1f - x).pow(2)
            Easing.EASE_IN_OUT -> if (x < 0.5f) 2f * x * x else 1f - (-2f * x + 2f).pow(2) / 2f
            Easing.STEP -> if (x < 1f) 0f else 1f
            Easing.BEZIER -> cubicBezierEase(x, bezier ?: listOf(0.42f, 0f, 0.58f, 1f))
        }
    }

    private fun cubicBezierEase(t: Float, b: List<Float>): Float {
        if (b.size < 4) return t
        val x1 = b[0]
        val y1 = b[1]
        val x2 = b[2]
        val y2 = b[3]
        fun bezX(s: Float): Float {
            val u = 1f - s
            return 3f * u * u * s * x1 + 3f * u * s * s * x2 + s * s * s
        }
        var lo = 0f
        var hi = 1f
        var s = t
        repeat(24) {
            if (bezX(s) < t) lo = s else hi = s
            s = (lo + hi) / 2f
        }
        val u = 1f - s
        return 3f * u * u * s * y1 + 3f * u * s * s * y2 + s * s * s
    }
}

private data class Sampled(
    val scalar: Float? = null,
    val vector: Vec3? = null,
    val color: ColorRGBA? = null,
)

object SceneEvaluator {

    fun evaluate(doc: SceneDocument, timeMs: Int): EvaluatedScene {
        val t = timeMs.coerceIn(0, doc.project.durationMs)

        val nodePos = HashMap<String, Vec3>()
        val nodeRot = HashMap<String, Vec3>()
        val nodeScale = HashMap<String, Vec3>()
        val nodeOpacity = HashMap<String, Float>()
        val nodeEmissive = HashMap<String, Float>()
        val nodeColor = HashMap<String, ColorRGBA>()
        val lightIntensity = HashMap<String, Float>()
        var camPos: Vec3? = null
        var camTarget: Vec3? = null
        var camFov: Float? = null

        for (track in doc.animationTracks) {
            val s = sample(track, t) ?: continue
            when (track.target) {
                AnimTarget.POSITION -> s.vector?.let { nodePos[track.targetId] = it }
                AnimTarget.ROTATION -> s.vector?.let { nodeRot[track.targetId] = it }
                AnimTarget.SCALE -> s.vector?.let { nodeScale[track.targetId] = it }
                AnimTarget.OPACITY -> s.scalar?.let { nodeOpacity[track.targetId] = it }
                AnimTarget.EMISSIVE_INTENSITY -> s.scalar?.let { nodeEmissive[track.targetId] = it }
                AnimTarget.COLOR -> s.color?.let { nodeColor[track.targetId] = it }
                AnimTarget.CAMERA_POSITION -> s.vector?.let { camPos = it }
                AnimTarget.CAMERA_TARGET -> s.vector?.let { camTarget = it }
                AnimTarget.CAMERA_FOV -> s.scalar?.let { camFov = it }
                AnimTarget.LIGHT_INTENSITY -> s.scalar?.let { lightIntensity[track.targetId] = it }
                AnimTarget.PARTICLE_RATE -> Unit
            }
        }

        val prelim = doc.nodes.map { n ->
            EvaluatedNode(
                node = n.copy(visible = n.visible && t >= n.startMs && t < n.endMs),
                position = nodePos[n.id] ?: n.position,
                rotation = nodeRot[n.id] ?: n.rotation,
                scale = nodeScale[n.id] ?: n.scale,
                opacity = (nodeOpacity[n.id] ?: n.material.opacity).coerceIn(0f, 1f),
                emissiveIntensity = nodeEmissive[n.id] ?: n.material.emissiveIntensity,
                color = nodeColor[n.id] ?: n.material.baseColor,
                worldMatrix = Mat4.identity(),
            )
        }
        val byId = prelim.associateBy { it.node.id }
        val memo = HashMap<String, FloatArray>()
        fun worldOf(id: String, depth: Int): FloatArray {
            if (depth > 64) return Mat4.identity()
            memo[id]?.let { return it }
            val n = byId[id] ?: return Mat4.identity()
            val local = Mat4.composeTRS(n.position, n.rotation, n.scale)
            val pid = n.node.parentId
            val w = if (pid == null || pid == id) local else Mat4.multiply(worldOf(pid, depth + 1), local)
            memo[id] = w
            return w
        }
        val nodes = prelim.map { it.copy(worldMatrix = worldOf(it.node.id, 0)) }

        val lights = doc.lights.map { l ->
            val i = lightIntensity[l.id]
            if (i != null) l.copy(intensity = i) else l
        }

        val camera = doc.camera.copy(
            position = camPos ?: doc.camera.position,
            target = camTarget ?: doc.camera.target,
            fov = camFov ?: doc.camera.fov,
        )

        return EvaluatedScene(
            document = doc,
            camera = camera,
            environment = doc.environment,
            lights = lights,
            nodes = nodes,
            timeMs = t,
        )
    }

    private fun sample(track: AnimationTrack, timeMs: Int): Sampled? {
        val kfs = track.keyframes.sortedBy { it.timeMs }
        if (kfs.isEmpty()) return null
        var t = timeMs
        if (track.loop && kfs.size > 1) {
            val first = kfs.first().timeMs
            val last = kfs.last().timeMs
            val period = last - first
            if (period > 0) {
                val rel = ((timeMs - first) % period + period) % period
                t = first + rel
            }
        }
        if (t <= kfs.first().timeMs) return kfs.first().toSampled()
        if (t >= kfs.last().timeMs) return kfs.last().toSampled()
        var i = 0
        while (i < kfs.size - 1 && t > kfs[i + 1].timeMs) i++
        val a = kfs[i]
        val b = kfs[i + 1]
        val span = max(1f, (b.timeMs - a.timeMs).toFloat())
        val localT = ((t - a.timeMs) / span).coerceIn(0f, 1f)
        val e = Interpolation.apply(a.easing, localT, a.bezier)
        return interpolate(a, b, e)
    }

    private fun interpolate(a: Keyframe, b: Keyframe, e: Float): Sampled {
        val sa = a.scalar
        val sb = b.scalar
        if (sa != null && sb != null) return Sampled(scalar = Interpolation.lerp(sa, sb, e))
        val va = a.vector
        val vb = b.vector
        if (va != null && vb != null) return Sampled(vector = Interpolation.lerp(va, vb, e))
        val ca = a.color
        val cb = b.color
        if (ca != null && cb != null) return Sampled(color = Interpolation.lerp(ca, cb, e))
        return a.toSampled()
    }

    private fun Keyframe.toSampled(): Sampled = Sampled(scalar = scalar, vector = vector, color = color)
}

data class EvaluatedNode(
    val node: SceneNode,
    val position: Vec3,
    val rotation: Vec3,
    val scale: Vec3,
    val opacity: Float,
    val emissiveIntensity: Float,
    val color: ColorRGBA,
    val worldMatrix: FloatArray,
)

data class EvaluatedScene(
    val document: SceneDocument,
    val camera: Camera,
    val environment: com.safiir.android.graphics.document.Environment,
    val lights: List<Light>,
    val nodes: List<EvaluatedNode>,
    val timeMs: Int,
)
