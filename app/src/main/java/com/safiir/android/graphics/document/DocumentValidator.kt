package com.safiir.android.graphics.document

object DocumentValidator {

    data class Issue(val field: String, val message: String)

    fun validate(doc: SceneDocument): List<Issue> {
        val issues = mutableListOf<Issue>()
        val p = doc.project
        if (p.width !in 16..4096) issues += Issue("project.width", "width out of range")
        if (p.height !in 16..4096) issues += Issue("project.height", "height out of range")
        if (p.fps !in 1..60) issues += Issue("project.fps", "fps out of range")
        if (p.durationMs !in MIN_DURATION_MS..MAX_DURATION_MS) issues += Issue("project.durationMs", "duration out of range")
        if (doc.nodes.size > MAX_NODES) issues += Issue("nodes", "too many nodes")

        val ids = HashSet<String>()
        for (n in doc.nodes) {
            if (n.id.isBlank()) issues += Issue("node.id", "blank node id")
            if (!ids.add(n.id)) issues += Issue("node.id", "duplicate node id: ${n.id}")
            if (!n.position.isFinite() || !n.rotation.isFinite() || !n.scale.isFinite()) {
                issues += Issue("node.${n.id}.transform", "non-finite transform")
            }
            if (n.startMs !in 0..MAX_DURATION_MS || n.endMs !in 1..MAX_DURATION_MS || n.endMs <= n.startMs) {
                issues += Issue("node.${n.id}.timing", "layer in/out points must be within the composition and end after start")
            }
            val path = n.path
            if (n.type == NodeType.PATH) {
                if (path == null || path.points.size !in 2..128) issues += Issue("node.${n.id}.path.points", "path requires 2..128 points")
                if (path != null && (path.points.any { !it.isFinite() } || !path.strokeWidth.isFinite() || path.strokeWidth !in 0.001f..1f)) {
                    issues += Issue("node.${n.id}.path", "path points must be finite and stroke width must be 0.001..1")
                }
            }
            val ps = n.particles
            if (ps != null) {
                if (ps.count !in 0..MAX_PARTICLES) issues += Issue("node.${n.id}.particles.count", "particle count out of range")
                if (ps.lifetimeMs !in 1..MAX_DURATION_MS) issues += Issue("node.${n.id}.particles.lifetimeMs", "lifetime out of range")
            }
        }
        for (n in doc.nodes) {
            val pid = n.parentId
            if (pid != null && pid !in ids) issues += Issue("node.${n.id}.parentId", "missing parent: $pid")
            if (pid == n.id) issues += Issue("node.${n.id}.parentId", "self parent")
        }
        for (l in doc.lights) {
            if (l.intensity < 0f || l.intensity > 100f) issues += Issue("light.${l.id}.intensity", "intensity out of range")
            if (!l.direction.isFinite()) issues += Issue("light.${l.id}.direction", "non-finite direction")
        }
        for (t in doc.animationTracks) {
            for (k in t.keyframes) {
                val v = k.scalar
                if (v != null && !v.isFinite()) {
                    issues += Issue("track.${t.id}.keyframe", "non-finite scalar")
                }
                val vec = k.vector
                if (vec != null && !vec.isFinite()) issues += Issue("track.${t.id}.keyframe", "non-finite vector")
                if (k.timeMs < 0) issues += Issue("track.${t.id}.keyframe.timeMs", "negative keyframe time")
            }
        }
        return issues
    }

    fun isRenderable(doc: SceneDocument): Boolean {
        val visibleNodes = doc.nodes.any { it.visible && (it.type != NodeType.GROUP || it.primitive != null) }
        return visibleNodes || doc.effects.any { it.enabled }
    }
}
