package com.shilapi.xcertplay

import android.content.Context
import android.os.Build
import android.view.View
import android.view.Window
import com.shilapi.xcertplay.hud.JaecooSettings

/**
 * Jaecoo J8 climate dock: WindowManager reserves 110 px, but the dock artwork is
 * transparent for the top ~29 px. Two opt-in layouts reclaim that space.
 */
object JaecooDockOverlap {
    const val EXTRA_PIXELS = 20
    private var savedFitInsetsTypes: Int? = null
    private var savedFitInsetsSides: Int? = null
    private var appliedUnderDockLayout = false

    /** The 20 px overlap never reached the dock on this firmware, so the control stays hidden. */
    fun enabled(): Boolean = false

    fun fullscreenSafeAreaEnabled(context: Context): Boolean =
        JaecooSettings.dockFullscreenSafeArea(context) || JaecooSettings.dockClimateBar(context)

    fun climateDockEnabled(context: Context): Boolean =
        JaecooSettings.dockClimateBar(context)

    fun applies(
        hideBottomBar: Boolean,
        multiWindow: Boolean,
        temporarySystemBarsVisible: Boolean,
        enabled: Boolean,
    ): Boolean = enabled && !hideBottomBar && !multiWindow && !temporarySystemBarsVisible

    /** Full panel under the dock; the dock height becomes a CarPlay safe area. */
    fun fullscreenApplies(
        hideBottomBar: Boolean,
        multiWindow: Boolean,
        enabled: Boolean,
    ): Boolean = enabled && !hideBottomBar && !multiWindow

    /**
     * Climate-in-dock hides the OEM bar, so [hideBottomBar] must not drop the
     * full-panel safe area. The reserved band is where JePlay draws its own bar.
     */
    fun climateDockApplies(
        hideBottomBar: Boolean,
        multiWindow: Boolean,
        climateDock: Boolean,
    ): Boolean = climateDock && !multiWindow

    fun fullscreenOrClimateApplies(
        hideBottomBar: Boolean,
        multiWindow: Boolean,
        fullscreenSafeArea: Boolean,
        climateDock: Boolean,
    ): Boolean = climateDockApplies(hideBottomBar, multiWindow, climateDock) ||
        fullscreenApplies(hideBottomBar, multiWindow, fullscreenSafeArea)

    fun drawsUnderDock(fullscreen: Boolean, overlap: Boolean): Boolean = fullscreen || overlap

    /**
     * The activity window stays clipped at the dock, so a dock layout is hosted
     * in an activity panel. See [JaecooDockPanel].
     */
    fun usesDockPanel(fullscreen: Boolean, overlap: Boolean): Boolean =
        drawsUnderDock(fullscreen, overlap)

    /**
     * This HU keeps the activity visible frame at 1920×610 while the climate dock
     * is showing, even after `decorFitsSystemWindows=false`. Layout flags do not
     * unclip that window. They stay set so a later panel host still lays out at
     * the full height. The picture itself is shown in [JaecooDockPanel].
     */
    @Suppress("DEPRECATION")
    fun underDockLayoutFlags(): Int =
        View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN

    @Suppress("DEPRECATION")
    fun applyUnderDockLayout(window: Window, drawsUnderDock: Boolean) {
        val decor = window.decorView
        val layout = underDockLayoutFlags()
        if (drawsUnderDock) {
            val next = decor.systemUiVisibility or layout
            if (decor.systemUiVisibility != next) decor.systemUiVisibility = next
            appliedUnderDockLayout = true
        } else if (appliedUnderDockLayout) {
            // Hidden bars also use these layout bits. Clear them only after this
            // helper added them for the dock setting.
            val next = decor.systemUiVisibility and
                (View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN).inv()
            if (decor.systemUiVisibility != next) decor.systemUiVisibility = next
            appliedUnderDockLayout = false
        }
        if (Build.VERSION.SDK_INT >= 30) {
            val params = window.attributes
            if (drawsUnderDock) {
                if (savedFitInsetsTypes == null) {
                    savedFitInsetsTypes = params.fitInsetsTypes
                    savedFitInsetsSides = params.fitInsetsSides
                }
                if (params.fitInsetsTypes != 0 || params.fitInsetsSides != 0) {
                    params.fitInsetsTypes = 0
                    params.fitInsetsSides = 0
                    window.attributes = params
                }
            } else if (savedFitInsetsTypes != null) {
                params.fitInsetsTypes = savedFitInsetsTypes!!
                params.fitInsetsSides = savedFitInsetsSides!!
                savedFitInsetsTypes = null
                savedFitInsetsSides = null
                window.attributes = params
            }
        }
    }

    /**
     * Full-screen dock mode keeps controls in the safe area, but the map and app
     * backgrounds must still paint under the bar. Forcing draw-outside off clips
     * the whole CarPlay picture to the safe area, so the 720 px canvas looks like
     * the old 610 px window.
     */
    fun drawOutsideSafeArea(
        fullscreenSafeArea: Boolean,
        nativeCornerMasks: Boolean,
        userDrawOutside: Boolean,
    ): Boolean = when {
        nativeCornerMasks -> false
        fullscreenSafeArea -> true
        else -> userDrawOutside
    }

    /** Keep [EXTRA_PIXELS] of the navigation inset so CarPlay stops above the solid dock. */
    fun bottomPadding(navigationBarInset: Int, extraPixels: Int = EXTRA_PIXELS): Int =
        (navigationBarInset - extraPixels).coerceAtLeast(0)

    /** Scale the dock height from the activity window into the negotiated CarPlay canvas. */
    fun scaledDockInset(dockHeight: Int, activityHeight: Int, displayHeight: Int): Int {
        if (dockHeight <= 0 || activityHeight <= 0 || displayHeight <= 1) return 0
        return ((dockHeight.toLong() * displayHeight + activityHeight / 2L) / activityHeight)
            .toInt()
            .coerceIn(0, displayHeight - 1)
    }

    /** Keep at least the dock height clear of CarPlay controls. */
    fun reservedBottomInset(existingBottom: Int, dockInset: Int, displayHeight: Int): Int {
        if (displayHeight <= 1) return 0
        val reserved = maxOf(existingBottom, dockInset).coerceIn(0, displayHeight - 1)
        val safeHeight = displayHeight - reserved
        return if (safeHeight % 2 == 0) reserved else (reserved + 1).coerceAtMost(displayHeight - 1)
    }
}
