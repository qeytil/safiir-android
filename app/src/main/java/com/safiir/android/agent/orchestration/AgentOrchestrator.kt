package com.safiir.android.agent.orchestration

import com.safiir.android.agent.prompts.PromptBuilder
import com.safiir.android.agent.provider.AssistantTurn
import com.safiir.android.agent.provider.ErrorClass
import com.safiir.android.agent.provider.GatewayResult
import com.safiir.android.agent.provider.ProviderGateway
import com.safiir.android.agent.provider.ProviderProfile
import com.safiir.android.agent.provider.ToolCall
import com.safiir.android.agent.provider.TransportMode
import com.safiir.android.agent.tools.ToolOutcome
import com.safiir.android.agent.tools.ToolRegistry
import com.safiir.android.agent.tools.ToolSchema
import com.safiir.android.data.ChatMessageRecord
import com.safiir.android.data.ProjectStore
import com.safiir.android.graphics.document.SceneDocument
import com.safiir.android.graphics.document.SceneSummary
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

enum class AgentStatus { IDLE, PLANNING, BUILDING, ANIMATING, REVIEWING, READY, STOPPED, ERROR }

interface AgentSink {
    fun onStatus(status: AgentStatus)
    fun onText(delta: String)
    fun onScene(document: SceneDocument)
    fun onError(message: String)
}

data class AgentResult(
    val document: SceneDocument,
    val messages: List<ChatMessageRecord>,
    val error: String? = null,
    val stopped: Boolean = false,
)

object Guardrails {
    const val MAX_ROUNDS = 24
    const val MAX_TOOL_CALLS = 80
    const val MAX_LOCAL_MS = 180_000L
    const val MAX_HISTORY = 14
    const val MAX_TOOL_RESULT_CHARS = 4000
    const val MAX_NO_PROGRESS_TURNS = 2
}

/** Prevents text-only planning from being mistaken for a completed scene. */
internal object AgentCompletionPolicy {
    fun requiresDocumentChange(initial: SceneDocument, current: SceneDocument): Boolean {
        return if (initial.nodes.isEmpty()) {
            current.nodes.isEmpty()
        } else {
            current.revision == initial.revision
        }
    }
}

/**
 * Converts the fallback JSON action envelope into the same canonical assistant
 * tool-call turn used by native OpenAI-compatible tool calling. This ensures
 * every emitted tool result has a matching assistant tool_call in the history.
 */
internal object AgentTurnNormalizer {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun normalize(turn: AssistantTurn): AssistantTurn {
        if (turn.toolCalls.isNotEmpty()) return turn
        val start = turn.text.indexOf('{')
        val end = turn.text.lastIndexOf('}')
        if (start < 0 || end <= start) return turn
        val obj = try {
            json.parseToJsonElement(turn.text.substring(start, end + 1)).jsonObject
        } catch (_: Throwable) {
            return turn
        }
        val actions = obj["actions"] as? JsonArray ?: return turn
        val calls = ArrayList<ToolCall>()
        for ((index, element) in actions.withIndex()) {
            val action = element as? JsonObject ?: continue
            val tool = (action["tool"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: continue
            val args = action["arguments"] as? JsonObject ?: JsonObject(emptyMap())
            calls += ToolCall("json_$index", tool, args.toString())
        }
        val message = (obj["message"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: ""
        if (actions.isNotEmpty() && calls.isEmpty()) return turn
        return AssistantTurn(message, calls, turn.finishReason)
    }
}

class AgentOrchestrator(
    private val gateway: ProviderGateway,
    private val projectStore: ProjectStore,
) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun run(
        profile: ProviderProfile,
        history: List<ChatMessageRecord>,
        userPrompt: String,
        initialDocument: SceneDocument,
        sink: AgentSink,
    ): AgentResult {
        var document = initialDocument
        val transcript = history.toMutableList()
        transcript += ChatMessageRecord("user", userPrompt, System.currentTimeMillis())
        val messages = ArrayList<JsonObject>()
        val jsonMode = profile.transport == TransportMode.JSON
        messages += systemMessage(PromptBuilder.systemPrompt(jsonMode, SceneSummary.compact(document)))
        for (record in history.takeLast(Guardrails.MAX_HISTORY)) {
            if (record.role == "user" || record.role == "assistant") messages += textMessage(record.role, record.content)
        }
        messages += textMessage("user", userPrompt)

        sink.onStatus(AgentStatus.PLANNING)
        val orchestrationStart = System.currentTimeMillis()
        var providerMs = 0L
        var toolCallsUsed = 0
        var round = 0
        var noProgressTurns = 0
        var repairedJson = false
        while (round < Guardrails.MAX_ROUNDS) {
            round++
            val nativeBody = buildJsonObject {
                put("model", profile.modelId)
                put("stream", true)
                putJsonArray("messages") { messages.forEach { add(it) } }
                put("tools", ToolSchema.nativeToolsJson())
            }.toString()
            val jsonBody = buildJsonObject {
                put("model", profile.modelId)
                put("stream", true)
                putJsonArray("messages") { messages.forEach { add(it) } }
            }.toString()

            val callStart = System.currentTimeMillis()
            // Defer visible text until the tool-call envelope is known. Planning
            // narration must not be displayed as a fake result while the canvas is blank.
            val result = gateway.stream(profile, nativeBody, jsonBody) { /* buffered by provider */ }
            providerMs += System.currentTimeMillis() - callStart
            when (result) {
                is GatewayResult.NoEligibleKeys -> {
                    sink.onError(result.detail)
                    return finish(document, transcript, result.detail)
                }
                is GatewayResult.Failure -> {
                    val msg = friendly(result.error, result.message)
                    sink.onError(msg)
                    return finish(document, transcript, msg)
                }
                is GatewayResult.Success -> {
                    val turn = AgentTurnNormalizer.normalize(result.turn)
                    val pending = turn.toolCalls
                    if (pending.isEmpty()) {
                        if (AgentCompletionPolicy.requiresDocumentChange(initialDocument, document)) {
                            if (noProgressTurns < Guardrails.MAX_NO_PROGRESS_TURNS) {
                                noProgressTurns++
                                messages += textMessage("assistant", turn.text)
                                messages += textMessage(
                                    "user",
                                    "The scene is still not built or changed. Your previous response was only planning or narration, not a completed result. Do not explain another plan. Use the available tools now to create visible scene content or apply the requested edits, then verify with scene.get_state. Continue with tool calls rather than ending this turn."
                                )
                                continue
                            }
                            val msg = "The model returned a plan but did not build or change the scene. No project changes were made. Try again or check that your selected model supports tool calling."
                            sink.onError(msg)
                            sink.onStatus(AgentStatus.ERROR)
                            return finish(document, transcript, msg)
                        }
                        val finalText = turn.text.trim().ifBlank { "Scene updated." }
                        sink.onText(finalText)
                        transcript += ChatMessageRecord("assistant", finalText, System.currentTimeMillis())
                        sink.onStatus(AgentStatus.READY)
                        return finish(document, transcript, null)
                    }
                    sink.onStatus(if (toolCallsUsed == 0) AgentStatus.BUILDING else AgentStatus.ANIMATING)
                    messages += assistantMessage(turn)
                    var batchError = false
                    var invalidArgs = false
                    for (call in pending) {
                        if (toolCallsUsed >= Guardrails.MAX_TOOL_CALLS) {
                            batchError = true
                            break
                        }
                        toolCallsUsed++
                        val args = parseArgs(call.arguments)
                        if (args == null) {
                            invalidArgs = true
                            messages += toolResult(call.id, buildJsonObject { put("error", "invalid JSON arguments") }.toString())
                            continue
                        }
                        when (val outcome = ToolRegistry.execute(call.name, args, document)) {
                            is ToolOutcome.Ok -> {
                                document = outcome.document
                                sink.onScene(document)
                                messages += toolResult(call.id, outcome.payload.toString())
                            }
                            is ToolOutcome.Err -> {
                                messages += toolResult(call.id, buildJsonObject { put("error", outcome.message) }.toString())
                            }
                        }
                    }
                    if (invalidArgs && !repairedJson) {
                        repairedJson = true
                        messages += textMessage("user", "Some tool arguments were not valid JSON. Re-issue only those tool calls with valid JSON arguments.")
                    }
                    if (batchError) {
                        val msg = "Tool call safety limit reached. The latest scene changes have been saved; send 'continue' to resume."
                        sink.onError(msg)
                        sink.onStatus(AgentStatus.ERROR)
                        return finish(document, transcript, msg)
                    }
                    projectStore.saveCheckpoint(document)
                }
            }
            val localMs = (System.currentTimeMillis() - orchestrationStart) - providerMs
            if (localMs > Guardrails.MAX_LOCAL_MS) {
                val msg = "Local execution time limit reached. Your latest scene changes are saved; send 'continue' to resume."
                sink.onError(msg)
                sink.onStatus(AgentStatus.ERROR)
                return finish(document, transcript, msg)
            }
        }
        val msg = "Agent reached its " + Guardrails.MAX_ROUNDS + "-round safety limit before finishing. Your latest scene changes are saved; send 'continue' to resume."
        sink.onError(msg)
        sink.onStatus(AgentStatus.ERROR)
        return finish(document, transcript, msg)
    }

    private fun finish(document: SceneDocument, transcript: List<ChatMessageRecord>, error: String?): AgentResult {
        return AgentResult(document, transcript.toList(), error, false)
    }

    private fun friendly(error: ErrorClass, message: String): String = when (error) {
        ErrorClass.INVALID_KEY -> "API key was rejected. Open Provider Settings to fix the key."
        ErrorClass.QUOTA_EXHAUSTED -> "All keys are out of quota. Open Provider Settings to add a key."
        ErrorClass.RATE_LIMITED -> "Rate limited and no alternate key is available. Try again shortly."
        ErrorClass.FORBIDDEN -> "Provider denied access. Check the account/model. " + message.take(180)
        ErrorClass.CONFIG_ERROR -> "Provider configuration error: " + message.take(240)
        ErrorClass.NOT_FOUND -> "Model or endpoint not found. Check the model ID and Base URL."
        ErrorClass.NETWORK -> "Network error. Check your connection and retry."
        ErrorClass.TOOLS_UNSUPPORTED -> "This model rejected tool calling even in JSON mode."
        else -> message.take(300)
    }

    private fun parseArgs(raw: String): JsonObject? = try {
        json.parseToJsonElement(raw).jsonObject
    } catch (_: Throwable) {
        null
    }

    private fun systemMessage(content: String): JsonObject = buildJsonObject {
        put("role", "system")
        put("content", content)
    }

    private fun textMessage(role: String, content: String): JsonObject = buildJsonObject {
        put("role", role)
        put("content", content)
    }

    private fun assistantMessage(turn: AssistantTurn): JsonObject = buildJsonObject {
        put("role", "assistant")
        put("content", turn.text)
        putJsonArray("tool_calls") {
            for (call in turn.toolCalls) addJsonObject {
                put("id", call.id)
                put("type", "function")
                putJsonObject("function") {
                    put("name", call.name)
                    put("arguments", call.arguments)
                }
            }
        }
    }

    private fun toolResult(id: String, content: String): JsonObject = buildJsonObject {
        put("role", "tool")
        put("tool_call_id", id)
        put("content", content.take(Guardrails.MAX_TOOL_RESULT_CHARS))
    }
}
