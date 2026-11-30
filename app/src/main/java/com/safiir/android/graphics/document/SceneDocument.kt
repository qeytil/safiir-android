package com.safiir.android.graphics.document

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.sqrt

const val SCHEMA_VERSION = 1

const val MAX_NODES = 500
const val MAX_PARTICLES = 2000
const val MAX_DURATION_MS = 30_000
const val MIN_DURATION_MS = 500

@Serializable
data class Vec3(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    fun length(): Float = sqrt(x * x + y * y + z * z)
    fun normalized(): Vec3 {
        val l = length()
        return if (l <= 1e-6f) Vec3(0f, 0f, 0f) else Vec3(x / l, y / l, z / l)
    }
    fun isFinite(): Boolean = x.isFinite() && y.isFinite() && z.isFinite()
}

@Serializable
data class ColorRGBA(
    val r: Float = 1f,
    val g: Float = 1f,
    val b: Float = 1f,
    val a: Float = 1f,
)

@Serializable
data class ProjectFormat(
    val title: String = "Untitled Motion",
    val width: Int = 1080,
    val height: Int = 1920,
    val fps: Int = 30,
    val durationMs: Int = 15000,
)

enum class Projection { PERSPECTIVE, ORTHOGRAPHIC }

@Serializable
data class Camera(
    val projection: Projection = Projection.PERSPECTIVE,
    val position: Vec3 = Vec3(0f, 2f, 8f),
    val target: Vec3 = Vec3(0f, 0f, 0f),
    val up: Vec3 = Vec3(0f, 1f, 0f),
    val fov: Float = 45f,
    val orthoHeight: Float = 6f,
    val near: Float = 0.1f,
    val far: Float = 200f,
)

@Serializable
data class Environment(
    val backgroundColor: ColorRGBA = ColorRGBA(0.05f, 0.06f, 0.085f, 1f),
    val ambientColor: ColorRGBA = ColorRGBA(1f, 1f, 1f, 1f),
    val ambientIntensity: Float = 0.16f,
    val fogEnabled: Boolean = false,
    val fogColor: ColorRGBA = ColorRGBA(0.05f, 0.06f, 0.085f, 1f),
    val fogStart: Float = 10f,
    val fogEnd: Float = 40f,
)

enum class NodeType { GROUP, PRIMITIVE, TEXT, LINE, PATH, PARTICLES }

enum class PrimitiveType { PLANE, BOX, SPHERE, CYLINDER, CONE, TORUS }

enum class TextAlign { LEFT, CENTER, RIGHT }

enum class TextWeight { NORMAL, MEDIUM, BOLD }

@Serializable
data class Material(
    val baseColor: ColorRGBA = ColorRGBA(0.82f, 0.84f, 0.87f, 1f),
    val roughness: Float = 0.6f,
    val metallic: Float = 0f,
    val opacity: Float = 1f,
    val emissive: ColorRGBA = ColorRGBA(0f, 0f, 0f, 1f),
    val emissiveIntensity: Float = 0f,
    val doubleSided: Boolean = false,
)

@Serializable
data class TextSpec(
    val text: String = "",
    val sizeSp: Float = 72f,
    val color: ColorRGBA = ColorRGBA(1f, 1f, 1f, 1f),
    val align: TextAlign = TextAlign.CENTER,
    val weight: TextWeight = TextWeight.NORMAL,
    val tracking: Float = 0f,
    val lineHeight: Float = 1.1f,
)

@Serializable
data class MeshSpec(
    val vertices: List<Float> = emptyList(),
    val indices: List<Int> = emptyList(),
)

@Serializable
data class PathSpec(
    // Local-space polyline points. Curves can be approximated by supplying sampled points.
    val points: List<Vec3> = emptyList(),
    val strokeWidth: Float = 0.04f,
    val closed: Boolean = false,
)

@Serializable
data class ParticleSpec(
    val count: Int = 200,
    val lifetimeMs: Int = 3000,
    val emitter: Vec3 = Vec3(0f, 0f, 0f),
    val spread: Float = 1f,
    val velocity: Vec3 = Vec3(0f, 1f, 0f),
    val size: Float = 0.08f,
    val color: ColorRGBA = ColorRGBA(1f, 1f, 1f, 1f),
)

@Serializable
data class SceneNode(
    val id: String,
    val name: String = "",
    val type: NodeType = NodeType.PRIMITIVE,
    val primitive: PrimitiveType? = null,
    val parentId: String? = null,
    val position: Vec3 = Vec3(0f, 0f, 0f),
    val rotation: Vec3 = Vec3(0f, 0f, 0f),
    val scale: Vec3 = Vec3(1f, 1f, 1f),
    val visible: Boolean = true,
    // Timeline in/out points, in composition milliseconds (end is exclusive).
    val startMs: Int = 0,
    val endMs: Int = MAX_DURATION_MS,
    val material: Material = Material(),
    val text: TextSpec? = null,
    val mesh: MeshSpec? = null,
    val path: PathSpec? = null,
    val particles: ParticleSpec? = null,
)

enum class LightType { DIRECTIONAL, POINT, SPOT, AMBIENT }

@Serializable
data class Light(
    val id: String,
    val type: LightType = LightType.DIRECTIONAL,
    val color: ColorRGBA = ColorRGBA(1f, 1f, 1f, 1f),
    val intensity: Float = 1f,
    val position: Vec3 = Vec3(0f, 5f, 0f),
    val direction: Vec3 = Vec3(0f, -1f, 0f),
    val range: Float = 10f,
    val spotAngleDeg: Float = 30f,
    val castShadow: Boolean = false,
)

enum class Easing { LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT, STEP, BEZIER }

@Serializable
data class Keyframe(
    val timeMs: Int,
    val scalar: Float? = null,
    val vector: Vec3? = null,
    val color: ColorRGBA? = null,
    val easing: Easing = Easing.EASE_IN_OUT,
    val bezier: List<Float>? = null,
)

enum class AnimTarget {
    POSITION, ROTATION, SCALE, OPACITY, COLOR, EMISSIVE_INTENSITY,
    CAMERA_POSITION, CAMERA_TARGET, CAMERA_FOV, LIGHT_INTENSITY, PARTICLE_RATE,
}

@Serializable
data class AnimationTrack(
    val id: String,
    val targetId: String,
    val target: AnimTarget,
    val keyframes: List<Keyframe> = emptyList(),
    val loop: Boolean = false,
)

enum class EffectType { FOG, GLOW, VIGNETTE }

@Serializable
data class Effect(
    val id: String,
    val type: EffectType,
    val enabled: Boolean = true,
    val color: ColorRGBA = ColorRGBA(1f, 1f, 1f, 1f),
    val params: Map<String, Float> = emptyMap(),
)

@Serializable
data class SceneDocument(
    val schemaVersion: Int = SCHEMA_VERSION,
    val project: ProjectFormat = ProjectFormat(),
    val camera: Camera = Camera(),
    val environment: Environment = Environment(),
    val nodes: List<SceneNode> = emptyList(),
    val lights: List<Light> = emptyList(),
    val animationTracks: List<AnimationTrack> = emptyList(),
    val effects: List<Effect> = emptyList(),
    val revision: Long = 0L,
) {
    fun bumpRevision(): SceneDocument = copy(revision = revision + 1)
}

object SceneJson {
    val instance: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
        isLenient = false
        allowSpecialFloatingPointValues = false
    }

    fun decode(text: String): SceneDocument = instance.decodeFromString(SceneDocument.serializer(), text)

    fun encode(doc: SceneDocument): String = instance.encodeToString(SceneDocument.serializer(), doc)
}

object SceneSummary {
    fun compact(doc: SceneDocument): String {
        val sb = StringBuilder()
        sb.append("title=").append(doc.project.title)
        sb.append(" size=").append(doc.project.width).append('x').append(doc.project.height)
        sb.append(" fps=").append(doc.project.fps)
        sb.append(" durationMs=").append(doc.project.durationMs)
        sb.append(" revision=").append(doc.revision)
        sb.append(" nodes=").append(doc.nodes.size)
        sb.append(" lights=").append(doc.lights.size)
        sb.append(" tracks=").append(doc.animationTracks.size)
        sb.append(" effects=").append(doc.effects.size)
        return sb.toString()
    }
}
