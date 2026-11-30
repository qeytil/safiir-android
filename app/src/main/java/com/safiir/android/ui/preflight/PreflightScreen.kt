package com.safiir.android.ui.preflight

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.safiir.android.app.AppContainer
import com.safiir.android.platform.DeviceCapabilities
import com.safiir.android.ui.theme.SafiirBackground
import com.safiir.android.ui.theme.SafiirSurfaceHigh
import com.safiir.android.ui.theme.SafiirTextPrimary
import com.safiir.android.ui.theme.SafiirTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun PreflightScreen(container: AppContainer, onBack: () -> Unit) {
    var info by remember { mutableStateOf<DeviceCapabilities.DeviceInfo?>(null) }
    LaunchedEffect(Unit) {
        info = withContext(Dispatchers.Default) { container.device.info() }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(SafiirBackground).windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = SafiirTextPrimary) }
            Text("Device preflight", style = MaterialTheme.typography.titleLarge, color = SafiirTextPrimary)
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val current = info
            if (current == null) {
                Text("Probing device…", color = SafiirTextSecondary)
            } else {
                InfoLine("Manufacturer", current.manufacturer)
                InfoLine("Model", current.model)
                InfoLine("Android", current.androidVersion + " (API " + current.apiLevel + ")")
                InfoLine("Hardware", current.hardware)
                InfoLine("OpenGL ES", current.glEsVersion)
                InfoLine("Memory class", current.memoryClassMb.toString() + " MB")
                InfoLine("Available memory", current.availableMemMb.toString() + " MB")
                InfoLine("H.264 540p encoder", yesNo(current.encoderDraft))
                InfoLine("H.264 720p encoder", yesNo(current.encoderStandard))
                InfoLine("H.264 1080p encoder", yesNo(current.encoderHigh))
                Text(
                    "Record this output in docs/device-profile-camon40.md on GitHub.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SafiirTextSecondary,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, color = SafiirTextSecondary, style = MaterialTheme.typography.bodyMedium)
        Text(
            value,
            color = SafiirTextPrimary,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

private fun yesNo(value: Boolean): String = if (value) "available" else "unavailable"
