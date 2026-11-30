package com.safiir.android.export

import com.safiir.android.graphics.document.ProjectFormat
import kotlin.math.roundToInt

enum class ExportProfile(
    val label: String,
    val shortSide: Int,
    val fps: Int,
    val bitrate: Int,
    val requiresDeviceValidation: Boolean,
) {
    DRAFT("Draft", 540, 24, 3_000_000, false),
    STANDARD("Standard", 720, 30, 6_000_000, false),
    HIGH("High", 1080, 30, 12_000_000, true),
    ;

    fun resolve(project: ProjectFormat): ExportSize {
        val aspect = project.width.toFloat() / project.height.toFloat().coerceAtLeast(1f)
        val width: Int
        val height: Int
        if (project.width <= project.height) {
            width = shortSide
            height = (shortSide / aspect).roundToInt()
        } else {
            height = shortSide
            width = (shortSide * aspect).roundToInt()
        }
        return ExportSize(even(width), even(height), fps, bitrate)
    }

    private fun even(value: Int): Int = if (value % 2 == 0) value else value + 1
}

data class ExportSize(val width: Int, val height: Int, val fps: Int, val bitrate: Int)
