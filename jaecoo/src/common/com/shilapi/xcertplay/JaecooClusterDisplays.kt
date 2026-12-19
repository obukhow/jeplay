package com.shilapi.xcertplay

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display

/**
 * Presentation display for the Jaecoo instrument cluster when BYD/DiLink display names are absent.
 * Used so CarPlay's instrument-cluster scene (stream 111) can land on the dashboard.
 */
object JaecooClusterDisplays {
    fun find(context: Context, presentations: Array<Display>? = null): Display? {
        val displays = presentations
            ?: context.getSystemService(DisplayManager::class.java)
                ?.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
            ?: emptyArray()
        return displays
            .filter { it.isValid && it.displayId != Display.DEFAULT_DISPLAY }
            // A Presentation also declares ownership to CarLan. Never claim that
            // slot just because a passenger screen happens to be the largest.
            .filter {
                it.name.contains("cluster", ignoreCase = true) ||
                    (it.name.contains("HDMI", ignoreCase = true) && isInstrumentPanel(it))
            }
            .maxByOrNull {
                val size = ClusterMapPresentation.sizeOf(it)
                size.x.toLong() * size.y
            }
    }

    private fun isInstrumentPanel(display: Display): Boolean {
        val size = ClusterMapPresentation.sizeOf(display)
        return size.x > 0 && size.y > 0 && size.x * 3 == size.y * 8
    }
}
