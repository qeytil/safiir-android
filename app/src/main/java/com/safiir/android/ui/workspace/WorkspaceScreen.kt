package com.safiir.android.ui.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import com.safiir.android.agent.orchestration.AgentStatus
import com.safiir.android.app.AppContainer
import com.safiir.android.export.ExportProfile
import com.safiir.android.graphics.preview.PreviewGlView
import com.safiir.android.platform.DeviceCapabilities
import com.safiir.android.ui.WorkspaceViewModelFactory
import com.safiir.android.ui.theme.SafiirAccent
import com.safiir.android.ui.theme.SafiirBackground
import com.safiir.android.ui.theme.SafiirDanger
import com.safiir.android.ui.theme.SafiirOutline
import com.safiir.android.ui.theme.SafiirPrimary
import com.safiir.android.ui.theme.SafiirSuccess
import com.safiir.android.ui.theme.SafiirSurface
import com.safiir.android.ui.theme.SafiirSurfaceHigh
import com.safiir.android.ui.theme.SafiirTextPrimary
import com.safiir.android.ui.theme.SafiirTextSecondary
import kotlinx.coroutines.delay

@Composable
fun WorkspaceScreen(
    container: AppContainer,
    onOpenSettings: () -> Unit,
    onOpenPreflight: () -> Unit,
) {
    val vm: WorkspaceViewModel = viewModel(factory = remember { WorkspaceViewModelFactory(container) })
    val state by vm.state.collectAsState()
    var input by rememberSaveable { mutableStateOf("") }
    var showExport by remember { mutableStateOf(false) }
    var positionMs by remember { mutableStateOf(0) }
    var playing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.refreshProviderState()
        while (true) {
            positionMs = vm.currentMs()
            playing = vm.clock.isPlaying()
            delay(150)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SafiirBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        WorkspaceTopBar(
            status = if (!state.hasProvider) AgentStatus.IDLE else state.status,
            hasProvider = state.hasProvider,
            onOpenSettings = onOpenSettings,
            onOpenPreflight = onOpenPreflight,
        )
        PreviewPane(
            container = container,
            empty = state.document.nodes.isEmpty(),
            modifier = Modifier.weight(1.4f).fillMaxWidth().padding(horizontal = 12.dp),
        )
        PlaybackStrip(
            playing = playing,
            positionMs = positionMs,
            durationMs = state.document.project.durationMs,
            onToggle = { vm.togglePlay() },
            onExport = { showExport = true },
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            ConversationPane(state = state)
        }
        ComposerBar(
            input = input,
            onInput = { input = it },
            running = state.isRunning,
            onSend = {
                if (input.isNotBlank()) {
                    vm.sendPrompt(input)
                    input = ""
                }
            },
            onStop = { vm.stopAgent() },
        )
    }

    if (showExport) {
        ExportDialog(
            state = state,
            device = vm.device,
            onExport = { profile -> vm.export(profile) },
            onDismiss = { showExport = false },
        )
    }
}

@Composable
private fun WorkspaceTopBar(status: AgentStatus, hasProvider: Boolean, onOpenSettings: () -> Unit, onOpenPreflight: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Safiir", style = MaterialTheme.typography.titleLarge, color = SafiirTextPrimary)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.clip(RoundedCornerShape(50)).background(SafiirSurfaceHigh).padding(horizontal = 8.dp, vertical = 2.dp)) {
            Text(
                text = if (!hasProvider) "No provider" else statusLabel(status),
                style = MaterialTheme.typography.labelSmall,
                color = if (!hasProvider) SafiirAccent else SafiirTextSecondary,
            )
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onOpenPreflight) { Icon(Icons.Outlined.Info, contentDescription = "Device", tint = SafiirTextSecondary) }
        IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = SafiirTextSecondary) }
    }
}

@Composable
private fun PreviewPane(container: AppContainer, empty: Boolean, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(SafiirSurface)) {
        AndroidView(
            factory = { ctx -> PreviewGlView(ctx, container.previewState) },
            modifier = Modifier.fillMaxSize(),
        )
        if (empty) {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Describe a motion sequence", style = MaterialTheme.typography.titleMedium, color = SafiirTextSecondary)
                Spacer(Modifier.height(4.dp))
                Text("Safiir will build it in this viewport.", style = MaterialTheme.typography.bodySmall, color = SafiirTextSecondary)
            }
        }
    }
}

@Composable
private fun PlaybackStrip(playing: Boolean, positionMs: Int, durationMs: Int, onToggle: () -> Unit, onExport: () -> Unit) {
    val fraction = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onToggle) {
            Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = "Play", tint = SafiirTextPrimary)
        }
        Text(formatTime(positionMs), style = MaterialTheme.typography.labelSmall, color = SafiirTextSecondary)
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            color = SafiirPrimary,
            trackColor = SafiirOutline,
        )
        Text(formatTime(durationMs), style = MaterialTheme.typography.labelSmall, color = SafiirTextSecondary)
        IconButton(onClick = onExport) { Icon(Icons.Filled.Share, contentDescription = "Export", tint = SafiirPrimary) }
    }
}

@Composable
private fun ConversationPane(state: WorkspaceUiState) {
    val listState = rememberLazyListState()
    val streaming = state.streamingText.isNotEmpty()
    val count = state.messages.size + (if (streaming) 1 else 0) + (if (state.isRunning) 1 else 0)
    LaunchedEffect(count) {
        if (count > 0) listState.animateScrollToItem(count - 1)
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.messages.isEmpty() && !streaming) {
            item {
                Text(
                    "Tell Safiir what to create. Follow-up messages refine the same scene.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SafiirTextSecondary,
                )
            }
        }
        items(state.messages) { message -> MessageBubble(message.role, message.content) }
        if (streaming) item { MessageBubble("assistant", state.streamingText) }
        if (state.isRunning) item { StatusLine(state.status) }
        val error = state.error
        if (error != null) {
            item { Text(error, style = MaterialTheme.typography.bodySmall, color = SafiirDanger) }
        }
    }
}

@Composable
private fun MessageBubble(role: String, content: String) {
    val isUser = role == "user"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (isUser) SafiirPrimary.copy(alpha = 0.18f) else SafiirSurfaceHigh)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(content, style = MaterialTheme.typography.bodyMedium, color = SafiirTextPrimary)
        }
    }
}

@Composable
private fun StatusLine(status: AgentStatus) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 2.dp, color = SafiirPrimary)
        Spacer(Modifier.width(8.dp))
        Text(statusLabel(status) + "…", style = MaterialTheme.typography.labelSmall, color = SafiirTextSecondary)
    }
}

@Composable
private fun ComposerBar(input: String, onInput: (String) -> Unit, running: Boolean, onSend: () -> Unit, onStop: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        OutlinedTextField(
            value = input,
            onValueChange = onInput,
            modifier = Modifier.weight(1f),
            placeholder = { Text("Describe a motion sequence…", style = MaterialTheme.typography.bodySmall) },
            maxLines = 4,
            shape = RoundedCornerShape(12.dp),
        )
        Spacer(Modifier.width(8.dp))
        FilledIconButton(
            onClick = if (running) onStop else onSend,
            modifier = Modifier.size(52.dp),
            enabled = running || input.isNotBlank(),
        ) {
            Icon(if (running) Icons.Filled.Stop else Icons.Filled.Send, contentDescription = if (running) "Stop" else "Send")
        }
    }
}

@Composable
private fun ExportDialog(state: WorkspaceUiState, device: DeviceCapabilities, onExport: (ExportProfile) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export video", color = SafiirTextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (profile in ExportProfile.entries) {
                    val size = profile.resolve(state.document.project)
                    val supported = profile != ExportProfile.HIGH || device.encoderSupported(size.width, size.height)
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(profile.label, color = SafiirTextPrimary)
                            Text(
                                size.width.toString() + "x" + size.height + " · " + size.fps + " fps",
                                style = MaterialTheme.typography.labelSmall,
                                color = SafiirTextSecondary,
                            )
                        }
                        TextButton(onClick = { onExport(profile) }, enabled = supported) {
                            Text(if (supported) "Export" else "Unsupported")
                        }
                    }
                }
                when (val e = state.export) {
                    is ExportUiState.Running -> Text("Exporting " + e.progress + "/" + e.total, color = SafiirTextSecondary)
                    is ExportUiState.Done -> Text(e.message, color = SafiirSuccess)
                    is ExportUiState.Failed -> Text(e.message, color = SafiirDanger)
                    ExportUiState.Idle -> Unit
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

private fun statusLabel(status: AgentStatus): String = when (status) {
    AgentStatus.IDLE -> "Ready"
    AgentStatus.PLANNING -> "Planning"
    AgentStatus.BUILDING -> "Building scene"
    AgentStatus.ANIMATING -> "Animating"
    AgentStatus.REVIEWING -> "Reviewing preview"
    AgentStatus.READY -> "Ready"
    AgentStatus.STOPPED -> "Stopped"
    AgentStatus.ERROR -> "Error"
}

private fun formatTime(ms: Int): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return minutes.toString() + ":" + (if (seconds < 10) "0" else "") + seconds
}
