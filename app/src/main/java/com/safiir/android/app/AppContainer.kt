package com.safiir.android.app

import android.content.Context
import com.safiir.android.agent.orchestration.AgentOrchestrator
import com.safiir.android.agent.provider.ChatClient
import com.safiir.android.agent.provider.ProviderGateway
import com.safiir.android.data.ProjectStore
import com.safiir.android.data.ProviderStore
import com.safiir.android.export.VideoExporter
import com.safiir.android.graphics.preview.PreviewState
import com.safiir.android.platform.DeviceCapabilities
import com.safiir.android.platform.ThermalMonitor
import com.safiir.android.security.SecretRepository
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext
    val secrets = SecretRepository(appContext)
    val providers = ProviderStore(appContext, secrets)
    val projects = ProjectStore(appContext)

    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    val chatClient = ChatClient(http)
    val gateway = ProviderGateway(providers, chatClient)
    val orchestrator = AgentOrchestrator(gateway, projects)
    val exporter = VideoExporter(appContext)
    val device = DeviceCapabilities(appContext)
    val thermal = ThermalMonitor(appContext)
    val previewState = PreviewState()
}
