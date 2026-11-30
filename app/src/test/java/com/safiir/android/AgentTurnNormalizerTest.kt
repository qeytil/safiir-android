package com.safiir.android

import com.safiir.android.agent.orchestration.AgentCompletionPolicy
import com.safiir.android.agent.orchestration.AgentTurnNormalizer
import com.safiir.android.agent.provider.AssistantTurn
import com.safiir.android.agent.tools.ToolOutcome
import com.safiir.android.agent.tools.ToolRegistry
import com.safiir.android.graphics.document.SceneDocument
import com.safiir.android.graphics.document.SceneNode
import com.safiir.android.graphics.document.NodeType
import com.safiir.android.graphics.document.PrimitiveType
import com.safiir.android.graphics.document.ParticleSpec
import com.safiir.android.graphics.document.TextAlign
import com.safiir.android.graphics.document.TextWeight
import com.safiir.android.graphics.engine.GlShaders
import com.safiir.android.graphics.engine.MeshBuilder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import com.safiir.android.graphics.document.TextSpec
import com.safiir.android.graphics.animation.SceneEvaluator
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
    fun existingProjectRequiresActualContentChange() {
        val initial = SceneDocument(nodes = listOf(SceneNode(id = "existing", primitive = PrimitiveType.SPHERE)))
        val unchangedRevisionBump = initial.bumpRevision()
        val changedScene = initial.copy(
            revision = initial.revision + 1,
            nodes = listOf(initial.nodes.single().copy(position = initial.nodes.single().position.copy(x = 1f))),
        )
        assertTrue(AgentCompletionPolicy.requiresDocumentChange(initial, initial))
        assertTrue(AgentCompletionPolicy.requiresDocumentChange(initial, unchangedRevisionBump))
        assertFalse(AgentCompletionPolicy.requiresDocumentChange(initial, changedScene))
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
                    text = TextSpec(text = "SAFIIR\nYour story, in motion."),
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
        val revisionOnly = initial.bumpRevision()
        val changed = initial.copy(
            revision = initial.revision + 1,
            nodes = listOf(initial.nodes.single().copy(position = initial.nodes.single().position.copy(x = 1f))),
        )
        assertTrue(AgentCompletionPolicy.qualityIssues("Make it more cinematic", initial, initial).isNotEmpty())
        assertTrue(AgentCompletionPolicy.qualityIssues("Make it more cinematic", initial, revisionOnly).isNotEmpty())
        assertTrue(AgentCompletionPolicy.qualityIssues("Make it more cinematic", initial, changed).isEmpty())
    }

    @Test
    fun textToolAppliesProfessionalTypographyOptions() {
        val args = Json.parseToJsonElement(
            """{"id":"wordmark","type":"TEXT","text":"SAFIIR","sizeSp":144,"textAlign":"CENTER","textWeight":"BOLD","tracking":3.5,"lineHeight":1.0}"""
        ).jsonObject
        val result = ToolRegistry.execute("scene.create_node", args, SceneDocument())
        assertTrue(result is ToolOutcome.Ok)
        val spec = (result as ToolOutcome.Ok).document.nodes.single().text!!
        assertEquals(144f, spec.sizeSp, 0.001f)
        assertEquals(TextAlign.CENTER, spec.align)
        assertEquals(TextWeight.BOLD, spec.weight)
        assertEquals(3.5f, spec.tracking, 0.001f)
        assertEquals(1f, spec.lineHeight, 0.001f)
    }

    @Test
    fun pointLightParametersArePreserved() {
        val args = Json.parseToJsonElement(
            """{"id":"key","type":"POINT","range":18,"spotAngleDeg":42,"position":{"x":2,"y":4,"z":3}}"""
        ).jsonObject
        val result = ToolRegistry.execute("scene.add_light", args, SceneDocument())
        assertTrue(result is ToolOutcome.Ok)
        val light = (result as ToolOutcome.Ok).document.lights.single()
        assertEquals(18f, light.range, 0.001f)
        assertEquals(42f, light.spotAngleDeg, 0.001f)
        assertEquals(2f, light.position.x, 0.001f)
    }

    @Test
    fun particleQualityGateRejectsOvercrowdedDust() {
        val initial = SceneDocument()
        val scene = initial.copy(
            nodes = listOf(
                SceneNode(
                    id = "dust",
                    type = NodeType.PARTICLES,
                    particles = ParticleSpec(count = 420),
                )
            )
        )
        val issues = AgentCompletionPolicy.qualityIssues("Create a cinematic logo", initial, scene)
        assertTrue(issues.any { it.contains("420 particles") })
    }

    @Test
    fun glslSourcesContainRealLineBreaksForRuntimeShaderCompilation() {
        assertTrue(GlShaders.MESH_FS.contains("\nprecision"))
        assertTrue(GlShaders.PARTICLE_FS.contains("\nprecision"))
        assertFalse(GlShaders.MESH_FS.contains("\\nprecision"))
        assertFalse(GlShaders.PARTICLE_FS.contains("\\nprecision"))
    }

    @Test
    fun layerTimelineInAndOutPointsControlVisibility() {
        val initial = SceneDocument(
            project = com.safiir.android.graphics.document.ProjectFormat(durationMs = 5000),
            nodes = listOf(SceneNode(id = "headline", type = NodeType.TEXT, text = TextSpec(text = "AI"), startMs = 1000, endMs = 3000)),
        )
        assertFalse(SceneEvaluator.evaluate(initial, 999).nodes.single().node.visible)
        assertTrue(SceneEvaluator.evaluate(initial, 1000).nodes.single().node.visible)
        assertTrue(SceneEvaluator.evaluate(initial, 2999).nodes.single().node.visible)
        assertFalse(SceneEvaluator.evaluate(initial, 3000).nodes.single().node.visible)
    }

    @Test
    fun agentCanCreateAndUpdateTimedLayers() {
        val createArgs = Json.parseToJsonElement(
            """{"id":"intro","type":"TEXT","text":"AI IS CHANGING","startMs":500,"endMs":2200}"""
        ).jsonObject
        val created = ToolRegistry.execute("scene.create_node", createArgs, SceneDocument())
        assertTrue(created is ToolOutcome.Ok)
        val doc = (created as ToolOutcome.Ok).document
        assertEquals(500, doc.nodes.single().startMs)
        assertEquals(2200, doc.nodes.single().endMs)

        val updateArgs = Json.parseToJsonElement(
            """{"id":"intro","startMs":900,"endMs":2800}"""
        ).jsonObject
        val updated = ToolRegistry.execute("scene.update_node", updateArgs, doc)
        assertTrue(updated is ToolOutcome.Ok)
        val node = (updated as ToolOutcome.Ok).document.nodes.single()
        assertEquals(900, node.startMs)
        assertEquals(2800, node.endMs)
    }

    @Test
    fun invalidLayerTimelineIsRejected() {
        val doc = SceneDocument(
            nodes = listOf(SceneNode(id = "bad", startMs = 2000, endMs = 1000)),
        )
        assertTrue(com.safiir.android.graphics.document.DocumentValidator.validate(doc).any { it.field == "node.bad.timing" })
    }

    @Test
    fun legacySceneJsonLoadsWithDefaultLayerTiming() {
        val legacy = com.safiir.android.graphics.document.SceneJson.decode(
            """{"schemaVersion":1,"nodes":[{"id":"legacy-title","type":"TEXT","text":{"text":"Legacy"}}]}"""
        )
        val node = legacy.nodes.single()
        assertEquals(0, node.startMs)
        assertEquals(com.safiir.android.graphics.document.MAX_DURATION_MS, node.endMs)
    }

    @Test
    fun agentCanCreateRenderableVectorPath() {
        val args = Json.parseToJsonElement(
            """{"id":"route","type":"PATH","points":[[-1,0,0],[-0.5,0.8,0],[0.5,0.8,0],[1,0,0]],"strokeWidth":0.06,"color":{"r":0.2,"g":0.8,"b":1}}"""
        ).jsonObject
        val result = ToolRegistry.execute("scene.create_node", args, SceneDocument())
        assertTrue(result is ToolOutcome.Ok)
        val document = (result as ToolOutcome.Ok).document
        val node = document.nodes.single()
        assertEquals(NodeType.PATH, node.type)
        assertEquals(null, node.primitive)
        assertEquals(4, node.path?.points?.size)
        assertEquals(0.06f, node.path?.strokeWidth ?: 0f, 0.001f)
        assertTrue(AgentCompletionPolicy.qualityIssues("Draw a custom path", SceneDocument(), document).isEmpty())
    }

    @Test
    fun vectorPathTessellationProducesTriangleMesh() {
        val data = MeshBuilder.buildPath(
            listOf(
                com.safiir.android.graphics.document.Vec3(-1f, 0f, 0f),
                com.safiir.android.graphics.document.Vec3(0f, 1f, 0f),
                com.safiir.android.graphics.document.Vec3(1f, 0f, 0f),
            ),
            strokeWidth = 0.1f,
            closed = false,
        )
        assertEquals(36, data.vertices.size)
        assertEquals(12, data.indices.size)
        assertTrue(data.vertices.all { it.isFinite() })
    }

    @Test
    fun malformedVectorPathIsRejected() {
        val args = Json.parseToJsonElement(
            """{"id":"bad-path","type":"PATH","points":[[0,0,0]],"strokeWidth":0.1}"""
        ).jsonObject
        val result = ToolRegistry.execute("scene.create_node", args, SceneDocument())
        assertTrue(result is ToolOutcome.Err)
    }

    @Test
    fun videoBriefRejectsSingleDecorativeObjectAndTitle() {
        val initial = SceneDocument()
        val weak = initial.copy(
            nodes = listOf(
                SceneNode(id = "orb", primitive = PrimitiveType.SPHERE),
                SceneNode(id = "title", type = NodeType.TEXT, text = TextSpec(text = "AI")),
            )
        )
        val issues = AgentCompletionPolicy.qualityIssues("Make an ad video about AI", initial, weak)
        assertTrue(issues.any { it.contains("three distinct readable text beats") })
        assertTrue(issues.any { it.contains("three designed visual layers") })
    }

    @Test
    fun videoBriefAcceptsStaggeredNarrativeTextAndVisualLayers() {
        val initial = SceneDocument()
        val complete = initial.copy(
            nodes = listOf(
                SceneNode(id = "hook", type = NodeType.TEXT, text = TextSpec(text = "AI IS MOVING FAST"), startMs = 0, endMs = 4000),
                SceneNode(id = "point1", type = NodeType.TEXT, text = TextSpec(text = "More capable every month"), startMs = 4000, endMs = 9000),
                SceneNode(id = "close", type = NodeType.TEXT, text = TextSpec(text = "What comes next?"), startMs = 9000, endMs = 15000),
                SceneNode(id = "visual1", primitive = PrimitiveType.BOX, startMs = 0, endMs = 5000),
                SceneNode(id = "visual2", primitive = PrimitiveType.TORUS, startMs = 4000, endMs = 10000),
                SceneNode(id = "visual3", type = NodeType.PATH, path = com.safiir.android.graphics.document.PathSpec(points = listOf(com.safiir.android.graphics.document.Vec3(-1f, 0f, 0f), com.safiir.android.graphics.document.Vec3(1f, 0f, 0f))), startMs = 9000, endMs = 15000),
            )
        )
        assertTrue(AgentCompletionPolicy.qualityIssues("Make an ad video about AI", initial, complete).isEmpty())
    }

}