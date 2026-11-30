package com.safiir.android.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.safiir.android.app.AppContainer
import com.safiir.android.ui.preflight.PreflightScreen
import com.safiir.android.ui.providersettings.ProviderSettingsScreen
import com.safiir.android.ui.workspace.WorkspaceScreen

@Composable
fun SafiirNavHost(container: AppContainer) {
    var route by rememberSaveable { mutableStateOf("workspace") }
    when (route) {
        "settings" -> ProviderSettingsScreen(container = container, onBack = { route = "workspace" })
        "preflight" -> PreflightScreen(container = container, onBack = { route = "workspace" })
        else -> WorkspaceScreen(
            container = container,
            onOpenSettings = { route = "settings" },
            onOpenPreflight = { route = "preflight" },
        )
    }
}
