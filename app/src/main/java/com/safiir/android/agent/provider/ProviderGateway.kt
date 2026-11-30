package com.safiir.android.agent.provider

import com.safiir.android.data.ProviderStore

class ProviderGateway(private val store: ProviderStore, private val client: ChatClient) {

    suspend fun stream(
        profile: ProviderProfile,
        nativeBody: String,
        jsonBody: String,
        onText: (String) -> Unit,
    ): GatewayResult {
        val keys = KeyRotation.eligible(profile, System.currentTimeMillis())
        if (keys.isEmpty()) {
            return GatewayResult.NoEligibleKeys("No available API keys for " + profile.name)
        }
        var lastFailure: GatewayResult.Failure? = null
        for (key in keys) {
            val secret = store.getSecret(key.id)
            if (secret.isNullOrBlank()) continue
            val url = ProviderValidation.completionUrl(profile)
            var jsonMode = profile.transport == TransportMode.JSON
            var body = if (jsonMode) jsonBody else nativeBody
            var serverRetries = 0
            var result = client.streamChat(url, secret, body, onText)
            var classified = classify(result)

            if (classified.first == ErrorClass.TOOLS_UNSUPPORTED && profile.transport == TransportMode.AUTO && !jsonMode) {
                setTransport(profile.id, TransportMode.JSON)
                jsonMode = true
                body = jsonBody
                result = client.streamChat(url, secret, body, onText)
                classified = classify(result)
            }

            while (classified.first == ErrorClass.SERVER && serverRetries < 1) {
                serverRetries++
                result = client.streamChat(url, secret, body, onText)
                classified = classify(result)
            }

            when (result) {
                is StreamResult.Success -> {
                    markKey(profile.id, key.id, KeyState.AVAILABLE)
                    return GatewayResult.Success(AssistantTurn(result.text, result.toolCalls, result.finishReason))
                }
                is StreamResult.Cancelled -> return GatewayResult.Failure(ErrorClass.UNKNOWN, "Cancelled", null)
                is StreamResult.Failure -> {
                    val cls = classified.first
                    val msg = classified.second
                    when (cls) {
                        ErrorClass.TOOLS_UNSUPPORTED -> return GatewayResult.Failure(cls, msg, result.httpCode)
                        ErrorClass.INVALID_KEY -> {
                            markKey(profile.id, key.id, KeyState.INVALID)
                            lastFailure = GatewayResult.Failure(cls, msg, result.httpCode)
                        }
                        ErrorClass.QUOTA_EXHAUSTED -> {
                            markKey(profile.id, key.id, KeyState.QUOTA_EXHAUSTED)
                            lastFailure = GatewayResult.Failure(cls, msg, result.httpCode)
                        }
                        ErrorClass.RATE_LIMITED -> {
                            markKey(profile.id, key.id, KeyState.RATE_LIMITED, result.retryAfterMs ?: 30_000L)
                            lastFailure = GatewayResult.Failure(cls, msg, result.httpCode)
                        }
                        ErrorClass.FORBIDDEN -> {
                            lastFailure = GatewayResult.Failure(cls, msg, result.httpCode)
                        }
                        ErrorClass.NETWORK -> {
                            lastFailure = GatewayResult.Failure(cls, msg, result.httpCode)
                        }
                        else -> return GatewayResult.Failure(cls, msg, result.httpCode)
                    }
                }
            }
        }
        return lastFailure ?: GatewayResult.NoEligibleKeys("All keys exhausted or invalid")
    }

    suspend fun test(profile: ProviderProfile, keyId: String): Pair<Int, String> {
        val secret = store.getSecret(keyId) ?: return -1 to "No stored secret"
        val pair = client.ping(ProviderValidation.completionUrl(profile), secret, profile.modelId)
        if (pair.first in 200..299) {
            markKey(profile.id, keyId, KeyState.AVAILABLE)
        } else if (pair.first == 401) {
            markKey(profile.id, keyId, KeyState.INVALID)
        }
        return pair
    }

    private fun classify(result: StreamResult): Pair<ErrorClass, String> = when (result) {
        is StreamResult.Success -> ErrorClass.UNKNOWN to ""
        is StreamResult.Cancelled -> ErrorClass.UNKNOWN to "Cancelled"
        is StreamResult.Failure -> {
            val code = result.httpCode
            if (code == null) {
                ErrorClass.NETWORK to (result.body ?: "Network error")
            } else {
                KeyRotation.classify(code, result.body) to (result.body ?: "HTTP " + code)
            }
        }
    }

    private fun markKey(profileId: String, keyId: String, state: KeyState, retryAfterMs: Long = 0L) {
        val st = store.load()
        val now = System.currentTimeMillis()
        val profiles = st.profiles.map { p ->
            if (p.id != profileId) p else p.copy(
                keys = p.keys.map { k ->
                    if (k.id != keyId) k else k.copy(
                        state = state,
                        lastUsedEpochMs = now,
                        retryAfterEpochMs = if (retryAfterMs > 0) now + retryAfterMs else k.retryAfterEpochMs,
                        lastErrorCategory = if (state == KeyState.AVAILABLE) null else state.name,
                    )
                },
            )
        }
        store.save(st.copy(profiles = profiles))
    }

    private fun setTransport(profileId: String, mode: TransportMode) {
        val st = store.load()
        val profiles = st.profiles.map { p -> if (p.id == profileId) p.copy(transport = mode) else p }
        store.save(st.copy(profiles = profiles))
    }
}
