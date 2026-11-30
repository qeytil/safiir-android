package com.safiir.android.agent.provider

import kotlinx.serialization.Serializable

@Serializable
data class ApiKeyMeta(
    val id: String,
    val label: String = "Key",
    val priority: Int = 0,
    val state: KeyState = KeyState.AVAILABLE,
    val retryAfterEpochMs: Long = 0L,
    val lastUsedEpochMs: Long = 0L,
    val lastErrorCategory: String? = null,
)

enum class KeyState { AVAILABLE, RATE_LIMITED, QUOTA_EXHAUSTED, INVALID, DISABLED }

enum class TransportMode { AUTO, NATIVE, JSON }

@Serializable
data class ProviderProfile(
    val id: String,
    val name: String,
    val baseUrl: String,
    val modelId: String,
    val chatCompletionsPath: String = "/chat/completions",
    val imageInputEnabled: Boolean = false,
    val enabled: Boolean = true,
    val transport: TransportMode = TransportMode.AUTO,
    val keys: List<ApiKeyMeta> = emptyList(),
)

@Serializable
data class ProviderState(
    val activeProviderId: String? = null,
    val profiles: List<ProviderProfile> = emptyList(),
)

object ProviderValidation {

    fun normalizeBaseUrl(input: String): String = input.trim().trimEnd('/')

    fun validate(baseUrl: String, modelId: String, name: String): List<String> {
        val problems = mutableListOf<String>()
        if (name.isBlank()) problems += "Provider name is required"
        if (modelId.isBlank()) problems += "Model ID is required"
        val url = normalizeBaseUrl(baseUrl)
        if (url.isBlank()) {
            problems += "Base URL is required"
        } else if (!url.startsWith("https://")) {
            problems += "Base URL must start with https://"
        } else if (url.contains("/chat/completions")) {
            problems += "Base URL is the API root (e.g. https://api.example.com/v1), not the /chat/completions path"
        }
        return problems
    }

    fun completionUrl(profile: ProviderProfile): String {
        val base = normalizeBaseUrl(profile.baseUrl)
        val path = profile.chatCompletionsPath.trim().let { if (it.startsWith("/")) it else "/$it" }
        return base + path
    }
}
