package com.safiir.android

import com.safiir.android.agent.provider.ApiKeyMeta
import com.safiir.android.agent.provider.ErrorClass
import com.safiir.android.agent.provider.KeyRotation
import com.safiir.android.agent.provider.KeyState
import com.safiir.android.agent.provider.ProviderProfile
import com.safiir.android.agent.provider.SseParser
import com.safiir.android.agent.tools.ToolOutcome
import com.safiir.android.agent.tools.ToolRegistry
import com.safiir.android.graphics.animation.SceneEvaluator
import com.safiir.android.graphics.document.AnimTarget
import com.safiir.android.graphics.document.AnimationTrack
import com.safiir.android.graphics.document.Easing
import com.safiir.android.graphics.document.Keyframe
import com.safiir.android.graphics.document.NodeType
import com.safiir.android.graphics.document.PrimitiveType
import com.safiir.android.graphics.document.ProjectFormat
import com.safiir.android.graphics.document.SceneDocument
import com.safiir.android.graphics.document.SceneJson
import com.safiir.android.graphics.document.SceneNode
import com.safiir.android.graphics.document.Vec3
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneEvaluationTest {

    @Test
    fun positionTrackInterpolatesDeterministically() {
        val doc = SceneDocument(
            project = ProjectFormat(durationMs = 10000),
            nodes = listOf(SceneNode(id = "a", type = NodeType.PRIMITIVE, primitive = PrimitiveType.BOX)),
            animationTracks = listOf(
                AnimationTrack(
                    id = "t",
                    targetId = "a",
                    target = AnimTarget.POSITION,
                    keyframes = listOf(
                        Keyframe(timeMs = 0, vector = Vec3(0f, 0f, 0f), easing = Easing.LINEAR),
                        Keyframe(timeMs = 10000, vector = Vec3(10f, 0f, 0f), easing = Easing.LINEAR),
                    ),
                ),
            ),
        )
        val first = SceneEvaluator.evaluate(doc, 5000).nodes.first()
        val second = SceneEvaluator.evaluate(doc, 5000).nodes.first()
        assertEquals(5f, first.position.x, 0.01f)
        assertEquals(first.position.x, second.position.x, 0.0001f)
    }

    @Test
    fun sceneJsonRoundTrips() {
        val doc = SceneDocument(nodes = listOf(SceneNode(id = "n1", primitive = PrimitiveType.SPHERE)))
        val encoded = SceneJson.encode(doc)
        val decoded = SceneJson.decode(encoded)
        assertEquals(1, decoded.nodes.size)
        assertEquals("n1", decoded.nodes.first().id)
    }
}

class KeyRotationTest {

    @Test
    fun quota429ClassifiedAsQuota() {
        assertEquals(ErrorClass.QUOTA_EXHAUSTED, KeyRotation.classify(429, "{\"error\":{\"code\":\"insufficient_quota\"}}"))
    }

    @Test
    fun plain429ClassifiedAsRateLimit() {
        assertEquals(ErrorClass.RATE_LIMITED, KeyRotation.classify(429, "slow down"))
    }

    @Test
    fun invalidKeyClassified() {
        assertEquals(ErrorClass.INVALID_KEY, KeyRotation.classify(401, "unauthorized"))
    }

    @Test
    fun eligibleSkipsDisabledAndOrdersByPriority() {
        val profile = ProviderProfile(
            id = "p",
            name = "p",
            baseUrl = "https://example.com/v1",
            modelId = "m",
            keys = listOf(
                ApiKeyMeta(id = "b", label = "b", priority = 2),
                ApiKeyMeta(id = "a", label = "a", priority = 1, state = KeyState.DISABLED),
                ApiKeyMeta(id = "c", label = "c", priority = 0),
            ),
        )
        val ids = KeyRotation.eligible(profile, 0L).map { it.id }
        assertEquals(listOf("c", "b"), ids)
    }
}

class ToolRegistryTest {

    @Test
    fun createsNode() {
        val outcome = ToolRegistry.execute(
            "scene.create_node",
            buildJsonObject { put("type", "BOX"); put("id", "box1") },
            SceneDocument(),
        )
        assertTrue(outcome is ToolOutcome.Ok)
        val ok = outcome as ToolOutcome.Ok
        assertEquals(1, ok.document.nodes.size)
    }

    @Test
    fun rejectsUnknownTool() {
        val outcome = ToolRegistry.execute("scene.destroy_everything", JsonObject(emptyMap()), SceneDocument())
        assertTrue(outcome is ToolOutcome.Err)
    }

    @Test
    fun rejectsOutOfRangeFormat() {
        val outcome = ToolRegistry.execute("project.set_format", buildJsonObject { put("fps", 999) }, SceneDocument())
        assertTrue(outcome is ToolOutcome.Err)
    }
}

class SseParserTest {

    @Test
    fun parsesToolCallFragments() {
        val element = Json.parseToJsonElement(
            "{\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"call_1\",\"function\":{\"name\":\"scene.create_node\",\"arguments\":\"{\\\"type\\\"\"}}]}}]}",
        )
        val chunk = SseParser.parseChunk(element)
        assertNotNull(chunk)
        assertEquals(1, chunk!!.toolFragments.size)
        assertEquals("scene.create_node", chunk.toolFragments[0].name)
    }
}
