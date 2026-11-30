package com.safiir.android.data

import android.content.Context
import com.safiir.android.graphics.document.SceneDocument
import com.safiir.android.graphics.document.SceneJson
import kotlinx.serialization.json.Json
import java.io.File

class ProjectStore(context: Context) {

    private val dir = File(context.filesDir, "projects").apply { if (!exists()) mkdirs() }
    private val checkpoints = File(dir, "checkpoints").apply { if (!exists()) mkdirs() }
    private val file = File(dir, "current.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }
    private val lock = Any()

    fun load(): ProjectSnapshot? = synchronized(lock) {
        if (!file.exists()) return null
        try {
            json.decodeFromString(ProjectSnapshot.serializer(), file.readText())
        } catch (t: Throwable) {
            null
        }
    }

    fun save(snapshot: ProjectSnapshot) = synchronized(lock) {
        writeAtomic(file, json.encodeToString(ProjectSnapshot.serializer(), snapshot))
    }

    fun saveCheckpoint(document: SceneDocument) = synchronized(lock) {
        writeAtomic(File(checkpoints, "rev-" + document.revision + ".json"), SceneJson.encode(document))
        prune()
    }

    private fun writeAtomic(target: File, content: String) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(target)) {
            target.writeText(content)
            tmp.delete()
        }
    }

    private fun prune() {
        val files = checkpoints.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        files.drop(10).forEach { it.delete() }
    }
}
