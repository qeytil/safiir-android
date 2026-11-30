package com.safiir.android.ui.providersettings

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.safiir.android.agent.provider.ApiKeyMeta
import com.safiir.android.agent.provider.KeyState
import com.safiir.android.agent.provider.ProviderProfile
import com.safiir.android.app.AppContainer
import com.safiir.android.ui.ProviderSettingsViewModelFactory
import com.safiir.android.ui.theme.SafiirAccent
import com.safiir.android.ui.theme.SafiirBackground
import com.safiir.android.ui.theme.SafiirDanger
import com.safiir.android.ui.theme.SafiirSuccess
import com.safiir.android.ui.theme.SafiirSurface
import com.safiir.android.ui.theme.SafiirSurfaceHigh
import com.safiir.android.ui.theme.SafiirTextPrimary
import com.safiir.android.ui.theme.SafiirTextSecondary

@Composable
fun ProviderSettingsScreen(container: AppContainer, onBack: () -> Unit) {
    val vm: ProviderSettingsViewModel = viewModel(factory = remember { ProviderSettingsViewModelFactory(container) })
    val state by vm.state.collectAsState()
    var showAddKey by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ApiKeyMeta?>(null) }
    var replaceTarget by remember { mutableStateOf<ApiKeyMeta?>(null) }

    LaunchedEffect(Unit) { vm.reload() }

    Column(
        modifier = Modifier.fillMaxSize().background(SafiirBackground).windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = SafiirTextPrimary) }
            Text("Providers", style = MaterialTheme.typography.titleLarge, color = SafiirTextPrimary)
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Profiles", style = MaterialTheme.typography.titleMedium, color = SafiirTextPrimary)
            if (state.profiles.isEmpty()) {
                Text("No providers yet.", style = MaterialTheme.typography.bodySmall, color = SafiirTextSecondary)
            }
            for (profile in state.profiles) {
                ProfileRow(
                    profile = profile,
                    active = profile.id == state.activeId,
                    selected = profile.id == state.selectedId,
                    onSelect = { vm.selectProfile(profile.id) },
                    onActivate = { vm.setActive(profile.id) },
                    onDelete = { vm.deleteProfile(profile.id) },
                )
            }
            TextButton(onClick = { vm.startNew() }) { Text("Add provider") }

            HorizontalDivider(color = SafiirSurfaceHigh)
            Text(
                if (state.isCreating) "New provider" else "Provider details",
                style = MaterialTheme.typography.titleMedium,
                color = SafiirTextPrimary,
            )
            OutlinedTextField(value = state.formName, onValueChange = vm::setName, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = state.formBaseUrl, onValueChange = vm::setBaseUrl, label = { Text("Base URL (API root, https)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = state.formModelId, onValueChange = vm::setModelId, label = { Text("Model ID") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = state.formPath, onValueChange = vm::setPath, label = { Text("Chat Completions path") }, modifier = Modifier.fillMaxWidth())
            ToggleRow("Image input enabled", state.formImageInput, vm::setImageInput)
            ToggleRow("Enabled", state.formEnabled, vm::setEnabled)
            for (error in state.validationErrors) {
                Text(error, color = SafiirDanger, style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = { vm.saveForm() }) { Text("Save provider") }

            if (state.selectedId != null && !state.isCreating) {
                HorizontalDivider(color = SafiirSurfaceHigh)
                Text("API keys", style = MaterialTheme.typography.titleMedium, color = SafiirTextPrimary)
                Text(
                    "Keys are encrypted with Android Keystore. Order defines failover priority. Testing sends a tiny request and may be billed by your provider.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SafiirTextSecondary,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { vm.testConnection() }, enabled = !state.busy) { Text("Test connection") }
                    if (state.busy) Text("Testing…", style = MaterialTheme.typography.labelSmall, color = SafiirTextSecondary)
                }
                val profile = state.profiles.firstOrNull { it.id == state.selectedId }
                val keys = profile?.keys?.sortedBy { it.priority } ?: emptyList()
                if (keys.isEmpty()) {
                    Text("No keys yet.", style = MaterialTheme.typography.bodySmall, color = SafiirTextSecondary)
                }
                for (key in keys) {
                    KeyRow(
                        key = key,
                        test = state.keyTest[key.id],
                        busy = state.busy,
                        onUp = { vm.moveKey(key.id, true) },
                        onDown = { vm.moveKey(key.id, false) },
                        onToggle = { vm.toggleKey(key.id) },
                        onTest = { vm.testKey(key.id) },
                        onRename = { renameTarget = key },
                        onReplace = { replaceTarget = key },
                        onDelete = { vm.deleteKey(key.id) },
                    )
                }
                TextButton(onClick = { showAddKey = true }) { Text("Add key") }
            }

            val status = state.statusMessage
            if (status != null) {
                Text(status, color = SafiirTextSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (showAddKey) {
        AddKeyDialog(
            onAdd = { label, secret ->
                vm.addKey(label, secret)
                showAddKey = false
            },
            onDismiss = { showAddKey = false },
        )
    }
    renameTarget?.let { key ->
        RenameKeyDialog(
            initial = key.label,
            onRename = { label -> vm.renameKey(key.id, label); renameTarget = null },
            onDismiss = { renameTarget = null },
        )
    }
    replaceTarget?.let { key ->
        ReplaceKeyDialog(
            onReplace = { secret -> vm.replaceKeySecret(key.id, secret); replaceTarget = null },
            onDismiss = { replaceTarget = null },
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = SafiirTextPrimary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ProfileRow(
    profile: ProviderProfile,
    active: Boolean,
    selected: Boolean,
    onSelect: () -> Unit,
    onActivate: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) SafiirSurfaceHigh else SafiirSurface)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(profile.name, color = SafiirTextPrimary, style = MaterialTheme.typography.titleMedium)
            Text(profile.modelId, color = SafiirTextSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            Text(
                if (active) "Active" else "Not active",
                color = if (active) SafiirSuccess else SafiirTextSecondary,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        if (!active) TextButton(onClick = onActivate) { Text("Use") }
        TextButton(onClick = onSelect) { Text("Edit") }
        TextButton(onClick = onDelete) { Text("Del") }
    }
}

@Composable
private fun KeyRow(
    key: ApiKeyMeta,
    test: String?,
    busy: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onToggle: () -> Unit,
    onTest: () -> Unit,
    onRename: () -> Unit,
    onReplace: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SafiirSurface)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(key.label, color = SafiirTextPrimary, modifier = Modifier.weight(1f))
            Text(key.state.name, color = stateColor(key.state), style = MaterialTheme.typography.labelSmall)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onToggle) { Text(if (key.state == KeyState.DISABLED) "Enable" else "Disable") }
            TextButton(onClick = onTest, enabled = !busy) { Text("Test") }
            TextButton(onClick = onUp) { Text("Up") }
            TextButton(onClick = onDown) { Text("Down") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onRename) { Text("Rename") }
            TextButton(onClick = onReplace) { Text("Replace") }
            TextButton(onClick = onDelete) { Text("Delete") }
        }
        if (test != null) {
            Text(test, style = MaterialTheme.typography.labelSmall, color = SafiirTextSecondary)
        }
    }
}

@Composable
private fun AddKeyDialog(onAdd: (String, String) -> Unit, onDismiss: () -> Unit) {
    var label by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add API key") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Label") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = secret, onValueChange = { secret = it }, label = { Text("API key (stored encrypted)") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = { if (secret.isNotBlank()) onAdd(label, secret) }, enabled = secret.isNotBlank()) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun RenameKeyDialog(initial: String, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    var label by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename key") },
        text = { OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Label") }, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { if (label.isNotBlank()) onRename(label) }, enabled = label.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ReplaceKeyDialog(onReplace: (String) -> Unit, onDismiss: () -> Unit) {
    var secret by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Replace API key") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Paste the new secret. The old value is overwritten and cannot be shown again.", style = MaterialTheme.typography.bodySmall, color = SafiirTextSecondary)
                OutlinedTextField(value = secret, onValueChange = { secret = it }, label = { Text("New API key") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = { if (secret.isNotBlank()) onReplace(secret) }, enabled = secret.isNotBlank()) { Text("Replace") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun stateColor(state: KeyState) = when (state) {
    KeyState.AVAILABLE -> SafiirSuccess
    KeyState.DISABLED -> SafiirTextSecondary
    else -> SafiirAccent
}
