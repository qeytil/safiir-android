package com.safiir.android.graphics.animation

import com.safiir.android.graphics.document.Vec3
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

object Mat4 {

    fun identity(): FloatArray {
        val m = FloatArray(16)
        m[0] = 1f; m[5] = 1f; m[10] = 1f; m[15] = 1f
        return m
    }

    fun multiply(a: FloatArray, b: FloatArray): FloatArray {
        val r = FloatArray(16)
        for (c in 0 until 4) {
            for (row in 0 until 4) {
                var sum = 0f
                for (k in 0 until 4) {
                    sum += a[k * 4 + row] * b[c * 4 + k]
                }
                r[c * 4 + row] = sum
            }
        }
        return r
    }

    fun translation(x: Float, y: Float, z: Float): FloatArray {
        val m = identity()
        m[12] = x; m[13] = y; m[14] = z
        return m
    }

    fun scale(x: Float, y: Float, z: Float): FloatArray {
        val m = identity()
        m[0] = x; m[5] = y; m[10] = z
        return m
    }

    fun rotationX(deg: Float): FloatArray {
        val r = Math.toRadians(deg.toDouble())
        val c = cos(r).toFloat(); val s = sin(r).toFloat()
        val m = identity()
        m[5] = c; m[6] = s; m[9] = -s; m[10] = c
        return m
    }

    fun rotationY(deg: Float): FloatArray {
        val r = Math.toRadians(deg.toDouble())
        val c = cos(r).toFloat(); val s = sin(r).toFloat()
        val m = identity()
        m[0] = c; m[2] = -s; m[8] = s; m[10] = c
        return m
    }

    fun rotationZ(deg: Float): FloatArray {
        val r = Math.toRadians(deg.toDouble())
        val c = cos(r).toFloat(); val s = sin(r).toFloat()
        val m = identity()
        m[0] = c; m[1] = s; m[4] = -s; m[5] = c
        return m
    }

    fun composeTRS(position: Vec3, rotationDeg: Vec3, scaleVec: Vec3): FloatArray {
        val t = translation(position.x, position.y, position.z)
        val rx = rotationX(rotationDeg.x)
        val ry = rotationY(rotationDeg.y)
        val rz = rotationZ(rotationDeg.z)
        val s = scale(scaleVec.x, scaleVec.y, scaleVec.z)
        val rot = multiply(multiply(rz, ry), rx)
        return multiply(multiply(t, rot), s)
    }

    fun perspective(fovYDeg: Float, aspect: Float, near: Float, far: Float): FloatArray {
        val f = (1.0 / tan(Math.toRadians(fovYDeg.toDouble()) / 2.0)).toFloat()
        val m = FloatArray(16)
        m[0] = f / aspect
        m[5] = f
        m[10] = (far + near) / (near - far)
        m[11] = -1f
        m[14] = (2f * far * near) / (near - far)
        return m
    }

    fun ortho(orthoHeight: Float, aspect: Float, near: Float, far: Float): FloatArray {
        val halfH = orthoHeight / 2f
        val halfW = halfH * aspect
        val m = identity()
        m[0] = 1f / halfW
        m[5] = 1f / halfH
        m[10] = -2f / (far - near)
        m[14] = -(far + near) / (far - near)
        return m
    }

    fun lookAt(eye: Vec3, center: Vec3, up: Vec3): FloatArray {
        val f = (center - eye).normalized()
        val s = cross(f, up).normalized()
        val u = cross(s, f)
        val m = identity()
        m[0] = s.x; m[4] = s.y; m[8] = s.z
        m[1] = u.x; m[5] = u.y; m[9] = u.z
        m[2] = -f.x; m[6] = -f.y; m[10] = -f.z
        m[12] = -(s.x * eye.x + s.y * eye.y + s.z * eye.z)
        m[13] = -(u.x * eye.x + u.y * eye.y + u.z * eye.z)
        m[14] = f.x * eye.x + f.y * eye.y + f.z * eye.z
        return m
    }

    fun cross(a: Vec3, b: Vec3): Vec3 = Vec3(
        a.y * b.z - a.z * b.y,
        a.z * b.x - a.x * b.z,
        a.x * b.y - a.y * b.x,
    )
}
