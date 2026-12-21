package com.shilapi.xcertplay

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log

/**
 * Best-effort hide of the Desay climate dock while JePlay draws its own bar.
 * WindowInsetsController is the primary path; these OEM hooks help on firmware
 * that keeps the SystemUI navigation window even after the app hides the bar.
 */
object JaecooOemDockPolicy {
    private const val TAG = "DiPlay-OemDock"
    private const val POLICY_CONTROL = "policy_control"
    private const val POLICY_CONTROL_AUTO = "policy_control_auto"
    private const val HIDE_NAV_SETTING = "com.desaysv.launcher.hideNavigationBar"
    private const val POLICY_HIDE_NAV = "immersive.navigation=*"
    private const val SYSTEMUI_SERVICE = "com.android.systemui/.service.SVSystemUIService"
    private const val EXTRA_THIRD = "EXT_THIRD_KEY"
    private const val THIRD_IN = "com.android.systemui.ThirdApp.In"
    private const val THIRD_OUT = "com.android.systemui.ThirdApp.Out"

    fun apply(context: Context, hide: Boolean) {
        runCatching {
            val cr = context.contentResolver
            if (hide) {
                Settings.Global.putString(cr, POLICY_CONTROL, POLICY_HIDE_NAV)
                Settings.Global.putString(cr, POLICY_CONTROL_AUTO, POLICY_HIDE_NAV)
                Settings.System.putInt(cr, HIDE_NAV_SETTING, 1)
                notifyThirdApp(context, entering = true)
            } else {
                val current = Settings.Global.getString(cr, POLICY_CONTROL)
                if (current == POLICY_HIDE_NAV || current.isNullOrBlank()) {
                    Settings.Global.putString(cr, POLICY_CONTROL, null)
                    Settings.Global.putString(cr, POLICY_CONTROL_AUTO, null)
                }
                Settings.System.putInt(cr, HIDE_NAV_SETTING, 0)
                notifyThirdApp(context, entering = false)
            }
        }.onFailure {
            Log.w(TAG, "OEM dock policy update failed", it)
        }
    }

    private fun notifyThirdApp(context: Context, entering: Boolean) {
        val intent = Intent().setComponent(ComponentName.unflattenFromString(SYSTEMUI_SERVICE))
            .putExtra(EXTRA_THIRD, if (entering) THIRD_IN else THIRD_OUT)
        runCatching { context.startService(intent) }
            .onFailure { Log.w(TAG, "ThirdApp notify failed", it) }
    }
}
