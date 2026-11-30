package com.safiir.android.agent.tools

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

data class ToolDef(val name: String, val description: String, val parameters: JsonObject)

object ToolSchema {

    private fun str(desc: String) = buildJsonObject { put("type", "string"); put("description", desc) }
    private fun num(desc: String) = buildJsonObject { put("type", "number"); put("description", desc) }
    private fun integer(desc: String) = buildJsonObject { put("type", "integer"); put("description", desc) }
    private fun boolean(desc: String) = buildJsonObject { put("type", "boolean"); put("description", desc) }
    private fun enm(desc: String, vararg values: String) = buildJsonObject {
        put("type", "string")
        put("description", desc)
        putJsonArray("enum") { values.forEach { add(it) } }
    }
    private fun vec(desc: String) = buildJsonObject {
        put("type", "object")
        put("description", desc)
        putJsonObject("properties") {
            put("x", buildJsonObject { put("type", "number") })
            put("y", buildJsonObject { put("type", "number") })
            put("z", buildJsonObject { put("type", "number") })
        }
    }
    private fun color(desc: String) = buildJsonObject {
        put("type", "object")
        put("description", desc)
        putJsonObject("properties") {
            put("r", buildJsonObject { put("type", "number") })
            put("g", buildJsonObject { put("type", "number") })
            put("b", buildJsonObject { put("type", "number") })
            put("a", buildJsonObject { put("type", "number") })
        }
    }
    private fun params(required: List<String> = emptyList(), props: JsonObjectBuilder.() -> Unit): JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") { props() }
        if (required.isNotEmpty()) putJsonArray("required") { required.forEach { add(it) } }
    }

    // GLOW and vignette are not yet implemented in the local render pass; do not advertise tools that would only store invisible effect metadata.
    val all: List<ToolDef> by lazy { listOf(getSummary, setFormat, createNode, updateNode, deleteNode, addLight, setCamera, setEnvironment, addTrack, createParticles, getState, renderPreview, saveCheckpoint) }

    val getSummary = ToolDef(
        "project.get_summary",
        "Return project dimensions, duration, frame rate and a compact scene summary.",
        params { },
    )

    val setFormat = ToolDef(
        "project.set_format",
        "Set output width, height, frame rate and duration within allowed limits.",
        params {
            put("width", integer("Pixels, 16..4096"))
            put("height", integer("Pixels, 16..4096"))
            put("fps", integer("1..60"))
            put("durationMs", integer("500..30000"))
            put("title", str("Project title"))
        },
    )

    val createNode = ToolDef(
        "scene.create_node",
        "Create a primitive, text, line/path or group node. Use effects.create_particles for particles.",
        params(listOf("type")) {
            put("id", str("Stable unique id; omit to auto-generate"))
            put("type", enm("Node kind", "PRIMITIVE", "TEXT", "LINE", "PATH", "GROUP"))
            put("primitive", enm("Mesh for PRIMITIVE", "PLANE", "BOX", "SPHERE", "CYLINDER", "CONE", "TORUS"))
            put("name", str("Label"))
            put("parentId", str("Parent node id"))
            put("position", vec("Local position"))
            put("rotation", vec("Local rotation in degrees"))
            put("scale", vec("Local scale"))
            put("startMs", integer("Timeline in point in milliseconds, inclusive"))
            put("endMs", integer("Timeline out point in milliseconds, exclusive"))
            put("color", color("Base color"))
            put("emissiveIntensity", num("0..10"))
            put("roughness", num("Surface roughness, 0..1"))
            put("metallic", num("Metallic response, 0..1"))
            put("opacity", num("0..1"))
            put("text", str("Text content for TEXT"))
            put("sizeSp", num("Text size in scene units"))
            put("textAlign", enm("Text alignment", "LEFT", "CENTER", "RIGHT"))
            put("textWeight", enm("Typeface weight", "NORMAL", "MEDIUM", "BOLD"))
            put("tracking", num("Letter spacing adjustment"))
            put("lineHeight", num("Line-height multiplier, 0.8..2.0"))
            put("points", buildJsonObject {
                put("type", "array")
                put("description", "Local-space PATH points as [x,y,z] arrays; supply 2..128 points in drawing order")
                putJsonObject("items") { put("type", "array"); putJsonArray("items") { add("number") }; put("minItems", 3); put("maxItems", 3) }
                put("minItems", 2); put("maxItems", 128)
            })
            put("strokeWidth", num("PATH stroke width in local units, 0.001..1"))
            put("closed", boolean("Close the PATH loop"))
        },
    )

    val updateNode = ToolDef(
        "scene.update_node",
        "Update an existing node's transform, color, visibility or text.",
        params(listOf("id")) {
            put("id", str("Node id"))
            put("position", vec("New position"))
            put("rotation", vec("New rotation degrees"))
            put("scale", vec("New scale"))
            put("color", color("New base color"))
            put("emissiveIntensity", num("New emissive intensity"))
            put("roughness", num("Surface roughness, 0..1"))
            put("metallic", num("Metallic response, 0..1"))
            put("opacity", num("0..1"))
            put("visible", boolean("Visibility"))
            put("startMs", integer("Timeline in point in milliseconds, inclusive"))
            put("endMs", integer("Timeline out point in milliseconds, exclusive"))
            put("text", str("New text"))
            put("sizeSp", num("New text size in scene units"))
            put("textAlign", enm("Text alignment", "LEFT", "CENTER", "RIGHT"))
            put("textWeight", enm("Typeface weight", "NORMAL", "MEDIUM", "BOLD"))
            put("tracking", num("Letter spacing adjustment"))
            put("lineHeight", num("Line-height multiplier, 0.8..2.0"))
        },
    )

    val deleteNode = ToolDef(
        "scene.delete_node",
        "Remove a node and its animation tracks.",
        params(listOf("id")) { put("id", str("Node id")) },
    )

    val addLight = ToolDef(
        "scene.add_light",
        "Add or update a directional, point, spot or ambient light.",
        params(listOf("type")) {
            put("id", str("Light id; omit to auto-generate"))
            put("type", enm("Light type", "DIRECTIONAL", "POINT", "SPOT", "AMBIENT"))
            put("color", color("Light color"))
            put("intensity", num("0..100"))
            put("position", vec("Position"))
            put("direction", vec("Direction (x,y,z)"))
            put("range", num("Point/spot light range in scene units"))
            put("spotAngleDeg", num("Spotlight cone angle in degrees"))
        },
    )

    val setCamera = ToolDef(
        "scene.set_camera",
        "Configure the camera projection, position, target and field of view.",
        params {
            put("projection", enm("Projection", "PERSPECTIVE", "ORTHOGRAPHIC"))
            put("position", vec("Camera position"))
            put("target", vec("Look-at target"))
            put("fov", num("Vertical field of view degrees"))
            put("orthoHeight", num("Orthographic height"))
        },
    )

    val setEnvironment = ToolDef(
        "scene.set_environment",
        "Set background color, ambient light and fog.",
        params {
            put("backgroundColor", color("Background color"))
            put("ambientIntensity", num("0..2"))
            put("fogEnabled", boolean("Enable fog"))
            put("fogColor", color("Fog color"))
            put("fogStart", num("Fog start distance"))
            put("fogEnd", num("Fog end distance"))
        },
    )

    val addTrack = ToolDef(
        "animation.add_track",
        "Add a deterministic keyframe track for a node, the camera, or a light.",
        params(listOf("targetId", "target", "keyframes")) {
            put("id", str("Track id; omit to auto-generate"))
            put("targetId", str("Node id, light id, or 'camera'"))
            put("target", enm("Animated property", "POSITION", "ROTATION", "SCALE", "OPACITY", "COLOR", "EMISSIVE_INTENSITY", "CAMERA_POSITION", "CAMERA_TARGET", "CAMERA_FOV", "LIGHT_INTENSITY"))
            put("loop", boolean("Loop the track"))
            put("keyframes", buildJsonObject {
                put("type", "array")
                putJsonObject("items") {
                    put("type", "object")
                    putJsonObject("properties") {
                        put("timeMs", buildJsonObject { put("type", "integer") })
                        put("scalar", buildJsonObject { put("type", "number") })
                        put("vector", vec("Vector value"))
                        put("color", color("Color value"))
                        put("easing", enm("Easing", "LINEAR", "EASE_IN", "EASE_OUT", "EASE_IN_OUT", "STEP", "BEZIER"))
                    }
                    putJsonArray("required") { add("timeMs") }
                }
            })
        },
    )

    val createParticles = ToolDef(
        "effects.create_particles",
        "Create a bounded particle system as a scene node.",
        params {
            put("id", str("Node id; omit to auto-generate"))
            put("parentId", str("Parent node id"))
            put("count", integer("0..2000"))
            put("lifetimeMs", integer("Particle lifetime"))
            put("emitter", vec("Emitter offset"))
            put("velocity", vec("Velocity per second"))
            put("spread", num("Horizontal spread"))
            put("size", num("Point size"))
            put("color", color("Particle color"))
        },
    )

    val setEffect = ToolDef(
        "effects.set_effect",
        "Enable or configure a fog, glow or vignette effect.",
        params(listOf("type")) {
            put("id", str("Effect id; omit to auto-generate"))
            put("type", enm("Effect type", "FOG", "GLOW", "VIGNETTE"))
            put("enabled", boolean("Enabled"))
            put("color", color("Effect color"))
            put("params", buildJsonObject {
                put("type", "object")
                put("description", "Numeric effect parameters")
                put("additionalProperties", buildJsonObject { put("type", "number") })
            })
        },
    )

    val getState = ToolDef(
        "scene.get_state",
        "Return the scene inventory, exact text contents and typography, transforms, materials, camera, lighting, environment and animation-track counts for structural quality checks.",
        params { },
    )

    val renderPreview = ToolDef(
        "scene.render_preview",
        "Request a live preview refresh and return render status.",
        params { },
    )

    val saveCheckpoint = ToolDef(
        "project.save_checkpoint",
        "Save a recoverable project checkpoint.",
        params { },
    )

    fun nativeToolsJson(): JsonArray = buildJsonArray {
        for (d in all) {
            addJsonObject {
                put("type", "function")
                putJsonObject("function") {
                    put("name", d.name)
                    put("description", d.description)
                    put("parameters", d.parameters)
                }
            }
        }
    }

    fun catalogueText(): String = all.joinToString("\n") { d ->
        "- " + d.name + ": " + d.description + " parameters=" + d.parameters.toString()
    }
}
