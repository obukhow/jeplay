package com.shilapi.xcertplay

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.shilapi.xcertplay.host.R
import com.shilapi.xcertplay.hud.JaecooSettings
import com.shilapi.xcertplay.siri.JaecooSiriWake
import com.shilapi.xcertplay.siri.SiriNativeLibStore
import com.shilapi.xcertplay.siri.SiriPhraseModelStore

/**
 * Shows a one-shot progress dialog while [SiriNativeLibStore] downloads Hey Siri
 * natives. Call from the home activity when the setting is on and packs are missing.
 */
object JaecooSiriNativePreloader {
    private const val TAG = "JePlay-SiriNative"
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var dialogShowing = false

    /**
     * If Hey Siri is enabled and natives are not ready, starts the download and
     * shows a non-cancelable progress dialog on [activity]. No-op when ready.
     */
    fun maybeStart(activity: Activity) {
        val app = activity.applicationContext
        if (!JaecooSettings.enhancedSiri(app)) return
        if (SiriNativeLibStore.isReady(app)) {
            SiriPhraseModelStore.ensureDownloaded(app)
            return
        }
        if (dialogShowing) {
            SiriNativeLibStore.ensureReady(app)
            return
        }
        dialogShowing = true
        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.siri_native_preload_title)
            .setMessage(R.string.siri_native_preload_message)
            .setCancelable(false)
            .create()
        runCatching { dialog.show() }
            .onFailure {
                dialogShowing = false
                Log.w(TAG, "preload dialog failed: ${it.message}")
            }
        SiriNativeLibStore.ensureReady(app) { ready ->
            main.post {
                runCatching { dialog.dismiss() }
                dialogShowing = false
                if (ready) {
                    Log.i(TAG, "natives ready; kicking model download")
                    SiriPhraseModelStore.ensureDownloaded(app)
                    JaecooSiriWake.applySetting(app)
                } else {
                    Log.w(TAG, "natives still missing after download")
                    showFailure(activity)
                }
            }
        }
    }

    /** Download without UI — setting toggle / wake start. */
    fun ensureInBackground(context: Context, onReady: (() -> Unit)? = null) {
        val app = context.applicationContext
        if (!JaecooSettings.enhancedSiri(app)) return
        if (SiriNativeLibStore.isReady(app)) {
            SiriPhraseModelStore.ensureDownloaded(app, onReady)
            return
        }
        SiriNativeLibStore.ensureReady(app) { ready ->
            if (!ready) return@ensureReady
            SiriPhraseModelStore.ensureDownloaded(app, onReady)
            main.post { JaecooSiriWake.applySetting(app) }
        }
    }

    private fun showFailure(activity: Activity) {
        if (activity.isFinishing) return
        runCatching {
            AlertDialog.Builder(activity)
                .setTitle(R.string.siri_native_preload_title)
                .setMessage(R.string.siri_native_preload_failed)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }
    }
}
