package com.shilapi.xcertplay.hud

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/**
 * Resolves a launchable OEM climate Activity for side-panel embed.
 * Pref override [JaecooSettings.climateOemComponent] wins; otherwise the first
 * installed candidate package with a MAIN/LAUNCHER (or exported) activity.
 */
object ClimateOemResolver {
    data class OemTarget(
        val component: ComponentName,
        val source: String,
    )

    /** Packages known from Jaecoo system.img; Activity class filled at resolve time. */
    val CANDIDATE_PACKAGES = listOf(
        "com.desaysv.svhvac",
        "com.android.car.hvac",
    )

    fun resolve(context: Context): OemTarget? {
        parseComponent(JaecooSettings.climateOemComponent(context))?.let { forced ->
            if (isLaunchable(context, forced)) {
                return OemTarget(forced, "pref")
            }
        }
        val pm = context.packageManager
        for (pkg in CANDIDATE_PACKAGES) {
            if (!packageInstalled(pm, pkg)) continue
            resolveLaunchActivity(pm, pkg)?.let { component ->
                if (isLaunchable(context, component)) {
                    return OemTarget(component, pkg)
                }
            }
        }
        return null
    }

    fun launchIntent(target: OemTarget): Intent =
        Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(target.component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun parseComponent(flat: String?): ComponentName? {
        val value = flat?.trim().orEmpty()
        if (value.isEmpty()) return null
        return ComponentName.unflattenFromString(value)
            ?: value.split('/').takeIf { it.size == 2 }?.let { (pkg, cls) ->
                val className = if (cls.startsWith('.')) pkg + cls else cls
                ComponentName(pkg, className)
            }
    }

    private fun packageInstalled(pm: PackageManager, pkg: String): Boolean =
        try {
            pm.getPackageInfo(pkg, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }

    private fun resolveLaunchActivity(pm: PackageManager, pkg: String): ComponentName? {
        val launch = pm.getLaunchIntentForPackage(pkg)?.component
        if (launch != null) return launch
        return try {
            @Suppress("DEPRECATION")
            val info = pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES)
            info.activities
                ?.firstOrNull { it.exported }
                ?.let { ComponentName(pkg, it.name) }
        } catch (_: Exception) {
            null
        }
    }

    private fun isLaunchable(context: Context, component: ComponentName): Boolean {
        val intent = Intent().setComponent(component)
        return try {
            context.packageManager.resolveActivity(intent, 0) != null
        } catch (_: Exception) {
            false
        }
    }
}
