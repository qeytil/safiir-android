package com.safiir.android.agent.provider

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

class ChatClient(private val client: OkHttpClient) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun streamChat(
        url: String,
        apiKey: String,
        bodyJson: String,
        onText: (String) -> Unit,
    ): StreamResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .post(bodyJson.toRequestBody("application/json".toMediaType()))
            .build()
        val call = client.newCall(request)
        val handle = coroutineContext[Job]?.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext StreamResult.Failure(
                        response.code,
                        response.body?.string(),
                        parseRetryAfter(response.header("Retry-After")),
                    )
                }
                val source = response.body?.source() ?: return@withContext StreamResult.Failure(response.code, "empty body")
                val text = StringBuilder()
                val toolCalls = sortedMapOf<Int, MutableToolCall>()
                var finish: String? = null
                while (true) {
                    if (!isActive) {
                        call.cancel()
                        return@withContext StreamResult.Cancelled
                    }
                    val line = source.readUtf8Line() ?: break
                    if (line.isEmpty() || !line.startsWith("data:")) continue
                    val data = line.removePrefix("data:").trim()
                    if (data == "[DONE]") break
                    val element = try {
                        json.parseToJsonElement(data)
                    } catch (t: Throwable) {
                        continue
                    }
                    val chunk = SseParser.parseChunk(element)
                    if (chunk != null) {
                        chunk.text?.let { if (it.isNotEmpty()) { text.append(it); onText(it) } }
                        for (f in chunk.toolFragments) {
                            val acc = toolCalls.getOrPut(f.index) { MutableToolCall() }
                            f.id?.let { acc.id = it }
                            f.name?.let { acc.name = it }
                            f.args?.let { acc.args.append(it) }
                        }
                        chunk.finishReason?.let { finish = it }
                    }
                }
                handle?.dispose()
                val calls = toolCalls.toSortedMap().map { (i, a) ->
                    ToolCall(a.id.ifBlank { "call_$i" }, a.name, a.args.toString())
                }.filter { it.name.isNotBlank() }
                StreamResult.Success(text.toString(), calls, finish)
            }
        } catch (e: IOException) {
            if (!isActive) StreamResult.Cancelled else StreamResult.Failure(null, e.message)
        }
    }

    suspend fun ping(url: String, apiKey: String, model: String): Pair<Int, String> = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("model", model)
            put("stream", false)
            put("max_tokens", 1)
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "user")
                    put("content", "ping")
                }
            }
        }.toString()
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        try {
            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty().take(400)
                response.code to text
            }
        } catch (e: IOException) {
            -1 to (e.message ?: "network error")
        }
    }

    private fun parseRetryAfter(value: String?): Long? {
        val raw = value?.trim()
        if (raw.isNullOrEmpty()) return null
        raw.toLongOrNull()?.let { return (it * 1000L).coerceAtLeast(0L) }
        return try {
            val instant = java.time.Instant.from(java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME.parse(raw))
            (instant.toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(0L)
        } catch (t: Throwable) {
            null
        }
    }
}

private class MutableToolCall {
    var id: String = ""
    var name: String = ""
    val args: StringBuilder = StringBuilder()
}
