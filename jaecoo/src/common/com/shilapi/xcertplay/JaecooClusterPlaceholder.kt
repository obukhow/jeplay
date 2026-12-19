package com.shilapi.xcertplay

import android.app.Activity
import android.content.Context
import android.util.Log

/**
 * Pre-CarPlay cluster prep (meter and CarLan listeners) **without** a Presentation on
 * display #2.
 *
 * HARD: a stub Presentation on the cluster is what drivers see as “map opened” when the
 * steering circle switches QNX to the navi slot while a trip counter (or other widget) was
 * selected. Do not put a window on the cluster until CarPlayHost attaches a real map.
 *
 * Presence must not claim «карта есть» here either — see [JaecooClusterMapPolicy].
 */
internal object JaecooClusterPlaceholder {
    private var carPlayOwns = false

    fun shouldShow(context: Context): Boolean {
        if (!AirPlayPersistence.loadClusterMapEnabled(context)) return false
        if (AdbClusterRouter.enabled(context)) return false
        if (DiLink51ClusterLayout.supported()) return false
        return true
    }

    /** Listen before CarPlay connects, without claiming the map. */
    fun ensure(activity: Activity) {
        if (!shouldShow(activity)) return
        if (carPlayOwns) return
        JaecooClusterMeter.start(activity) { /* layout only until CarPlayHost rebinds */ }
        Log.i(ClusterMapPresentation.TAG, "cluster placeholder: meter/CarLan ready (no Presentation)")
    }

    fun onCarPlayClusterShown() {
        carPlayOwns = true
    }

    fun onCarPlayClusterGone(activity: Activity? = null) {
        carPlayOwns = false
        if (activity != null) ensure(activity)
    }

    fun dismiss() {
        if (!carPlayOwns) JaecooClusterMeter.stop()
    }

    fun dismissIfHost(activity: Activity) = Unit

    fun isShowing(): Boolean = false
}
