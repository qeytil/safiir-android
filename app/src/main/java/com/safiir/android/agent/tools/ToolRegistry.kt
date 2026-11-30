package com.safiir.android.agent.tools

import com.safiir.android.graphics.document.AnimTarget
import com.safiir.android.graphics.document.AnimationTrack
import com.safiir.android.graphics.document.ColorRGBA
import com.safiir.android.graphics.document.DocumentValidator
import com.safiir.android.graphics.document.Easing
import com.safiir.android.graphics.document.Effect
import com.safiir.android.graphics.document.EffectType
import com.safiir.android.graphics.document.Environment
import com.safiir.android.graphics.document.Keyframe
import com.safiir.android.graphics.document.Light
import com.safiir.android.graphics.document.LightType
import com.safiir.android.graphics.document.Material
import com.safiir.android.graphics.document.NodeType
import com.safiir.android.graphics.document.ParticleSpec
import com.safiir.android.graphics.document.PathSpec
import com.safiir.android.graphics.document.PrimitiveType
import com.safiir.android.graphics.document.ProjectFormat
import com.safiir.android.graphics.document.Projection
import com.safiir.android.graphics.document.SceneDocument
import com.safiir.android.graphics.document.SceneEditor
import com.safiir.android.graphics.document.SceneNode
import com.safiir.android.graphics.document.SceneSummary
import com.safiir.android.graphics.document.TextAlign
import com.safiir.android.graphics.document.TextSpec
import com.safiir.android.graphics.document.TextWeight
import com.safiir.android.graphics.document.Vec3
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

sealed class ToolOutcome {
    data class Ok(val document: SceneDocument, val payload: JsonObject) : ToolOutcome()
    data class Err(val message: String) : ToolOutcome()
}

object ToolRegistry {

    fun execute(name: String, args: JsonObject, document: SceneDocument): ToolOutcome {
        val editor = SceneEditor(document)
        return try {
            val payload = when (name) {
                "project.get_summary" -> getSummary(editor)
                "project.set_format" -> setFormat(editor, args)
                "scene.create_node" -> createNode(editor, args)
                "scene.update_node" -> updateNode(editor, args)
                "scene.delete_node" -> deleteNode(editor, args)
                "scene.add_light" -> addLight(editor, args)
                "scene.set_camera" -> setCamera(editor, args)
                "scene.set_environment" -> setEnvironment(editor, args)
                "animation.add_track" -> addTrack(editor, args)
                "effects.create_particles" -> createParticles(editor, args)
                "effects.set_effect" -> setEffect(editor, args)
                "scene.get_state" -> getState(editor)
                "scene.render_preview" -> ok("Preview refresh requested")
                "project.save_checkpoint" -> ok("Checkpoint requested")
                else -> return ToolOutcome.Err("Unknown tool: " + name)
            }
            val issues = DocumentValidator.validate(editor.document)
            if (issues.isNotEmpty()) {
                return ToolOutcome.Err("Validation failed: " + issues.joinToString("; ") { it.field + " " + it.message })
            }
            ToolOutcome.Ok(editor.document, payload)
        } catch (t: Throwable) {
            ToolOutcome.Err(t.message ?: "Tool failed")
        }
    }

    private fun ok(message: String): JsonObject = buildJsonObject {
        put("ok", true)
        put("message", message)
    }

    private fun getSummary(editor: SceneEditor): JsonObject {
        val doc = editor.document
        return buildJsonObject {
            put("title", doc.project.title)
            put("width", doc.project.width)
            put("height", doc.project.height)
            put("fps", doc.project.fps)
            put("durationMs", doc.project.durationMs)
            put("revision", doc.revision)
            put("nodeCount", doc.nodes.size)
            put("lightCount", doc.lights.size)
            put("trackCount", doc.animationTracks.size)
            put("summary", SceneSummary.compact(doc))
        }
    }

    private fun setFormat(editor: SceneEditor, args: JsonObject): JsonObject {
        val cur = editor.document.project
        val next = ProjectFormat(
            title = JsonArgs.str(args, "title") ?: cur.title,
            width = JsonArgs.int(args, "width") ?: cur.width,
            height = JsonArgs.int(args, "height") ?: cur.height,
            fps = JsonArgs.int(args, "fps") ?: cur.fps,
            durationMs = JsonArgs.int(args, "durationMs") ?: cur.durationMs,
        )
        editor.setFormat(next)
        return buildJsonObject { put("ok", true); put("revision", editor.document.revision) }
    }

    private fun createNode(editor: SceneEditor, args: JsonObject): JsonObject {
        val id = JsonArgs.str(args, "id") ?: ("node_" + System.nanoTime().toString().takeLast(6))
        if (editor.document.nodes.any { it.id == id }) throw IllegalArgumentException("Node id already exists: " + id)
        val type = enumOr(JsonArgs.str(args, "type"), NodeType.PRIMITIVE)
        val primitive = when (type) {
            NodeType.PRIMITIVE, NodeType.LINE -> enumOr(JsonArgs.str(args, "primitive"), PrimitiveType.BOX)
            NodeType.PATH -> null
            else -> null
        }
        val color = JsonArgs.color(args, "color")
        val text = if (type == NodeType.TEXT) {
            TextSpec(
                text = JsonArgs.str(args, "text") ?: "",
                sizeSp = (JsonArgs.float(args, "sizeSp") ?: 72f).coerceIn(8f, 512f),
                color = color ?: ColorRGBA(1f, 1f, 1f, 1f),
                align = enumOr(JsonArgs.str(args, "textAlign"), TextAlign.CENTER),
                weight = enumOr(JsonArgs.str(args, "textWeight"), TextWeight.NORMAL),
                tracking = (JsonArgs.float(args, "tracking") ?: 0f).coerceIn(-20f, 80f),
                lineHeight = (JsonArgs.float(args, "lineHeight") ?: 1.1f).coerceIn(0.8f, 2f),
            )
        } else {
            null
        }
        val pathSpec = if (type == NodeType.PATH) {
            val points = JsonArgs.arr(args, "points")?.mapNotNull { item ->
                JsonArgs.vecFromArray(item as? kotlinx.serialization.json.JsonArray)
            } ?: emptyList()
            PathSpec(
                points = points,
                strokeWidth = JsonArgs.float(args, "strokeWidth") ?: 0.04f,
                closed = JsonArgs.bool(args, "closed") ?: false,
            )
        } else null
        val node = SceneNode(
            id = id,
            name = JsonArgs.str(args, "name") ?: "",
            type = type,
            primitive = primitive,
            parentId = JsonArgs.str(args, "parentId"),
            position = JsonArgs.vec(args, "position") ?: Vec3(),
            rotation = JsonArgs.vec(args, "rotation") ?: Vec3(),
            scale = JsonArgs.vec(args, "scale") ?: Vec3(1f, 1f, 1f),
            startMs = JsonArgs.int(args, "startMs") ?: 0,
            endMs = JsonArgs.int(args, "endMs") ?: editor.document.project.durationMs,
            material = Material(
                baseColor = color ?: Material().baseColor,
                opacity = (JsonArgs.float(args, "opacity") ?: 1f).coerceIn(0f, 1f),
                emissiveIntensity = JsonArgs.float(args, "emissiveIntensity") ?: 0f,
                roughness = (JsonArgs.float(args, "roughness") ?: 0.6f).coerceIn(0f, 1f),
                metallic = (JsonArgs.float(args, "metallic") ?: 0f).coerceIn(0f, 1f),
            ),
            text = text,
            path = pathSpec,
        )
        editor.upsertNode(node)
        return buildJsonObject { put("ok", true); put("id", id); put("revision", editor.document.revision) }
    }

    private fun updateNode(editor: SceneEditor, args: JsonObject): JsonObject {
        val id = JsonArgs.str(args, "id") ?: throw IllegalArgumentException("id is required")
        val updated = editor.updateNode(id) { n ->
            val newText = if (n.text != null) {
                n.text.copy(
                    text = JsonArgs.str(args, "text") ?: n.text.text,
                    sizeSp = (JsonArgs.float(args, "sizeSp") ?: n.text.sizeSp).coerceIn(8f, 512f),
                    color = JsonArgs.color(args, "color") ?: n.text.color,
                    align = enumOr(JsonArgs.str(args, "textAlign"), n.text.align),
                    weight = enumOr(JsonArgs.str(args, "textWeight"), n.text.weight),
                    tracking = (JsonArgs.float(args, "tracking") ?: n.text.tracking).coerceIn(-20f, 80f),
                    lineHeight = (JsonArgs.float(args, "lineHeight") ?: n.text.lineHeight).coerceIn(0.8f, 2f),
                )
            } else {
                null
            }
            n.copy(
                position = JsonArgs.vec(args, "position") ?: n.position,
                rotation = JsonArgs.vec(args, "rotation") ?: n.rotation,
                scale = JsonArgs.vec(args, "scale") ?: n.scale,
                visible = JsonArgs.bool(args, "visible") ?: n.visible,
                startMs = JsonArgs.int(args, "startMs") ?: n.startMs,
                endMs = JsonArgs.int(args, "endMs") ?: n.endMs,
                material = n.material.copy(
                    baseColor = JsonArgs.color(args, "color") ?: n.material.baseColor,
                    opacity = JsonArgs.float(args, "opacity") ?: n.material.opacity,
                    emissiveIntensity = JsonArgs.float(args, "emissiveIntensity") ?: n.material.emissiveIntensity,
                    roughness = (JsonArgs.float(args, "roughness") ?: n.material.roughness).coerceIn(0f, 1f),
                    metallic = (JsonArgs.float(args, "metallic") ?: n.material.metallic).coerceIn(0f, 1f),
                ),
                text = newText,
            )
        }
        if (!updated) throw IllegalArgumentException("Node not found: " + id)
        return buildJsonObject { put("ok", true); put("id", id); put("revision", editor.document.revision) }
    }

    private fun deleteNode(editor: SceneEditor, args: JsonObject): JsonObject {
        val id = JsonArgs.str(args, "id") ?: throw IllegalArgumentException("id is required")
        if (!editor.deleteNode(id)) throw IllegalArgumentException("Node not found: " + id)
        return buildJsonObject { put("ok", true); put("id", id); put("revision", editor.document.revision) }
    }

    private fun addLight(editor: SceneEditor, args: JsonObject): JsonObject {
        val type = enumOr(JsonArgs.str(args, "type"), LightType.DIRECTIONAL)
        val id = JsonArgs.str(args, "id") ?: ("light_" + type.name.lowercase())
        val light = Light(
            id = id,
            type = type,
            color = JsonArgs.color(args, "color") ?: ColorRGBA(1f, 1f, 1f, 1f),
            intensity = JsonArgs.float(args, "intensity") ?: 1f,
            position = JsonArgs.vec(args, "position") ?: Vec3(0f, 5f, 0f),
            direction = JsonArgs.vec(args, "direction") ?: Vec3(0f, -1f, 0f),
            range = (JsonArgs.float(args, "range") ?: 10f).coerceIn(0.01f, 200f),
            spotAngleDeg = (JsonArgs.float(args, "spotAngleDeg") ?: 30f).coerceIn(1f, 179f),
        )
        editor.upsertLight(light)
        return buildJsonObject { put("ok", true); put("id", id); put("revision", editor.document.revision) }
    }

    private fun setCamera(editor: SceneEditor, args: JsonObject): JsonObject {
        val cur = editor.document.camera
        val camera = cur.copy(
            projection = if (JsonArgs.str(args, "projection") != null) enumOr(JsonArgs.str(args, "projection"), cur.projection) else cur.projection,
            position = JsonArgs.vec(args, "position") ?: cur.position,
            target = JsonArgs.vec(args, "target") ?: cur.target,
            fov = JsonArgs.float(args, "fov") ?: cur.fov,
            orthoHeight = JsonArgs.float(args, "orthoHeight") ?: cur.orthoHeight,
        )
        editor.setCamera(camera)
        return buildJsonObject { put("ok", true); put("revision", editor.document.revision) }
    }

    private fun setEnvironment(editor: SceneEditor, args: JsonObject): JsonObject {
        val cur = editor.document.environment
        val env = Environment(
            backgroundColor = JsonArgs.color(args, "backgroundColor") ?: cur.backgroundColor,
            ambientColor = cur.ambientColor,
            ambientIntensity = JsonArgs.float(args, "ambientIntensity") ?: cur.ambientIntensity,
            fogEnabled = JsonArgs.bool(args, "fogEnabled") ?: cur.fogEnabled,
            fogColor = JsonArgs.color(args, "fogColor") ?: cur.fogColor,
            fogStart = JsonArgs.float(args, "fogStart") ?: cur.fogStart,
            fogEnd = JsonArgs.float(args, "fogEnd") ?: cur.fogEnd,
        )
        editor.setEnvironment(env)
        return buildJsonObject { put("ok", true); put("revision", editor.document.revision) }
    }

    private fun addTrack(editor: SceneEditor, args: JsonObject): JsonObject {
        val targetId = JsonArgs.str(args, "targetId") ?: throw IllegalArgumentException("targetId is required")
        val target = enumOr(JsonArgs.str(args, "target"), AnimTarget.POSITION)
        val array = JsonArgs.arr(args, "keyframes") ?: throw IllegalArgumentException("keyframes is required")
        val keyframes = array.mapNotNull { element ->
            val o = element as? JsonObject ?: return@mapNotNull null
            val time = JsonArgs.int(o, "timeMs") ?: return@mapNotNull null
            Keyframe(
                timeMs = time,
                scalar = JsonArgs.float(o, "scalar"),
                vector = JsonArgs.vec(o, "vector"),
                color = JsonArgs.color(o, "color"),
                easing = enumOr(JsonArgs.str(o, "easing"), Easing.EASE_IN_OUT),
            )
        }
        if (keyframes.isEmpty()) throw IllegalArgumentException("keyframes must not be empty")
        val id = JsonArgs.str(args, "id") ?: ("track_" + targetId + "_" + target.name.lowercase())
        editor.upsertTrack(AnimationTrack(id, targetId, target, keyframes.sortedBy { it.timeMs }, JsonArgs.bool(args, "loop") ?: false))
        return buildJsonObject { put("ok", true); put("id", id); put("revision", editor.document.revision) }
    }

    private fun createParticles(editor: SceneEditor, args: JsonObject): JsonObject {
        val id = JsonArgs.str(args, "id") ?: ("particles_" + System.nanoTime().toString().takeLast(6))
        val color = JsonArgs.color(args, "color") ?: ColorRGBA(1f, 1f, 1f, 1f)
        val spec = ParticleSpec(
            count = JsonArgs.int(args, "count") ?: 200,
            lifetimeMs = JsonArgs.int(args, "lifetimeMs") ?: 3000,
            emitter = JsonArgs.vec(args, "emitter") ?: Vec3(),
            spread = JsonArgs.float(args, "spread") ?: 1f,
            velocity = JsonArgs.vec(args, "velocity") ?: Vec3(0f, 1f, 0f),
            size = JsonArgs.float(args, "size") ?: 0.08f,
            color = color,
        )
        val node = SceneNode(
            id = id,
            type = NodeType.PARTICLES,
            parentId = JsonArgs.str(args, "parentId"),
            particles = spec,
            material = Material(baseColor = color),
        )
        editor.upsertNode(node)
        return buildJsonObject { put("ok", true); put("id", id); put("revision", editor.document.revision) }
    }

    private fun setEffect(editor: SceneEditor, args: JsonObject): JsonObject {
        val type = enumOr(JsonArgs.str(args, "type"), EffectType.FOG)
        val id = JsonArgs.str(args, "id") ?: ("effect_" + type.name.lowercase())
        val paramsObj = JsonArgs.obj(args, "params")
        val params = paramsObj?.mapNotNull { (k, v) ->
            (v as? JsonPrimitive)?.contentOrNull?.toFloatOrNull()?.let { k to it }
        }?.toMap() ?: emptyMap()
        editor.upsertEffect(
            Effect(
                id = id,
                type = type,
                enabled = JsonArgs.bool(args, "enabled") ?: true,
                color = JsonArgs.color(args, "color") ?: ColorRGBA(1f, 1f, 1f, 1f),
                params = params,
            ),
        )
        return buildJsonObject { put("ok", true); put("id", id); put("revision", editor.document.revision) }
    }

    private fun getState(editor: SceneEditor): JsonObject {
        val doc = editor.document
        return buildJsonObject {
            put("revision", doc.revision)
            put("projectTitle", doc.project.title)
            put("width", doc.project.width)
            put("height", doc.project.height)
            put("fps", doc.project.fps)
            put("durationMs", doc.project.durationMs)
            put("nodeCount", doc.nodes.size)
            put("lightCount", doc.lights.size)
            put("trackCount", doc.animationTracks.size)
            put("nodes", buildJsonArray {
                for (n in doc.nodes) addJsonObject {
                    put("id", n.id)
                    put("name", n.name)
                    put("type", n.type.name)
                    put("visible", n.visible)
                    put("startMs", n.startMs)
                    put("endMs", n.endMs)
                    n.primitive?.let { put("primitive", it.name) }
                    put("position", vecJson(n.position))
                    put("rotation", vecJson(n.rotation))
                    put("scale", vecJson(n.scale))
                    put("opacity", n.material.opacity)
                    put("roughness", n.material.roughness)
                    put("metallic", n.material.metallic)
                    put("emissiveIntensity", n.material.emissiveIntensity)
                    n.path?.let { spec ->
                        put("pathPointCount", spec.points.size)
                        put("pathStrokeWidth", spec.strokeWidth)
                        put("pathClosed", spec.closed)
                    }
                    n.text?.let { spec ->
                        put("text", spec.text)
                        put("textSize", spec.sizeSp)
                        put("textAlign", spec.align.name)
                        put("textWeight", spec.weight.name)
                        put("tracking", spec.tracking)
                        put("lineHeight", spec.lineHeight)
                    }
                    n.particles?.let { spec ->
                        put("particleCount", spec.count)
                        put("particleSize", spec.size)
                        put("particleSpread", spec.spread)
                        put("particleVelocity", vecJson(spec.velocity))
                    }
                }
            })
            put("lights", buildJsonArray {
                for (l in doc.lights) addJsonObject {
                    put("id", l.id)
                    put("type", l.type.name)
                    put("color", colorJson(l.color))
                    put("intensity", l.intensity)
                    put("position", vecJson(l.position))
                    put("direction", vecJson(l.direction))
                    put("range", l.range)
                    put("spotAngleDeg", l.spotAngleDeg)
                }
            })
            put("camera", buildJsonObject {
                put("projection", doc.camera.projection.name)
                put("position", vecJson(doc.camera.position))
                put("target", vecJson(doc.camera.target))
                put("fov", doc.camera.fov)
                put("orthoHeight", doc.camera.orthoHeight)
            })
            put("environment", buildJsonObject {
                put("backgroundColor", colorJson(doc.environment.backgroundColor))
                put("ambientIntensity", doc.environment.ambientIntensity)
                put("fogEnabled", doc.environment.fogEnabled)
                put("fogStart", doc.environment.fogStart)
                put("fogEnd", doc.environment.fogEnd)
            })
            put("tracks", buildJsonArray {
                for (track in doc.animationTracks) addJsonObject {
                    put("id", track.id)
                    put("targetId", track.targetId)
                    put("target", track.target.name)
                    put("keyframeCount", track.keyframes.size)
                    put("loop", track.loop)
                }
            })
        }
    }

    private fun colorJson(c: ColorRGBA): JsonObject = buildJsonObject {
        put("r", c.r)
        put("g", c.g)
        put("b", c.b)
        put("a", c.a)
    }

    private fun vecJson(v: Vec3): JsonObject = buildJsonObject {
        put("x", v.x)
        put("y", v.y)
        put("z", v.z)
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T {
        if (name.isNullOrBlank()) return default
        return runCatching { enumValueOf<T>(name.trim().uppercase()) }.getOrDefault(default)
    }
}
