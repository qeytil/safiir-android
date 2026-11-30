package com.safiir.android.agent.tools

import com.safiir.android.graphics.document.ColorRGBA
import com.safiir.android.graphics.document.Vec3
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

object JsonArgs {
    fun str(o: JsonObject, key: String): String? = (o[key] as? JsonPrimitive)?.contentOrNull
    fun int(o: JsonObject, key: String): Int? = (o[key] as? JsonPrimitive)?.intOrNull
    fun float(o: JsonObject, key: String): Float? = (o[key] as? JsonPrimitive)?.contentOrNull?.toFloatOrNull()
    fun bool(o: JsonObject, key: String): Boolean? = (o[key] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull()
    fun obj(o: JsonObject, key: String): JsonObject? = o[key] as? JsonObject
    fun arr(o: JsonObject, key: String): JsonArray? = o[key] as? JsonArray

    fun vec(o: JsonObject, key: String): Vec3? {
        val v = obj(o, key) ?: return null
        return Vec3(float(v, "x") ?: 0f, float(v, "y") ?: 0f, float(v, "z") ?: 0f)
    }

    fun vecFromArray(array: JsonArray?): Vec3? {
        if (array == null || array.size < 3) return null
        val x = (array[0] as? JsonPrimitive)?.contentOrNull?.toFloatOrNull() ?: return null
        val y = (array[1] as? JsonPrimitive)?.contentOrNull?.toFloatOrNull() ?: return null
        val z = (array[2] as? JsonPrimitive)?.contentOrNull?.toFloatOrNull() ?: return null
        return Vec3(x, y, z)
    }

    fun color(o: JsonObject, key: String): ColorRGBA? {
        val v = obj(o, key) ?: return null
        return ColorRGBA(float(v, "r") ?: 1f, float(v, "g") ?: 1f, float(v, "b") ?: 1f, float(v, "a") ?: 1f)
    }

    fun floatList(o: JsonObject, key: String): List<Float>? =
        arr(o, key)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.toFloatOrNull() }
}
