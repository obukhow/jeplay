package com.shilapi.xcertplay

import android.content.Context
import com.shilapi.xcertplay.host.R
import com.shilapi.xcertplay.hud.JaecooSettings

/**
 * Settings helpers for climate in the side panel beside CarPlay.
 * Enabling also turns on [SidePanelSettings] and pins CarPlay to 4/6 (panel ≈ ⅓).
 */
object JaecooClimatePanelUi {
    fun title(context: Context): String =
        context.getString(R.string.settings_jaecoo_climate_panel)

    fun description(context: Context): String =
        context.getString(R.string.settings_jaecoo_climate_panel_description)

    fun enabled(context: Context): Boolean = JaecooSettings.climatePanel(context)

    fun setEnabled(context: Context, enabled: Boolean) {
        JaecooSettings.setClimatePanel(context, enabled)
        if (enabled) {
            SidePanelSettings.setEnabled(context, true)
            SidePanelSettings.setSixths(context, CarPlayViewAreas.DEFAULT_SIDE_PANEL_SIXTHS)
        }
    }

    /** Whether [CarPlayHostActivity] should host climate contents in the side panel. */
    fun activeInSidePanel(context: Context): Boolean =
        JaecooSettings.climatePanel(context) && SidePanelSettings.enabled(context)
}
