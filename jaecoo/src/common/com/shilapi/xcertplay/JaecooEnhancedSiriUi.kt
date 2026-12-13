package com.shilapi.xcertplay

import android.app.Activity
import android.content.Context
import com.shilapi.xcertplay.host.R
import com.shilapi.xcertplay.hud.JaecooSettings
import com.shilapi.xcertplay.siri.JaecooSiriWake

/**
 * Settings helpers for continuous Siri wake on Jaecoo. Keeps the thick copy and
 * apply path in the jaecoo tree; [DiPlayActivity] owns the Switch row.
 */
object JaecooEnhancedSiriUi {
    fun title(context: Context): String =
        context.getString(R.string.settings_jaecoo_enhanced_siri)

    fun description(context: Context): String = buildString {
        append(context.getString(R.string.settings_jaecoo_enhanced_siri_description))
        append('\n')
        append(JaecooSiriWake.statusLine(context))
    }

    fun downloadButtonTitle(context: Context): String =
        context.getString(R.string.settings_jaecoo_siri_download_components)

    fun enabled(context: Context): Boolean = JaecooSettings.enhancedSiri(context)

    fun setEnabled(context: Context, enabled: Boolean) {
        JaecooSettings.setEnhancedSiri(context, enabled)
        if (enabled) {
            JaecooSiriNativePreloader.ensureInBackground(context)
        }
        JaecooSiriWake.applySetting(context)
    }

    /** Starts (or retries) the voice-recognition pack download; returns a toast line. */
    fun downloadComponents(activity: Activity): String =
        when (JaecooSiriNativePreloader.requestDownload(activity)) {
            JaecooSiriNativePreloader.DownloadRequest.ALREADY_READY ->
                activity.getString(R.string.settings_jaecoo_siri_download_ready)
            JaecooSiriNativePreloader.DownloadRequest.IN_PROGRESS ->
                activity.getString(R.string.settings_jaecoo_siri_download_in_progress)
            JaecooSiriNativePreloader.DownloadRequest.STARTED ->
                activity.getString(R.string.settings_jaecoo_siri_download_started)
        }
}
