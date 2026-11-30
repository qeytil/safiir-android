package com.safiir.android.graphics.document

class SceneEditor(initial: SceneDocument) {

    var document: SceneDocument = initial
        private set

    fun setFormat(format: ProjectFormat) {
        document = document.copy(project = format).bumpRevision()
    }

    fun upsertNode(node: SceneNode) {
        val exists = document.nodes.any { it.id == node.id }
        val next = if (exists) {
            document.copy(nodes = document.nodes.map { if (it.id == node.id) node else it })
        } else {
            document.copy(nodes = document.nodes + node)
        }
        document = next.bumpRevision()
    }

    fun updateNode(id: String, transform: (SceneNode) -> SceneNode): Boolean {
        if (document.nodes.none { it.id == id }) return false
        document = document.copy(nodes = document.nodes.map { if (it.id == id) transform(it) else it }).bumpRevision()
        return true
    }

    fun deleteNode(id: String): Boolean {
        if (document.nodes.none { it.id == id }) return false
        document = document.copy(
            nodes = document.nodes.filter { it.id != id }.map { if (it.parentId == id) it.copy(parentId = null) else it },
            animationTracks = document.animationTracks.filter { it.targetId != id },
        ).bumpRevision()
        return true
    }

    fun upsertLight(light: Light) {
        val exists = document.lights.any { it.id == light.id }
        val next = if (exists) {
            document.copy(lights = document.lights.map { if (it.id == light.id) light else it })
        } else {
            document.copy(lights = document.lights + light)
        }
        document = next.bumpRevision()
    }

    fun setCamera(camera: Camera) {
        document = document.copy(camera = camera).bumpRevision()
    }

    fun setEnvironment(env: Environment) {
        document = document.copy(environment = env).bumpRevision()
    }

    fun upsertTrack(track: AnimationTrack) {
        val exists = document.animationTracks.any { it.id == track.id }
        val next = if (exists) {
            document.copy(animationTracks = document.animationTracks.map { if (it.id == track.id) track else it })
        } else {
            document.copy(animationTracks = document.animationTracks + track)
        }
        document = next.bumpRevision()
    }

    fun upsertEffect(effect: Effect) {
        val exists = document.effects.any { it.id == effect.id }
        val next = if (exists) {
            document.copy(effects = document.effects.map { if (it.id == effect.id) effect else it })
        } else {
            document.copy(effects = document.effects + effect)
        }
        document = next.bumpRevision()
    }
}
