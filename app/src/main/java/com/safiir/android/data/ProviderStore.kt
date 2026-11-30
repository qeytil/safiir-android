package com.safiir.android.data

import android.content.Context
import com.safiir.android.agent.provider.ProviderProfile
import com.safiir.android.agent.provider.ProviderState
import com.safiir.android.security.SecretRepository
import kotlinx.serialization.json.Json
import java.io.File

class ProviderStore(context: Context, private val secrets: SecretRepository) {

    private val dir = File(context.filesDir, "providers").apply { if (!exists()) mkdirs() }
    private val file = File(dir, "providers.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
    private val lock = Any()

    fun load(): ProviderState = synchronized(lock) {
        if (!file.exists()) return ProviderState()
        try {
            json.decodeFromString(ProviderState.serializer(), file.readText())
        } catch (t: Throwable) {
            ProviderState()
        }
    }

    fun save(state: ProviderState) = synchronized(lock) {
        val tmp = File(dir, "providers.json.tmp")
        tmp.writeText(json.encodeToString(ProviderState.serializer(), state))
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
    }

    fun setSecret(keyId: String, plaintext: String): Boolean = secrets.save(keyId, plaintext)

    fun getSecret(keyId: String): String? = secrets.load(keyId)

    fun deleteSecret(keyId: String) = secrets.delete(keyId)

    fun hasSecret(keyId: String): Boolean = secrets.has(keyId)

    fun activeProfile(): ProviderProfile? {
        val state = load()
        val id = state.activeProviderId ?: return null
        return state.profiles.firstOrNull { it.id == id && it.enabled }
    }
}
