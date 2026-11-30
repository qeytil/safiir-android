package com.safiir.android.ui.workspace

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.safiir.android.export.ExportProfile
import com.safiir.android.platform.DeviceCapabilities
import com.safiir.android.ui.theme.SafiirDanger
import com.safiir.android.ui.theme.SafiirSuccess
import com.safiir.android.ui.theme.SafiirTextPrimary
import com.safiir.android.ui.theme.SafiirTextSecondary

@Composable
internal fun ExportDialog(
    state: WorkspaceUiState,
    device: DeviceCapabilities,
    onExport: (ExportProfile) -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export video", color = SafiirTextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp())) {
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
                    is ExportUiState.Running -> {
                        Text("Exporting " + e.progress + "/" + e.total, color = SafiirTextSecondary)
                        TextButton(onClick = onCancel) { Text("Cancel export") }
                    }
                    is ExportUiState.Done -> {
                        Text(e.message, color = SafiirSuccess)
                        if (e.uri.startsWith("content:")) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { openVideo(context, e.uri) }) { Text("Play") }
                                TextButton(onClick = { shareVideo(context, e.uri) }) { Text("Share") }
                            }
                        }
                    }
                    is ExportUiState.Failed -> Text(e.message, color = SafiirDanger)
                    ExportUiState.Idle -> Unit
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

private fun openVideo(context: Context, uri: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(Uri.parse(uri), "video/mp4")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(intent)
    } catch (t: Throwable) {
        // No viewer available; ignore.
    }
}

private fun shareVideo(context: Context, uri: String) {
    try {
        val intent = Intent(Intent.ACTION_SEND)
            .setType("video/mp4")
            .putExtra(Intent.EXTRA_STREAM, Uri.parse(uri))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Share video"))
    } catch (t: Throwable) {
        // Ignore.
    }
}

private fun Int.dp() = androidx.compose.ui.unit.Dp(this.toFloat())
