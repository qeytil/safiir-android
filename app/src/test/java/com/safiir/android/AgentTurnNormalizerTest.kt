package com.safiir.android

import com.safiir.android.agent.orchestration.AgentCompletionPolicy
import com.safiir.android.agent.orchestration.AgentTurnNormalizer
import com.safiir.android.agent.provider.AssistantTurn
import com.safiir.android.graphics.document.SceneDocument
import com.safiir.android.graphics.document.SceneNode
import com.safiir.android.graphics.document.NodeType
import com.safiir.android.graphics.document.PrimitiveType
import com.safiir.android.graphics.document.TextSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentTurnNormalizerTest {

    @Test
    fun jsonEnvelopeBecomesCanonicalToolCalls() {
        val turn = AssistantTurn(
            text = """{"message":"Building the scene","actions":[{"tool":"scene.create_node","arguments":{"id":"box1","type":"BOX"}},{"tool":"scene.set_camera","arguments":{"position":[0,0,5]}}]}""",
            toolCalls = emptyList(),
            finishReason = "stop",
        )

        val normalized = AgentTurnNormalizer.normalize(turn)

        assertEquals("Building the scene", normalized.text)
        assertEquals(2, normalized.toolCalls.size)
        assertEquals("json_0", normalized.toolCalls[0].id)
        assertEquals("scene.create_node", normalized.toolCalls[0].name)
        assertTrue(normalized.toolCalls[0].arguments.contains("\"id\":\"box1\""))
        assertEquals("scene.set_camera", normalized.toolCalls[1].name)
        assertEquals("stop", normalized.finishReason)
    }

    @Test
    fun emptyJsonActionEnvelopeReturnsOnlyItsMessage() {
        val turn = AssistantTurn(
            text = """{"message":"Scene updated successfully.","actions":[],"done":true}""",
            toolCalls = emptyList(),
            finishReason = "stop",
        )

        val normalized = AgentTurnNormalizer.normalize(turn)

        assertEquals("Scene updated successfully.", normalized.text)
        assertTrue(normalized.toolCalls.isEmpty())
    }

    @Test
    fun ordinaryAssistantTextIsUnchanged() {
        val turn = AssistantTurn("The scene is ready.", emptyList(), "stop")
        val normalized = AgentTurnNormalizer.normalize(turn)
        assertEquals(turn.text, normalized.text)
        assertTrue(normalized.toolCalls.isEmpty())
    }

    @Test
    fun blankProjectRequiresVisibleNodesEvenAfterFormatChange() {
        val initial = SceneDocument()
        val formatOnly = initial.copy(revision = 1L)
        val visibleScene = formatOnly.copy(nodes = listOf(SceneNode(id = "title", primitive = PrimitiveType.SPHERE)))

        assertTrue(AgentCompletionPolicy.requiresDocumentChange(initial, initial))
        assertTrue(AgentCompletionPolicy.requiresDocumentChange(initial, formatOnly))
        assertFalse(AgentCompletionPolicy.requiresDocumentChange(initial, visibleScene))
    }

    @Test
    fun existingProjectRequiresRevisionChange() {
        val initial = SceneDocument(nodes = listOf(SceneNode(id = "existing", primitive = PrimitiveType.SPHERE)))
        assertTrue(AgentCompletionPolicy.requiresDocumentChange(initial, initial))
        assertFalse(AgentCompletionPolicy.requiresDocumentChange(initial, initial.bumpRevision()))
    }
    @Test
    fun logoBriefRequiresVisibleTypographyAndExactQuotedCopy() {
        val initial = SceneDocument()
        val noTextScene = initial.copy(nodes = listOf(SceneNode(id = "orb", primitive = PrimitiveType.SPHERE)))
        val missing = AgentCompletionPolicy.qualityIssues(
            """Create a logo with the tagline "Your story, in motion.".""",
            initial,
            noTextScene,
        )
        assertTrue(missing.any { it.contains("no visible text node") })
        assertTrue(missing.any { it.contains("Your story, in motion.") })

        val textScene = initial.copy(
            nodes = listOf(
                SceneNode(
                    id = "wordmark",
                    type = NodeType.TEXT,
                    text = TextSpec(text = "SAFIIR\\nYour story, in motion."),
                )
            )
        )
        assertTrue(AgentCompletionPolicy.qualityIssues(
            """Create a logo with the tagline "Your story, in motion.".""",
            initial,
            textScene,
        ).isEmpty())
    }

    @Test
    fun existingProjectMustActuallyChange() {
        val initial = SceneDocument(nodes = listOf(SceneNode(id = "existing", primitive = PrimitiveType.SPHERE)))
        assertTrue(AgentCompletionPolicy.qualityIssues("Make it more cinematic", initial, initial).isNotEmpty())
        assertTrue(AgentCompletionPolicy.qualityIssues("Make it more cinematic", initial, initial.bumpRevision()).isEmpty())
    }

}
