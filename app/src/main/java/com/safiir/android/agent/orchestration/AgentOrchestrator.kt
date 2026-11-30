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
    const val MAX_ROUNDS = 12
    const val MAX_TOOL_CALLS = 40
    const val MAX_LOCAL_MS = 60_000L
    const val MAX_HISTORY = 14
    const val MAX_TOOL_RESULT_CHARS = 4000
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
        var repairedJson = false
        var finalText = ""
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
            val result = gateway.stream(profile, nativeBody, jsonBody) { delta -> sink.onText(delta) }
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
                    val turn = result.turn
                    val pending = toolCalls(turn)
                    if (pending.isEmpty()) {
                        finalText = turn.text.trim()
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
                        sink.onError("Tool call limit reached")
                        return finish(document, transcript, "Tool call limit reached")
                    }
                    projectStore.saveCheckpoint(document)
                }
            }
            val localMs = (System.currentTimeMillis() - orchestrationStart) - providerMs
            if (localMs > Guardrails.MAX_LOCAL_MS) {
                val msg = "Agent time limit reached. Send another message to continue."
                sink.onError(msg)
                return finish(document, transcript, msg)
            }
        }
        sink.onStatus(AgentStatus.READY)
        return finish(document, transcript, null)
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

    private fun toolCalls(turn: AssistantTurn): List<ToolCall> {
        if (turn.toolCalls.isNotEmpty()) return turn.toolCalls
        val envelope = parseEnvelope(turn.text) ?: return emptyList()
        return envelope.actions
    }

    private data class Envelope(val message: String, val actions: List<ToolCall>)

    private fun parseEnvelope(text: String): Envelope? {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val candidate = text.substring(start, end + 1)
        val obj = try { json.parseToJsonElement(candidate).jsonObject } catch (t: Throwable) { return null }
        val actions = obj["actions"] as? JsonArray ?: return null
        val calls = ArrayList<ToolCall>()
        for ((index, element) in actions.withIndex()) {
            val o = element as? JsonObject ?: continue
            val tool = (o["tool"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: continue
            val args = o["arguments"] as? JsonObject ?: JsonObject(emptyMap())
            calls += ToolCall("json_$index", tool, args.toString())
        }
        val message = (obj["message"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: ""
        return Envelope(message, calls)
    }

    private fun parseArgs(raw: String): JsonObject? = try {
        json.parseToJsonElement(raw).jsonObject
    } catch (t: Throwable) {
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
