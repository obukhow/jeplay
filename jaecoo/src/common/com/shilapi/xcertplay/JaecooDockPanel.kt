package com.shilapi.xcertplay

import android.app.Activity
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout

/**
 * J8 firmware clips a normal activity at the climate dock (y=610) even when the
 * views are 720 px tall. An activity panel window is not clipped: it can be
 * 1920×720, the dock stays above it, and activity dialogs stay above the panel.
 * A TYPE_APPLICATION_OVERLAY also draws under the dock, but it covers dialogs.
 */
object JaecooDockPanel {
    private const val TAG = "DiPlay-DockPanel"

    private var panel: FrameLayout? = null
    private var hosted: View? = null

    val shown: Boolean get() = panel != null

    fun host(): FrameLayout? = panel

    fun sync(activity: Activity, content: View?, enabled: Boolean) {
        if (content == null) return
        if (enabled) show(activity, content) else hide(activity, content)
    }

    fun hide(activity: Activity, content: View?) {
        val root = panel ?: return
        val view = hosted ?: content
        panel = null
        hosted = null
        if (view != null && view.parent === root) root.removeView(view)
        runCatching {
            activity.getSystemService(WindowManager::class.java)?.removeViewImmediate(root)
        }
        if (view != null && view.parent == null) {
            val host = activity.findViewById<ViewGroup>(android.R.id.content)
            host?.addView(
                view,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
        }
        Log.i(TAG, "panel hidden")
    }

    @Suppress("DEPRECATION")
    private fun show(activity: Activity, content: View) {
        if (activity.isFinishing) return
        val token = activity.window.decorView.windowToken
        if (token == null) {
            activity.window.decorView.post { if (!activity.isFinishing) show(activity, content) }
            return
        }
        val metrics = DisplayMetrics()
        activity.windowManager.defaultDisplay.getRealMetrics(metrics)
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        if (width <= 0 || height <= 0) return
        val existing = panel
        if (existing != null && hosted === content && content.parent === existing) {
            val params = existing.layoutParams as? WindowManager.LayoutParams
            if (params != null && (params.width != width || params.height != height)) {
                params.width = width
                params.height = height
                runCatching {
                    activity.getSystemService(WindowManager::class.java)?.updateViewLayout(existing, params)
                }
            }
            return
        }
        if (existing != null) hide(activity, hosted)
        val parent = content.parent as? ViewGroup ?: return
        parent.removeView(content)
        val root = FrameLayout(activity).apply {
            setBackgroundColor(Color.BLACK)
            addView(
                content,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
        }
        val params = WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_PANEL,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.token = token
            title = "DiPlay dock panel"
            if (Build.VERSION.SDK_INT >= 30) {
                fitInsetsTypes = 0
                fitInsetsSides = 0
            }
        }
        try {
            activity.getSystemService(WindowManager::class.java).addView(root, params)
            panel = root
            hosted = content
            Log.i(TAG, "panel shown ${width}x$height")
        } catch (error: RuntimeException) {
            Log.w(TAG, "panel failed", error)
            root.removeView(content)
            if (content.parent == null) parent.addView(content)
        }
    }
}
