package com.shilapi.xcertplay

import android.content.Context
import com.shilapi.xcertplay.host.R
import com.shilapi.xcertplay.hud.JaecooSettings

/**
 * Settings helpers for experimental whole-route remaining / ETA on the Jaecoo HUD.
 * Keeps copy in the jaecoo tree; [DiPlayActivity] owns the Switch row next to HUD arrows.
 */
object JaecooHudRouteProgressUi {
    fun title(context: Context): String =
        context.getString(R.string.settings_jaecoo_hud_route_progress)

    fun description(context: Context): String =
        context.getString(R.string.settings_jaecoo_hud_route_progress_description)

    fun enabled(context: Context): Boolean = JaecooSettings.hudRouteProgress(context)

    fun setEnabled(context: Context, enabled: Boolean) {
        JaecooSettings.setHudRouteProgress(context, enabled)
    }
}
