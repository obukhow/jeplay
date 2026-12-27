package com.shilapi.xcertplay

import android.content.Context
import android.os.Bundle
import com.shilapi.xcertplay.airplay.CarPlayClusterDisplay

/** The iPhone negotiates one virtual map for all mirrors at connection time. */
internal object LauncherMapStream {
    private const val PREFS = "launcher_map_stream"
    private val defaults = mapOf(
        "widthPixels" to 1280, "heightPixels" to 720, "scalePercent" to 100,
        "markerXPercent" to 50, "markerYPercent" to 50,
    )

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    fun accept(context: Context, attach: Bundle): Boolean {
        if (!attach.containsKey("streamConfig")) return true
        val request = attach.getBundle("streamConfig") ?: return false
        val values = defaults.mapValues { (key, fallback) ->
            if (request.containsKey(key)) request.getInt(key, -1) else fallback
        }
        if (values.getValue("widthPixels") !in 320..3840 ||
            values.getValue("heightPixels") !in 240..2160 ||
            values.getValue("scalePercent") !in 25..150 ||
            values.getValue("markerXPercent") !in 5..95 ||
            values.getValue("markerYPercent") !in 5..95
        ) return false
        val stream = build(values, CarPlayClusterDisplay.Content.MAP)
        if (stream.widthPixels !in 320..3840 || stream.heightPixels !in 240..2160) return false
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        values.forEach { (key, value) -> editor.putInt(key, value) }
        editor.apply()
        return true
    }

    fun config(context: Context): com.shilapi.xcertplay.airplay.AirPlayDisplayConfig {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val values = if (AirPlayPersistence.loadLauncherMapSharing(context)) {
            val saved = prefs.all
            defaults.mapValues { (key, fallback) -> saved[key] as? Int ?: fallback }
        } else defaults
        return build(values, AirPlayPersistence.loadClusterContent(context))
    }

    private fun build(values: Map<String, Int>, content: CarPlayClusterDisplay.Content) =
        CarPlayClusterDisplay.config(
            widthPixels = values.getValue("widthPixels"),
            heightPixels = values.getValue("heightPixels"),
            scalePercent = values.getValue("scalePercent"),
            markerXPercent = values.getValue("markerXPercent"),
            markerYPercent = values.getValue("markerYPercent"),
            content = content,
            baseSafeArea = CarPlayClusterDisplay.VIRTUAL_SAFE_AREA_PERCENT,
        )
}
