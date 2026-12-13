package com.shilapi.xcertplay

import android.app.Activity
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.lang.ref.WeakReference

/**
 * Shows the cluster waiting Presentation on display #2 before CarPlay stream 111 exists.
 *
 * Without a map window Desay/QNX still treat the well as openable; circle / area requests then
 * freeze the meter because JePlay has nothing attached and cannot answer. DriveLabs-style stub:
 * occupy the slot early with the same spinner [ClusterMapPresentation] already uses, announce
 * «карта есть», and let [JaecooClusterMeter] track WELL↔FULL until CarPlayHost takes over.
 */
internal object JaecooClusterPlaceholder {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var presentation: ClusterMapPresentation? = null
    private var host: WeakReference<Activity>? = null
    private var carPlayOwns = false
    private var displayListener: DisplayManager.DisplayListener? = null

    fun shouldShow(context: Context): Boolean {
        if (!AirPlayPersistence.loadClusterMapEnabled(context)) return false
        if (AdbClusterRouter.enabled(context)) return false
        // BYD DiLink 5.1 owns its own dual-layer path; this stub is Jaecoo/generic Presentation.
        if (DiLink51ClusterLayout.supported()) return false
        return true
    }

    /** Show (or keep) the waiting cluster map while [activity] is alive and CarPlay does not own it. */
    fun ensure(activity: Activity) {
        if (!shouldShow(activity)) {
            dismiss()
            return
        }
        if (carPlayOwns) return
        val shown = presentation
        if (shown != null && shown.isShowing && host?.get() === activity) return
        if (shown != null && shown.isShowing && host?.get() != null && host?.get() !== activity) {
            // Another home/host activity already holds the stub.
            return
        }
        val display = ClusterMapPresentation.findDisplay(activity) ?: run {
            watchDisplays(activity)
            return
        }
        stopWatching(activity)
        dismissOwned()
        JaecooClusterMeter.start(activity) { /* layout only until CarPlayHost rebinds */ }
        com.shilapi.xcertplay.hud.JaecooClusterNaviPresence.start(activity)
        JaecooDesayWheelGuard.ensure(activity)
        val theme = DiLink51ClusterLayout.theme(activity)
        val next = ClusterMapPresentation(activity, display, theme) { /* no stream yet */ }
        next.setOnDismissListener {
            JaecooClusterMeter.detach(next)
            if (presentation === next) {
                presentation = null
                host = null
            }
        }
        try {
            next.show()
            presentation = next
            host = WeakReference(activity)
            JaecooClusterMeter.attach(next, forCarPlay = false)
            Log.i(ClusterMapPresentation.TAG, "cluster placeholder shown display=${display.displayId} name=${display.name}")
        } catch (error: RuntimeException) {
            Log.w(ClusterMapPresentation.TAG, "cluster placeholder failed", error)
            presentation = null
            host = null
        }
    }

    /** CarPlayHost now owns the cluster Presentation — drop the stub without clearing «карта есть». */
    fun onCarPlayClusterShown() {
        carPlayOwns = true
        stopWatching(host?.get())
        val stub = presentation ?: run {
            host = null
            return
        }
        presentation = null
        host = null
        // Detach only this stub; CarPlayHost attaches its own Presentation next.
        JaecooClusterMeter.detach(stub)
        runCatching { stub.dismiss() }
    }

    /** CarPlayHost released the cluster; [activity] may re-show the stub. */
    fun onCarPlayClusterGone(activity: Activity? = null) {
        carPlayOwns = false
        if (activity != null) ensure(activity)
    }

    fun dismiss() {
        stopWatching(host?.get())
        dismissOwned()
    }

    /** Drop the stub only when [activity] still owns it (e.g. DiPlayActivity.onDestroy). */
    fun dismissIfHost(activity: Activity) {
        if (host?.get() === activity) dismiss()
    }

    fun isShowing(): Boolean = presentation?.isShowing == true

    private fun dismissOwned() {
        val stub = presentation ?: return
        presentation = null
        host = null
        JaecooClusterMeter.detach(stub)
        runCatching { stub.dismiss() }
    }

    private fun watchDisplays(activity: Activity) {
        if (displayListener != null) return
        val manager = activity.getSystemService(DisplayManager::class.java) ?: return
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {
                mainHandler.post { retryEnsure() }
            }
            override fun onDisplayChanged(displayId: Int) {
                mainHandler.post { retryEnsure() }
            }
            override fun onDisplayRemoved(displayId: Int) = Unit
        }
        displayListener = listener
        host = WeakReference(activity)
        manager.registerDisplayListener(listener, mainHandler)
    }

    private fun stopWatching(context: Context?) {
        val listener = displayListener ?: return
        displayListener = null
        val ctx = context ?: host?.get() ?: return
        ctx.getSystemService(DisplayManager::class.java)?.unregisterDisplayListener(listener)
    }

    private fun retryEnsure() {
        if (carPlayOwns) return
        val activity = host?.get() ?: return
        if (activity.isFinishing || activity.isDestroyed) return
        if (ClusterMapPresentation.findDisplay(activity) == null) return
        ensure(activity)
    }
}
