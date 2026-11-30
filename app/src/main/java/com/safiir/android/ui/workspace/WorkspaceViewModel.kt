package com.safiir.android.ui.workspace

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safiir.android.agent.orchestration.AgentSink
import com.safiir.android.agent.orchestration.AgentStatus
import com.safiir.android.app.AppContainer
import com.safiir.android.data.ChatMessageRecord
import com.safiir.android.data.ProjectSnapshot
import com.safiir.android.export.ExportProfile
import com.safiir.android.export.VideoExporter
import com.safiir.android.graphics.document.SceneDocument
import com.safiir.android.graphics.document.SceneSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed class ExportUiState {
    object Idle : ExportUiState()
    data class Running(val progress: Int, val total: Int) : ExportUiState()
    data class Done(val uri: String, val message: String) : ExportUiState()
    data class Failed(val message: String) : ExportUiState()
}

data class WorkspaceUiState(
    val document: SceneDocument = SceneDocument(),
    val messages: List<ChatMessageRecord> = emptyList(),
    val streamingText: String = "",
    val status: AgentStatus = AgentStatus.IDLE,
    val isRunning: Boolean = false,
    val error: String? = null,
    val hasProvider: Boolean = false,
    val export: ExportUiState = ExportUiState.Idle,
    val thermalWarning: String? = null,
)

class WorkspaceViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(WorkspaceUiState())
    val state: StateFlow<WorkspaceUiState> = _state.asStateFlow()

    private var agentJob: Job? = null
    private var exportJob: Job? = null

    val previewState get() = container.previewState
    val clock get() = container.previewState.clock
    val device get() = container.device

    init {
        restore()
        container.thermal.start {
            clock.pause()
            _state.update {
                it.copy(
                    thermalWarning = "Device is hot. Preview paused to protect stability.",
                    status = AgentStatus.STOPPED,
                )
            }
        }
    }

    override fun onCleared() {
        container.thermal.stop()
        super.onCleared()
    }

    private fun restore() {
        val snapshot = container.projects.load()
        val document = snapshot?.document ?: SceneDocument()
        container.previewState.document = document
        _state.value = _state.value.copy(
            document = document,
            messages = snapshot?.messages ?: emptyList(),
            hasProvider = container.providers.activeProfile() != null,
        )
    }

    fun refreshProviderState() {
        _state.update { it.copy(hasProvider = container.providers.activeProfile() != null) }
    }

    fun sendPrompt(prompt: String) {
        val text = prompt.trim()
        if (text.isEmpty() || _state.value.isRunning) return
        val profile = container.providers.activeProfile()
        if (profile == null) {
            _state.update { it.copy(error = "Set up a provider first (gear icon).", hasProvider = false) }
            return
        }
        val snapshot = _state.value
        val userMessage = ChatMessageRecord("user", text, System.currentTimeMillis())
        val visibleMessages = snapshot.messages + userMessage

        // Add and persist the user's message immediately. Previously it was only
        // appended when the agent returned, so it vanished from the conversation
        // during long-running generations.
        _state.update {
            it.copy(
                messages = visibleMessages,
                isRunning = true,
                status = AgentStatus.PLANNING,
                streamingText = "",
                error = null,
            )
        }
        persist(snapshot.document, visibleMessages)

        // The orchestrator appends the submitted prompt to its own transcript,
        // so pass only the pre-submit history to avoid storing it twice.
        val history = snapshot.messages
        val document = snapshot.document
        agentJob = viewModelScope.launch(Dispatchers.Default) {
            val streamBuffer = StringBuilder()
            var lastStreamFlushNanos = 0L
            fun flushStream(force: Boolean = false) {
                val now = System.nanoTime()
                if (!force && now - lastStreamFlushNanos < 50_000_000L) return
                val chunk = synchronized(streamBuffer) {
                    if (streamBuffer.isEmpty()) "" else streamBuffer.toString().also { streamBuffer.setLength(0) }
                }
                lastStreamFlushNanos = now
                if (chunk.isNotEmpty()) {
                    _state.update { it.copy(streamingText = it.streamingText + chunk) }
                }
            }
            val sink = object : AgentSink {
                override fun onStatus(status: AgentStatus) {
                    _state.update { it.copy(status = status) }
                }

                override fun onText(delta: String) {
                    synchronized(streamBuffer) { streamBuffer.append(delta) }
                    flushStream()
                }

                override fun onScene(document: SceneDocument) {
                    container.previewState.document = document
                    _state.update { it.copy(document = document) }
                    persist(document, _state.value.messages)
                }

                override fun onError(message: String) {
                    _state.update { it.copy(error = message) }
                }
            }
            try {
                val result = container.orchestrator.run(profile, history, text, document, sink)
                flushStream(force = true)
                container.previewState.document = result.document
                persist(result.document, result.messages)
                _state.update {
                    it.copy(
                        document = result.document,
                        messages = result.messages,
                        streamingText = "",
                        isRunning = false,
                        status = if (result.error != null) AgentStatus.ERROR else AgentStatus.READY,
                        error = result.error,
                    )
                }
            } catch (cancel: CancellationException) {
                flushStream(force = true)
                _state.update {
                    it.copy(
                        streamingText = "",
                        isRunning = false,
                        status = AgentStatus.STOPPED,
                    )
                }
                val stopped = _state.value
                persist(stopped.document, stopped.messages)
                throw cancel
            } catch (t: Throwable) {
                flushStream(force = true)
                _state.update {
                    it.copy(
                        streamingText = "",
                        isRunning = false,
                        status = AgentStatus.ERROR,
                        error = t.message ?: "Agent failed",
                    )
                }
                val failed = _state.value
                persist(failed.document, failed.messages)
            }
        }
    }

    fun stopAgent() {
        agentJob?.cancel()
        agentJob = null
        _state.update { it.copy(isRunning = false, status = AgentStatus.STOPPED) }
    }

    fun togglePlay() {
        val durationMs = _state.value.document.project.durationMs
        if (clock.isPlaying()) {
            clock.pause()
        } else {
            if (clock.currentMs(durationMs) >= durationMs) clock.seek(0)
            clock.play()
        }
    }

    fun currentMs(): Int = clock.currentMs(_state.value.document.project.durationMs)

    fun seekFraction(fraction: Float) {
        val durationMs = _state.value.document.project.durationMs
        clock.seek((durationMs * fraction.coerceIn(0f, 1f)).toInt())
    }

    fun export(profile: ExportProfile) {
        if (_state.value.isRunning) return
        val document = _state.value.document
        val size = profile.resolve(document.project)
        if (profile == ExportProfile.HIGH && !container.device.encoderSupported(size.width, size.height)) {
            _state.update { it.copy(export = ExportUiState.Failed("High profile is not supported by this device")) }
            return
        }
        _state.update { it.copy(export = ExportUiState.Running(0, 1)) }
        exportJob = viewModelScope.launch {
            val request = VideoExporter.Request(
                document = document,
                profile = profile,
                width = size.width,
                height = size.height,
                fps = size.fps,
                bitrate = size.bitrate,
                displayName = "Safiir_" + System.currentTimeMillis(),
            )
            val result = container.exporter.export(request) { done, total ->
                _state.update { it.copy(export = ExportUiState.Running(done, total)) }
            }
            _state.update {
                it.copy(
                    export = if (result.success) {
                        ExportUiState.Done(result.uri?.toString() ?: "", result.message)
                    } else {
                        ExportUiState.Failed(result.message)
                    },
                )
            }
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        exportJob = null
        _state.update { it.copy(export = ExportUiState.Idle) }
    }

    fun clearExport() {
        _state.update { it.copy(export = ExportUiState.Idle) }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun clearThermalWarning() {
        _state.update { it.copy(thermalWarning = null) }
    }

    private fun persist(document: SceneDocument, messages: List<ChatMessageRecord>) {
        runCatching { container.projects.save(ProjectSnapshot(document, messages, SceneSummary.compact(document))) }
    }
}
