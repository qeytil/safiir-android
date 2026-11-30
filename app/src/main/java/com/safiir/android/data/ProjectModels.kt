package com.safiir.android.data

import com.safiir.android.graphics.document.SceneDocument
import kotlinx.serialization.Serializable

@Serializable
data class ChatMessageRecord(
    val role: String,
    val content: String,
    val timestampMs: Long = 0L,
)

@Serializable
data class ProjectSnapshot(
    val document: SceneDocument = SceneDocument(),
    val messages: List<ChatMessageRecord> = emptyList(),
    val summary: String = "",
)
