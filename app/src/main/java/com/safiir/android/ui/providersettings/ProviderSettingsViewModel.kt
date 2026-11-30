package com.safiir.android.ui.providersettings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safiir.android.agent.provider.ApiKeyMeta
import com.safiir.android.agent.provider.KeyState
import com.safiir.android.agent.provider.ProviderProfile
import com.safiir.android.agent.provider.ProviderState
import com.safiir.android.agent.provider.ProviderValidation
import com.safiir.android.app.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProviderSettingsUiState(
    val profiles: List<ProviderProfile> = emptyList(),
    val activeId: String? = null,
    val selectedId: String? = null,
    val isCreating: Boolean = false,
    val formName: String = "",
    val formBaseUrl: String = "",
    val formModelId: String = "",
    val formPath: String = "/chat/completions",
    val formImageInput: Boolean = false,
    val formEnabled: Boolean = true,
    val validationErrors: List<String> = emptyList(),
    val statusMessage: String? = null,
    val busy: Boolean = false,
    val keyTest: Map<String, String> = emptyMap(),
)

class ProviderSettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(ProviderSettingsUiState())
    val state: StateFlow<ProviderSettingsUiState> = _state.asStateFlow()

    fun reload() {
        val st = container.providers.load()
        val selected = _state.value.selectedId ?: st.activeProviderId ?: st.profiles.firstOrNull()?.id
        applyStore(st, selected)
    }

    private fun applyStore(st: ProviderState, selectedId: String?) {
        val profile = st.profiles.firstOrNull { it.id == selectedId }
        _state.update {
            it.copy(
                profiles = st.profiles,
                activeId = st.activeProviderId,
                selectedId = profile?.id,
                isCreating = false,
                formName = profile?.name ?: "",
                formBaseUrl = profile?.baseUrl ?: "",
                formModelId = profile?.modelId ?: "",
                formPath = profile?.chatCompletionsPath ?: "/chat/completions",
                formImageInput = profile?.imageInputEnabled ?: false,
                formEnabled = profile?.enabled ?: true,
                validationErrors = emptyList(),
            )
        }
    }

    fun selectProfile(id: String) {
        applyStore(container.providers.load(), id)
    }

    fun startNew() {
        _state.update {
            it.copy(
                isCreating = true,
                selectedId = null,
                formName = "",
                formBaseUrl = "",
                formModelId = "",
                formPath = "/chat/completions",
                formImageInput = false,
                formEnabled = true,
                validationErrors = emptyList(),
                statusMessage = null,
            )
        }
    }

    fun setName(v: String) = _state.update { it.copy(formName = v) }
    fun setBaseUrl(v: String) = _state.update { it.copy(formBaseUrl = v) }
    fun setModelId(v: String) = _state.update { it.copy(formModelId = v) }
    fun setPath(v: String) = _state.update { it.copy(formPath = v) }
    fun setImageInput(v: Boolean) = _state.update { it.copy(formImageInput = v) }
    fun setEnabled(v: Boolean) = _state.update { it.copy(formEnabled = v) }

    fun saveForm() {
        val s = _state.value
        val errors = ProviderValidation.validate(s.formBaseUrl, s.formModelId, s.formName)
        if (errors.isNotEmpty()) {
            _state.update { it.copy(validationErrors = errors) }
            return
        }
        val st = container.providers.load()
        if (st.profiles.any { it.id != s.selectedId && it.name.equals(s.formName.trim(), ignoreCase = true) }) {
            _state.update { it.copy(validationErrors = listOf("A provider with that name already exists")) }
            return
        }
        val existing = st.profiles.firstOrNull { it.id == s.selectedId }
        val profile = if (existing != null) {
            existing.copy(
                name = s.formName.trim(),
                baseUrl = ProviderValidation.normalizeBaseUrl(s.formBaseUrl),
                modelId = s.formModelId.trim(),
                chatCompletionsPath = s.formPath.trim().ifBlank { "/chat/completions" },
                imageInputEnabled = s.formImageInput,
                enabled = s.formEnabled,
            )
        } else {
            ProviderProfile(
                id = "prov_" + System.currentTimeMillis(),
                name = s.formName.trim(),
                baseUrl = ProviderValidation.normalizeBaseUrl(s.formBaseUrl),
                modelId = s.formModelId.trim(),
                chatCompletionsPath = s.formPath.trim().ifBlank { "/chat/completions" },
                imageInputEnabled = s.formImageInput,
                enabled = s.formEnabled,
            )
        }
        val profiles = if (existing != null) st.profiles.map { if (it.id == profile.id) profile else it } else st.profiles + profile
        val active = st.activeProviderId ?: profile.id
        container.providers.save(ProviderState(active, profiles))
        applyStore(container.providers.load(), profile.id)
        _state.update { it.copy(statusMessage = "Saved", validationErrors = emptyList()) }
    }

    fun deleteProfile(id: String) {
        val st = container.providers.load()
        val target = st.profiles.firstOrNull { it.id == id } ?: return
        target.keys.forEach { container.providers.deleteSecret(it.id) }
        val profiles = st.profiles.filter { it.id != id }
        val active = if (st.activeProviderId == id) profiles.firstOrNull()?.id else st.activeProviderId
        container.providers.save(ProviderState(active, profiles))
        applyStore(container.providers.load(), active)
        _state.update { it.copy(statusMessage = "Provider deleted") }
    }

    fun setActive(id: String) {
        val st = container.providers.load()
        container.providers.save(st.copy(activeProviderId = id))
        applyStore(container.providers.load(), id)
    }

    fun addKey(label: String, secret: String) {
        val pid = _state.value.selectedId
        if (pid == null) {
            _state.update { it.copy(statusMessage = "Save the provider first") }
            return
        }
        val st = container.providers.load()
        val profile = st.profiles.firstOrNull { it.id == pid } ?: return
        val keyId = "key_" + System.currentTimeMillis()
        val stored = container.providers.setSecret(keyId, secret)
        if (!stored) {
            _state.update { it.copy(statusMessage = "Keystore unavailable; key not saved") }
            return
        }
        val meta = ApiKeyMeta(id = keyId, label = label.ifBlank { "Key " + (profile.keys.size + 1) }, priority = profile.keys.size)
        val updated = profile.copy(keys = profile.keys + meta)
        container.providers.save(st.copy(profiles = st.profiles.map { if (it.id == pid) updated else it }))
        applyStore(container.providers.load(), pid)
        _state.update { it.copy(statusMessage = "Key added") }
    }

    fun renameKey(keyId: String, newLabel: String) {
        val pid = _state.value.selectedId ?: return
        if (newLabel.isBlank()) return
        val st = container.providers.load()
        val profile = st.profiles.firstOrNull { it.id == pid } ?: return
        val updated = profile.copy(keys = profile.keys.map { if (it.id == keyId) it.copy(label = newLabel.trim()) else it })
        container.providers.save(st.copy(profiles = st.profiles.map { if (it.id == pid) updated else it }))
        applyStore(container.providers.load(), pid)
        _state.update { it.copy(statusMessage = "Key renamed") }
    }

    fun replaceKeySecret(keyId: String, secret: String) {
        val pid = _state.value.selectedId ?: return
        val st = container.providers.load()
        val profile = st.profiles.firstOrNull { it.id == pid } ?: return
        val ok = container.providers.setSecret(keyId, secret)
        if (!ok) {
            _state.update { it.copy(statusMessage = "Keystore unavailable; key not saved") }
            return
        }
        val updated = profile.copy(keys = profile.keys.map {
            if (it.id == keyId) it.copy(state = KeyState.AVAILABLE, lastErrorCategory = null) else it
        })
        container.providers.save(st.copy(profiles = st.profiles.map { if (it.id == pid) updated else it }))
        applyStore(container.providers.load(), pid)
        _state.update { it.copy(statusMessage = "Key replaced") }
    }

    fun deleteKey(keyId: String) {
        val pid = _state.value.selectedId ?: return
        val st = container.providers.load()
        val profile = st.profiles.firstOrNull { it.id == pid } ?: return
        container.providers.deleteSecret(keyId)
        val updated = profile.copy(keys = profile.keys.filter { it.id != keyId })
        container.providers.save(st.copy(profiles = st.profiles.map { if (it.id == pid) updated else it }))
        applyStore(container.providers.load(), pid)
    }

    fun toggleKey(keyId: String) {
        val pid = _state.value.selectedId ?: return
        val st = container.providers.load()
        val profile = st.profiles.firstOrNull { it.id == pid } ?: return
        val updated = profile.copy(keys = profile.keys.map {
            if (it.id != keyId) it else it.copy(state = if (it.state == KeyState.DISABLED) KeyState.AVAILABLE else KeyState.DISABLED)
        })
        container.providers.save(st.copy(profiles = st.profiles.map { if (it.id == pid) updated else it }))
        applyStore(container.providers.load(), pid)
    }

    fun moveKey(keyId: String, up: Boolean) {
        val pid = _state.value.selectedId ?: return
        val st = container.providers.load()
        val profile = st.profiles.firstOrNull { it.id == pid } ?: return
        val list = profile.keys.sortedBy { it.priority }.toMutableList()
        val index = list.indexOfFirst { it.id == keyId }
        if (index < 0) return
        val target = if (up) index - 1 else index + 1
        if (target < 0 || target >= list.size) return
        val tmp = list[index]
        list[index] = list[target]
        list[target] = tmp
        val reindexed = list.mapIndexed { i, k -> k.copy(priority = i) }
        container.providers.save(st.copy(profiles = st.profiles.map { if (it.id == pid) profile.copy(keys = reindexed) else it }))
        applyStore(container.providers.load(), pid)
    }

    fun testKey(keyId: String) {
        val pid = _state.value.selectedId ?: return
        val profile = container.providers.load().profiles.firstOrNull { it.id == pid } ?: return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val pair = container.gateway.test(profile, keyId)
            val label = if (pair.first in 200..299) "HTTP " + pair.first + " OK" else "HTTP " + pair.first + " " + pair.second.take(80)
            _state.update { it.copy(busy = false, keyTest = it.keyTest + (keyId to label)) }
            applyStore(container.providers.load(), pid)
        }
    }

    fun testConnection() {
        val pid = _state.value.selectedId ?: return
        val profile = container.providers.load().profiles.firstOrNull { it.id == pid } ?: return
        val key = profile.keys.sortedBy { it.priority }.firstOrNull()
        if (key == null) {
            _state.update { it.copy(statusMessage = "Add a key before testing") }
            return
        }
        testKey(key.id)
    }
}
