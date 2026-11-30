package com.shilapi.xcertplay

import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.View
import android.widget.FrameLayout
import com.shilapi.xcertplay.hud.ClimateOemResolver

/**
 * Phase 1: host an OEM climate Activity inside the side panel via ActivityView
 * (reflection — class is system/hidden on many Automotive builds).
 * Returns false when ActivityView is missing or startActivity fails; caller shows Phase 2 UI.
 */
class ClimateOemEmbedView(context: Context) : FrameLayout(context) {
    private var activityView: Any? = null
    private var started = false
    var status: String = "idle"
        private set

    fun tryEmbed(target: ClimateOemResolver.OemTarget): Boolean {
        release()
        val created = createActivityView() ?: run {
            status = "no-ActivityView"
            Log.i(TAG, "ActivityView unavailable; OEM embed skipped")
            return false
        }
        activityView = created
        val view = created as? View ?: run {
            status = "ActivityView-not-View"
            release()
            return false
        }
        removeAllViews()
        addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        val intent = ClimateOemResolver.launchIntent(target)
        return try {
            startOnActivityView(created, intent)
            started = true
            status = "embedded:${target.component.flattenToShortString()}"
            Log.i(TAG, "OEM climate embedded: ${target.component} (${target.source})")
            true
        } catch (e: Exception) {
            status = "start-failed:${e.javaClass.simpleName}"
            Log.w(TAG, "OEM embed startActivity failed: ${e.message}")
            release()
            false
        }
    }

    fun release() {
        val av = activityView
        activityView = null
        started = false
        removeAllViews()
        if (av == null) return
        try {
            av.javaClass.methods.firstOrNull {
                it.name == "release" && it.parameterTypes.isEmpty()
            }?.invoke(av)
        } catch (e: Exception) {
            Log.w(TAG, "ActivityView.release: ${e.message}")
        }
    }

    override fun onDetachedFromWindow() {
        release()
        super.onDetachedFromWindow()
    }

    private fun createActivityView(): Any? {
        val clazz = try {
            Class.forName("android.app.ActivityView")
        } catch (_: ClassNotFoundException) {
            return null
        }
        val constructors = clazz.constructors
        for (ctor in constructors) {
            try {
                when (ctor.parameterTypes.size) {
                    1 -> if (Context::class.java.isAssignableFrom(ctor.parameterTypes[0])) {
                        return ctor.newInstance(context)
                    }
                    2 -> if (Context::class.java.isAssignableFrom(ctor.parameterTypes[0])) {
                        // (Context, AttributeSet?) — pass null attrs
                        return ctor.newInstance(context, null)
                    }
                }
            } catch (_: Exception) {
                // try next
            }
        }
        return null
    }

    private fun startOnActivityView(activityView: Any, intent: Intent) {
        val methods = activityView.javaClass.methods.filter { it.name == "startActivity" }
        val withIntent = methods.firstOrNull {
            it.parameterTypes.size == 1 && Intent::class.java.isAssignableFrom(it.parameterTypes[0])
        }
        if (withIntent != null) {
            withIntent.invoke(activityView, intent)
            return
        }
        val withUser = methods.firstOrNull { it.parameterTypes.size == 2 }
        if (withUser != null) {
            withUser.invoke(activityView, intent, android.os.UserHandle.getUserHandleForUid(0))
            return
        }
        throw IllegalStateException("ActivityView.startActivity not found")
    }

    companion object {
        private const val TAG = "DiPlay-ClimateEmbed"
    }
}
