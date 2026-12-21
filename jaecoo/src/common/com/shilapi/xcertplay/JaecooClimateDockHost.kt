package com.shilapi.xcertplay

import android.app.Activity
import android.view.Gravity
import android.widget.FrameLayout

/** Attaches the climate bar to the J8 dock panel while the setting is on. */
object JaecooClimateDockHost {
    private var bar: JaecooClimateDockBar? = null

    fun sync(activity: Activity, enabled: Boolean, dockHeightPx: Int, night: Boolean) {
        if (!enabled) {
            hide()
            return
        }
        val host = JaecooDockPanel.host() ?: return
        val existing = bar
        if (existing != null && existing.parent === host) {
            val params = existing.layoutParams as? FrameLayout.LayoutParams
            if (params != null && params.height != dockHeightPx) {
                params.height = dockHeightPx
                existing.layoutParams = params
            }
            existing.applyNight(night)
            return
        }
        hide()
        val next = JaecooClimateDockBar(activity, night)
        host.addView(
            next,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                dockHeightPx.coerceAtLeast(1),
                Gravity.BOTTOM,
            ),
        )
        bar = next
    }

    fun applyNight(night: Boolean) {
        bar?.applyNight(night)
    }

    fun hide() {
        val view = bar ?: return
        bar = null
        view.release()
        (view.parent as? FrameLayout)?.removeView(view)
    }
}
