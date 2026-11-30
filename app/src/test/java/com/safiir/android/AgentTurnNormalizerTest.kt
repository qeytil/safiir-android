package com.safiir.android

import com.safiir.android.agent.orchestration.AgentTurnNormalizer
import com.safiir.android.agent.provider.AssistantTurn
import org.junit.Assert.assertEquals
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
    fun ordinaryAssistantTextIsUnchanged() {
        val turn = AssistantTurn("The scene is ready.", emptyList(), "stop")
        val normalized = AgentTurnNormalizer.normalize(turn)
        assertEquals(turn.text, normalized.text)
        assertTrue(normalized.toolCalls.isEmpty())
    }
}
