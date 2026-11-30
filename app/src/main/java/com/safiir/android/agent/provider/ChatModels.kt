package com.safiir.android.agent.provider

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

class ToolCall(val id: String, val name: String, val arguments: String)

data class AssistantTurn(
    val text: String,
    val toolCalls: List<ToolCall>,
    val finishReason: String?,
)

sealed class GatewayResult {
    data class Success(val turn: AssistantTurn) : GatewayResult()
    data class Failure(val error: ErrorClass, val message: String, val httpCode: Int?) : GatewayResult()
    data class NoEligibleKeys(val detail: String) : GatewayResult()
}

sealed class StreamResult {
    data class Success(val text: String, val toolCalls: List<ToolCall>, val finishReason: String?) : StreamResult()
    data class Failure(val httpCode: Int?, val body: String?) : StreamResult()
    object Cancelled : StreamResult()
}

data class ToolFragment(val index: Int, val id: String?, val name: String?, val args: String?)

data class DeltaChunk(val text: String?, val toolFragments: List<ToolFragment>, val finishReason: String?)

object SseParser {

    fun parseChunk(element: kotlinx.serialization.json.JsonElement): DeltaChunk? {
        val obj = element as? JsonObject ?: return null
        val choices = obj["choices"] as? JsonArray ?: return null
        if (choices.isEmpty()) return null
        val choice = choices[0] as? JsonObject ?: return null
        val finish = (choice["finish_reason"] as? JsonPrimitive)?.content
        val delta = (choice["delta"] as? JsonObject) ?: (choice["message"] as? JsonObject)
        if (delta == null) return DeltaChunk(null, emptyList(), finish)
        val text = (delta["content"] as? JsonPrimitive)?.content
        val fragments = mutableListOf<ToolFragment>()
        val toolCalls = delta["tool_calls"] as? JsonArray
        if (toolCalls != null) {
            for (t in toolCalls) {
                val to = t as? JsonObject ?: continue
                val index = (to["index"] as? JsonPrimitive)?.intOrNull ?: 0
                val id = (to["id"] as? JsonPrimitive)?.content
                val fn = to["function"] as? JsonObject
                val name = (fn?.get("name") as? JsonPrimitive)?.content
                val args = (fn?.get("arguments") as? JsonPrimitive)?.content
                fragments += ToolFragment(index, id, name, args)
            }
        }
        return DeltaChunk(text, fragments, finish)
    }
}
