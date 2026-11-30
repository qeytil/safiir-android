package com.safiir.android.graphics.engine

import com.safiir.android.graphics.document.PrimitiveType
import com.safiir.android.graphics.document.Vec3
import kotlin.math.cos
import kotlin.math.sin

class MeshData(val vertices: FloatArray, val indices: IntArray)

object MeshBuilder {

    fun buildPath(points: List<Vec3>, strokeWidth: Float, closed: Boolean): MeshData {
        if (points.size < 2) return MeshData(FloatArray(0), IntArray(0))
        val half = (strokeWidth.coerceIn(0.001f, 1f)) * 0.5f
        val vertices = ArrayList<Float>(points.size * 12)
        val indices = ArrayList<Int>((points.size - 1) * 6)
        val segmentCount = if (closed) points.size else points.size - 1
        for (i in 0 until points.size) {
            val prev = points[if (i == 0) if (closed) points.lastIndex else 0 else i - 1]
            val next = points[if (i == points.lastIndex) if (closed) 0 else points.lastIndex else i + 1]
            val dx = next.x - prev.x
            val dy = next.y - prev.y
            val length = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(0.00001f)
            val nx = -dy / length * half
            val ny = dx / length * half
            val p = points[i]
            vertices.add(p.x + nx); vertices.add(p.y + ny); vertices.add(p.z); vertices.add(0f); vertices.add(0f); vertices.add(1f)
            vertices.add(p.x - nx); vertices.add(p.y - ny); vertices.add(p.z); vertices.add(0f); vertices.add(0f); vertices.add(1f)
        }
        for (i in 0 until segmentCount) {
            val a = i * 2
            val b = ((i + 1) % points.size) * 2
            indices.add(a); indices.add(a + 1); indices.add(b)
            indices.add(a + 1); indices.add(b + 1); indices.add(b)
        }
        return MeshData(vertices.toFloatArray(), indices.toIntArray())
    }

    fun build(type: PrimitiveType): MeshData = when (type) {
        PrimitiveType.PLANE -> plane()
        PrimitiveType.BOX -> box()
        PrimitiveType.SPHERE -> sphere(24, 16)
        PrimitiveType.CYLINDER -> cylinder(24)
        PrimitiveType.CONE -> cone(24)
        PrimitiveType.TORUS -> torus(28, 16)
    }

    private fun plane(): MeshData {
        val v = floatArrayOf(
            -0.5f, -0.5f, 0f, 0f, 0f, 1f,
            0.5f, -0.5f, 0f, 0f, 0f, 1f,
            0.5f, 0.5f, 0f, 0f, 0f, 1f,
            -0.5f, 0.5f, 0f, 0f, 0f, 1f,
        )
        return MeshData(v, intArrayOf(0, 1, 2, 0, 2, 3))
    }

    private fun box(): MeshData {
        val h = 0.5f
        val v = ArrayList<Float>(24 * 6)
        val idx = ArrayList<Int>(36)
        fun face(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray, n: FloatArray) {
            val base = v.size / 6
            for (p in listOf(a, b, c, d)) {
                v.add(p[0]); v.add(p[1]); v.add(p[2])
                v.add(n[0]); v.add(n[1]); v.add(n[2])
            }
            idx.add(base); idx.add(base + 1); idx.add(base + 2)
            idx.add(base); idx.add(base + 2); idx.add(base + 3)
        }
        face(floatArrayOf(-h, -h, h), floatArrayOf(h, -h, h), floatArrayOf(h, h, h), floatArrayOf(-h, h, h), floatArrayOf(0f, 0f, 1f))
        face(floatArrayOf(h, -h, -h), floatArrayOf(-h, -h, -h), floatArrayOf(-h, h, -h), floatArrayOf(h, h, -h), floatArrayOf(0f, 0f, -1f))
        face(floatArrayOf(h, -h, h), floatArrayOf(h, -h, -h), floatArrayOf(h, h, -h), floatArrayOf(h, h, h), floatArrayOf(1f, 0f, 0f))
        face(floatArrayOf(-h, -h, -h), floatArrayOf(-h, -h, h), floatArrayOf(-h, h, h), floatArrayOf(-h, h, -h), floatArrayOf(-1f, 0f, 0f))
        face(floatArrayOf(-h, h, h), floatArrayOf(h, h, h), floatArrayOf(h, h, -h), floatArrayOf(-h, h, -h), floatArrayOf(0f, 1f, 0f))
        face(floatArrayOf(-h, -h, -h), floatArrayOf(h, -h, -h), floatArrayOf(h, -h, h), floatArrayOf(-h, -h, h), floatArrayOf(0f, -1f, 0f))
        return MeshData(v.toFloatArray(), idx.toIntArray())
    }

    private fun sphere(slices: Int, stacks: Int): MeshData {
        val v = ArrayList<Float>()
        val idx = ArrayList<Int>()
        var i = 0
        while (i <= stacks) {
            val phi = Math.PI * i / stacks
            val y = cos(phi)
            val r = sin(phi)
            var j = 0
            while (j <= slices) {
                val theta = 2.0 * Math.PI * j / slices
                val x = (r * cos(theta)).toFloat()
                val z = (r * sin(theta)).toFloat()
                v.add(x); v.add(y.toFloat()); v.add(z)
                v.add(x); v.add(y.toFloat()); v.add(z)
                j++
            }
            i++
        }
        val rowLen = slices + 1
        i = 0
        while (i < stacks) {
            var j = 0
            while (j < slices) {
                val a = i * rowLen + j
                val b = a + rowLen
                idx.add(a); idx.add(b); idx.add(a + 1)
                idx.add(a + 1); idx.add(b); idx.add(b + 1)
                j++
            }
            i++
        }
        return MeshData(v.toFloatArray(), idx.toIntArray())
    }

    private fun cylinder(segments: Int): MeshData {
        val v = ArrayList<Float>()
        val idx = ArrayList<Int>()
        val h = 0.5f
        var i = 0
        while (i <= segments) {
            val th = 2.0 * Math.PI * i / segments
            val x = cos(th).toFloat()
            val z = sin(th).toFloat()
            v.add(x); v.add(-h); v.add(z); v.add(x); v.add(0f); v.add(z)
            v.add(x); v.add(h); v.add(z); v.add(x); v.add(0f); v.add(z)
            i++
        }
        i = 0
        while (i < segments) {
            val a = i * 2
            val b = a + 1
            val c = a + 2
            val d = a + 3
            idx.add(a); idx.add(c); idx.add(b)
            idx.add(b); idx.add(c); idx.add(d)
            i++
        }
        addCap(v, idx, h, segments, true)
        addCap(v, idx, -h, segments, false)
        return MeshData(v.toFloatArray(), idx.toIntArray())
    }

    private fun cone(segments: Int): MeshData {
        val v = ArrayList<Float>()
        val idx = ArrayList<Int>()
        val h = 0.5f
        v.add(0f); v.add(h); v.add(0f); v.add(0f); v.add(1f); v.add(0f)
        var i = 0
        while (i <= segments) {
            val th = 2.0 * Math.PI * i / segments
            val x = cos(th).toFloat()
            val z = sin(th).toFloat()
            v.add(x); v.add(-h); v.add(z); v.add(x); v.add(0.5f); v.add(z)
            i++
        }
        i = 0
        while (i < segments) {
            val a = 0
            val b = 1 + i
            val c = 2 + i
            idx.add(a); idx.add(b); idx.add(c)
            i++
        }
        addCap(v, idx, -h, segments, false)
        return MeshData(v.toFloatArray(), idx.toIntArray())
    }

    private fun torus(majorSeg: Int, minorSeg: Int): MeshData {
        val v = ArrayList<Float>()
        val idx = ArrayList<Int>()
        val bigR = 0.7
        val smallR = 0.3
        var i = 0
        while (i <= majorSeg) {
            val u = 2.0 * Math.PI * i / majorSeg
            var j = 0
            while (j <= minorSeg) {
                val w = 2.0 * Math.PI * j / minorSeg
                val cu = cos(u)
                val su = sin(u)
                val cv = cos(w)
                val sv = sin(w)
                val x = ((bigR + smallR * cv) * cu).toFloat()
                val y = (smallR * sv).toFloat()
                val z = ((bigR + smallR * cv) * su).toFloat()
                val nx = (cv * cu).toFloat()
                val ny = sv.toFloat()
                val nz = (cv * su).toFloat()
                v.add(x); v.add(y); v.add(z); v.add(nx); v.add(ny); v.add(nz)
                j++
            }
            i++
        }
        val rowLen = minorSeg + 1
        i = 0
        while (i < majorSeg) {
            var j = 0
            while (j < minorSeg) {
                val a = i * rowLen + j
                val b = a + rowLen
                idx.add(a); idx.add(b); idx.add(a + 1)
                idx.add(a + 1); idx.add(b); idx.add(b + 1)
                j++
            }
            i++
        }
        return MeshData(v.toFloatArray(), idx.toIntArray())
    }

    private fun addCap(v: ArrayList<Float>, idx: ArrayList<Int>, y: Float, segments: Int, up: Boolean) {
        val ny = if (up) 1f else -1f
        val centerBase = v.size / 6
        v.add(0f); v.add(y); v.add(0f); v.add(0f); v.add(ny); v.add(0f)
        var i = 0
        while (i <= segments) {
            val th = 2.0 * Math.PI * i / segments
            val x = cos(th).toFloat()
            val z = sin(th).toFloat()
            v.add(x); v.add(y); v.add(z); v.add(0f); v.add(ny); v.add(0f)
            i++
        }
        i = 0
        while (i < segments) {
            val a = centerBase
            val b = centerBase + 1 + i
            val c = centerBase + 2 + i
            if (up) {
                idx.add(a); idx.add(b); idx.add(c)
            } else {
                idx.add(a); idx.add(c); idx.add(b)
            }
            i++
        }
    }
}
