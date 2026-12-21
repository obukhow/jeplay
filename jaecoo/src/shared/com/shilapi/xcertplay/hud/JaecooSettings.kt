package com.shilapi.xcertplay.hud

import android.content.Context

/** Jaecoo J8 switches. Defaults on: this overlay exists for that car. */
object JaecooSettings {
    private const val PREFS = "diplay_jaecoo"
    private const val KEY_HUD = "hud_enabled"
    private const val KEY_HUD_ROUTE_PROGRESS = "hud_route_progress"
    private const val KEY_COMPATIBLE_VIDEO_DECODE = "compatible_video_decode"
    private const val KEY_CLUSTER_WELL_SCALE = "cluster_well_scale"
    private const val KEY_CLUSTER_WELL_FIT = "cluster_well_fit"
    private const val KEY_CLUSTER_WELL_SHIFT_X = "cluster_well_shift_x"
    private const val KEY_CLUSTER_WELL_SHIFT_Y = "cluster_well_shift_y"
    private const val KEY_CLUSTER_WELL_SHIFT_SCALE = "cluster_well_shift_scale"
    private const val KEY_CLUSTER_METER_LAYOUT = "cluster_meter_layout"
    private const val KEY_ENHANCED_SIRI = "enhanced_siri"
    private const val KEY_CLIMATE_PANEL = "climate_panel"
    private const val KEY_CLIMATE_OEM_COMPONENT = "climate_oem_component"
    private const val KEY_DOCK_OVERLAP_20 = "dock_overlap_20"
    private const val KEY_DOCK_FULLSCREEN_SAFE_AREA = "dock_fullscreen_safe_area"
    private const val KEY_DOCK_CLIMATE_BAR = "dock_climate_bar"
    /**
     * Map scale inside the well. 100 → window equals the 500×620 well; 85 → window =
     * well / 0.85, so the fixed 500×620 hole shows more map without revealing the frame edges.
     */
    const val CLUSTER_WELL_SCALE_DEFAULT = 85
    const val CLUSTER_WELL_SCALE_MIN = 60
    const val CLUSTER_WELL_SCALE_MAX = 100

    /**
     * How the cluster Presentation enters the well.
     * [CLUSTER_WELL_FIT_RESIZE] shrinks the window and advertises that size (reconnects).
     * [CLUSTER_WELL_FIT_SHIFT] keeps the full-panel stream and slides it so the car marker
     * lands on the well centre (no reconnect).
     */
    const val CLUSTER_WELL_FIT_RESIZE = 0
    const val CLUSTER_WELL_FIT_SHIFT = 1
    const val CLUSTER_WELL_FIT_DEFAULT = CLUSTER_WELL_FIT_SHIFT

    /** Fine-tune around the computed shift; 50 = exact marker→well alignment. */
    const val CLUSTER_WELL_SHIFT_DEFAULT = 50
    /** Default horizontal fine-tune: 15% of the panel toward the right (50 + 15). */
    const val CLUSTER_WELL_SHIFT_X_DEFAULT = 65
    /** Default vertical fine-tune: 7% of the panel downward (50 + 7). */
    const val CLUSTER_WELL_SHIFT_Y_DEFAULT = 57

    /**
     * Shrink the shifted full-panel map around the car marker. 100 → only slide;
     * lower values zoom out so the well hole shows more map (no reconnect).
     */
    const val CLUSTER_WELL_SHIFT_SCALE_DEFAULT = 70
    const val CLUSTER_WELL_SHIFT_SCALE_MIN = 60
    const val CLUSTER_WELL_SHIFT_SCALE_MAX = 100

    /** Whether Desay CarLan VDB (`com.desaysv.ivi.vds.carlan`) is installed. */
    fun hudAvailable(context: Context): Boolean = DesayVdbClient().available(context)

    /** Send CarPlay turn arrows/distance to the car HUD/cluster through Desay CarLan VDB. */
    fun hud(context: Context): Boolean = prefs(context).getBoolean(KEY_HUD, true)

    fun setHud(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_HUD, enabled).commit()
    }

    /**
     * Also publish whole-route remaining / ETA (`VDNaviTotalInfo` 721700). Off by default:
     * on some Jaecoo builds that strip appears to fight the turn card and drop guidance.
     */
    fun hudRouteProgress(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HUD_ROUTE_PROGRESS, false)

    fun setHudRouteProgress(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_HUD_ROUTE_PROGRESS, enabled).commit()
    }

    /**
     * Decode like OEM Desay CarPlay on Jaecoo: SurfaceView, dedicated input/output threads,
     * immediate frame release, and no mid-GOP backlog discard/recover. Default on for this car.
     */
    fun compatibleVideoDecode(context: Context): Boolean =
        prefs(context).getBoolean(KEY_COMPATIBLE_VIDEO_DECODE, true)

    fun setCompatibleVideoDecode(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_COMPATIBLE_VIDEO_DECODE, enabled).commit()
    }

    /** How large the cluster frame is drawn while it sits in the well, in percent of the well. */
    fun clusterWellScale(context: Context): Int =
        prefs(context).getInt(KEY_CLUSTER_WELL_SCALE, CLUSTER_WELL_SCALE_DEFAULT)
            .coerceIn(CLUSTER_WELL_SCALE_MIN, CLUSTER_WELL_SCALE_MAX)

    fun setClusterWellScale(context: Context, percent: Int) {
        prefs(context).edit()
            .putInt(KEY_CLUSTER_WELL_SCALE, percent.coerceIn(CLUSTER_WELL_SCALE_MIN, CLUSTER_WELL_SCALE_MAX))
            .commit()
    }

    fun clusterWellFit(context: Context): Int =
        prefs(context).getInt(KEY_CLUSTER_WELL_FIT, CLUSTER_WELL_FIT_DEFAULT).let {
            if (it == CLUSTER_WELL_FIT_RESIZE) CLUSTER_WELL_FIT_RESIZE else CLUSTER_WELL_FIT_SHIFT
        }

    fun setClusterWellFit(context: Context, fit: Int) {
        val value = if (fit == CLUSTER_WELL_FIT_RESIZE) CLUSTER_WELL_FIT_RESIZE else CLUSTER_WELL_FIT_SHIFT
        prefs(context).edit().putInt(KEY_CLUSTER_WELL_FIT, value).commit()
    }

    fun clusterWellShiftXPercent(context: Context): Int =
        prefs(context).getInt(KEY_CLUSTER_WELL_SHIFT_X, CLUSTER_WELL_SHIFT_X_DEFAULT).coerceIn(5, 95)

    fun setClusterWellShiftXPercent(context: Context, percent: Int) {
        prefs(context).edit()
            .putInt(KEY_CLUSTER_WELL_SHIFT_X, percent.coerceIn(5, 95))
            .commit()
    }

    fun clusterWellShiftYPercent(context: Context): Int =
        prefs(context).getInt(KEY_CLUSTER_WELL_SHIFT_Y, CLUSTER_WELL_SHIFT_Y_DEFAULT).coerceIn(5, 95)

    fun setClusterWellShiftYPercent(context: Context, percent: Int) {
        prefs(context).edit()
            .putInt(KEY_CLUSTER_WELL_SHIFT_Y, percent.coerceIn(5, 95))
            .commit()
    }

    fun clusterWellShiftScale(context: Context): Int =
        prefs(context).getInt(KEY_CLUSTER_WELL_SHIFT_SCALE, CLUSTER_WELL_SHIFT_SCALE_DEFAULT)
            .coerceIn(CLUSTER_WELL_SHIFT_SCALE_MIN, CLUSTER_WELL_SHIFT_SCALE_MAX)

    fun setClusterWellShiftScale(context: Context, percent: Int) {
        prefs(context).edit()
            .putInt(
                KEY_CLUSTER_WELL_SHIFT_SCALE,
                percent.coerceIn(CLUSTER_WELL_SHIFT_SCALE_MIN, CLUSTER_WELL_SHIFT_SCALE_MAX),
            )
            .commit()
    }

    /**
     * Last Desay meter slot (FULL / WELL / HIDDEN). Desay only broadcasts on change, so Auto
     * restores this after process death until the next meter event.
     */
    fun clusterMeterLayout(context: Context): String? =
        prefs(context).getString(KEY_CLUSTER_METER_LAYOUT, null)

    fun setClusterMeterLayout(context: Context, layout: String) {
        prefs(context).edit().putString(KEY_CLUSTER_METER_LAYOUT, layout).commit()
    }

    /**
     * Continuous wake-word listening («привет сири» / hey siri) while CarPlay is
     * connected. Prefers on-device Vosk; OEM Desay Enhanced Siri until the model
     * is ready. On by default; needs RECORD_AUDIO and downloaded native packs.
     */
    fun enhancedSiri(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENHANCED_SIRI, true)

    fun setEnhancedSiri(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENHANCED_SIRI, enabled).commit()
    }

    /**
     * Climate / seat-heat controls in the passenger-side side panel beside CarPlay.
     * Off by default. When enabled, also turns on the side panel and pins CarPlay
     * to 4/6 of the screen (panel ≈ ⅓). See jaecoo/docs/CLIMATE-SIDE-PANEL.md.
     */
    fun climatePanel(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CLIMATE_PANEL, false)

    fun setClimatePanel(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_CLIMATE_PANEL, enabled).commit()
    }

    /**
     * Optional `package/activity` override for OEM climate embed (Phase 1).
     * Empty → resolve [ClimateOemResolver] candidates at runtime.
     */
    fun climateOemComponent(context: Context): String? =
        prefs(context).getString(KEY_CLIMATE_OEM_COMPONENT, null)?.trim()?.takeIf { it.isNotEmpty() }

    fun setClimateOemComponent(context: Context, component: String?) {
        prefs(context).edit()
            .putString(KEY_CLIMATE_OEM_COMPONENT, component?.trim()?.takeIf { it.isNotEmpty() })
            .commit()
    }

    /**
     * Draw CarPlay 20 px into the transparent top of the J8 climate bar.
     * Off by default so the picture stays at the 110 px navigation inset.
     */
    fun dockOverlap20(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DOCK_OVERLAP_20, false)

    fun setDockOverlap20(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_DOCK_OVERLAP_20, enabled).commit()
    }

    /**
     * Give the iPhone the full panel and keep the dock height as a CarPlay safe area.
     * Off by default so the picture stays above the navigation inset.
     */
    fun dockFullscreenSafeArea(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DOCK_FULLSCREEN_SAFE_AREA, false)

    fun setDockFullscreenSafeArea(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_DOCK_FULLSCREEN_SAFE_AREA, enabled).commit()
    }

    /**
     * Hide the OEM climate dock and draw JePlay's own climate bar in that band.
     * The dock height stays a CarPlay safe area. Off by default.
     */
    fun dockClimateBar(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DOCK_CLIMATE_BAR, false)

    fun setDockClimateBar(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_DOCK_CLIMATE_BAR, enabled).commit()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
