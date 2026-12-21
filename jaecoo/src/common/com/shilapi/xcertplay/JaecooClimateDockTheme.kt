package com.shilapi.xcertplay

import android.content.Context
import android.graphics.Bitmap

/** Day/night chrome for the climate bar drawn over CarPlay. */
object JaecooClimateDockTheme {
    const val CORNER_DP = 22
    const val INSET_H_DP = 10
    const val INSET_V_DP = 6
    const val NIGHT_LUMA = 0.42f
    const val DAY_LUMA = 0.58f

    /**
     * Dark picture → night chrome. The band between [NIGHT_LUMA] and [DAY_LUMA]
     * keeps [previousNight] so a scrolling map does not flip the dock.
     */
    fun nightFromLuma(luma: Float, previousNight: Boolean?): Boolean = when {
        luma <= NIGHT_LUMA -> true
        luma >= DAY_LUMA -> false
        previousNight != null -> previousNight
        else -> luma < 0.5f
    }

    /** Average relative luminance of [bitmap], skipping the bottom [excludeBottomPx] rows. */
    fun luma(bitmap: Bitmap, excludeBottomPx: Int = 0): Float {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return 0.5f
        val usable = (height - excludeBottomPx.coerceAtLeast(0)).coerceIn(1, height)
        val stepX = (width / 32).coerceAtLeast(1)
        val stepY = (usable / 18).coerceAtLeast(1)
        var sum = 0.0
        var count = 0
        var y = 0
        while (y < usable) {
            var x = 0
            while (x < width) {
                val color = bitmap.getPixel(x, y)
                if (color ushr 24 and 0xFF >= 16) {
                    val r = (color shr 16 and 0xFF) / 255.0
                    val g = (color shr 8 and 0xFF) / 255.0
                    val b = (color and 0xFF) / 255.0
                    sum += 0.2126 * r + 0.7152 * g + 0.0722 * b
                    count++
                }
                x += stepX
            }
            y += stepY
        }
        return if (count == 0) 0.5f else (sum / count).toFloat()
    }

    fun plate(night: Boolean): Int = if (night) 0xCC121C2A.toInt() else 0xCCE8EEF6.toInt()

    fun text(night: Boolean): Int = if (night) 0xFFF2F6FB.toInt() else 0xFF121C2A.toInt()

    fun muted(night: Boolean): Int = if (night) 0xFF8A93A3.toInt() else 0xFF5A6B7E.toInt()

    fun divider(night: Boolean): Int = if (night) 0xFF334455.toInt() else 0xFFB8C4D4.toInt()

    fun slotActive(night: Boolean): Int = if (night) 0xFF1C2A3C.toInt() else 0xFFD5DEEA.toInt()

    fun slotEdit(night: Boolean): Int = if (night) 0xFF24374F.toInt() else 0xFFC9D5E6.toInt()

    fun palette(night: Boolean): Int = if (night) 0xE60B1220.toInt() else 0xE6F4F7FB.toInt()

    fun icon(context: Context, resId: Int, night: Boolean): Int {
        if (night || resId == 0) return resId
        val name = runCatching { context.resources.getResourceEntryName(resId) }.getOrNull()
            ?: return resId
        if (name.endsWith("_on_light")) return resId
        val lightId = context.resources.getIdentifier(
            "${name}_on_light",
            "drawable",
            context.packageName,
        )
        return if (lightId != 0) lightId else resId
    }
}
