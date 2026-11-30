package com.safiir.android.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.safiir.android.app.AppContainer
import com.safiir.android.ui.providersettings.ProviderSettingsViewModel
import com.safiir.android.ui.workspace.WorkspaceViewModel

class WorkspaceViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = WorkspaceViewModel(container) as T
}

class ProviderSettingsViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = ProviderSettingsViewModel(container) as T
}
