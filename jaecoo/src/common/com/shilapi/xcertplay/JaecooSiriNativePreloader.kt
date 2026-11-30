package com.shilapi.xcertplay

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.shilapi.xcertplay.host.R
import com.shilapi.xcertplay.hud.JaecooSettings
import com.shilapi.xcertplay.siri.JaecooSiriWake
import com.shilapi.xcertplay.siri.SiriNativeLibStore
import com.shilapi.xcertplay.siri.SiriPhraseModelStore

/**
 * Themed progress dialog while Hey Siri natives (+ speech model) download.
 * Call from the home activity when the setting is on and packs are missing.
 */
object JaecooSiriNativePreloader {
    private const val TAG = "JePlay-SiriNative"
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var dialogShowing = false

    /**
     * If Hey Siri is enabled and natives/model are not ready, starts the download
     * and shows a themed non-cancelable progress dialog on [activity].
     */
    fun maybeStart(activity: Activity) {
        val app = activity.applicationContext
        if (!JaecooSettings.enhancedSiri(app)) return
        if (SiriNativeLibStore.isReady(app) && SiriPhraseModelStore.isReady(app)) return
        if (dialogShowing) {
            ensureInBackground(app)
            return
        }
        dialogShowing = true
        val dialogCtx = activity.appDialogContext()
        val messageView = TextView(dialogCtx).apply {
            setText(R.string.siri_native_preload_message)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            val attrs = dialogCtx.theme.obtainStyledAttributes(
                intArrayOf(android.R.attr.textColorSecondary),
            )
            try {
                setTextColor(attrs.getColor(0, 0xFF888888.toInt()))
            } finally {
                attrs.recycle()
            }
        }
        val dialog = buildProgressDialog(activity, messageView)
        runCatching { dialog.show() }
            .onFailure {
                dialogShowing = false
                Log.w(TAG, "preload dialog failed: ${it.message}")
                ensureInBackground(app)
                return
            }
        runPipeline(activity, dialog, messageView)
    }

    /** Download without UI — setting toggle / wake start. */
    fun ensureInBackground(context: Context, onReady: (() -> Unit)? = null) {
        val app = context.applicationContext
        if (!JaecooSettings.enhancedSiri(app)) return
        if (SiriNativeLibStore.isReady(app)) {
            SiriPhraseModelStore.ensureDownloaded(app) { ready ->
                if (ready) {
                    onReady?.invoke()
                    main.post { JaecooSiriWake.applySetting(app) }
                }
            }
            return
        }
        SiriNativeLibStore.ensureReady(app) { nativesOk ->
            if (!nativesOk) return@ensureReady
            SiriPhraseModelStore.ensureDownloaded(app) { ready ->
                if (ready) {
                    onReady?.invoke()
                    main.post { JaecooSiriWake.applySetting(app) }
                }
            }
        }
    }

    private fun runPipeline(
        activity: Activity,
        dialog: AlertDialog,
        messageView: TextView,
    ) {
        val app = activity.applicationContext
        fun finishOk() {
            main.post {
                runCatching { dialog.dismiss() }
                dialogShowing = false
                Log.i(TAG, "siri packs ready")
                JaecooSiriWake.applySetting(app)
            }
        }
        fun finishFail() {
            main.post {
                runCatching { dialog.dismiss() }
                dialogShowing = false
                Log.w(TAG, "siri download failed")
                showFailure(activity)
            }
        }

        if (SiriNativeLibStore.isReady(app)) {
            main.post { messageView.setText(R.string.siri_native_preload_model) }
            SiriPhraseModelStore.ensureDownloaded(app) { ready ->
                if (ready) finishOk() else finishFail()
            }
            return
        }

        SiriNativeLibStore.ensureReady(app) { nativesOk ->
            if (!nativesOk) {
                finishFail()
                return@ensureReady
            }
            main.post { messageView.setText(R.string.siri_native_preload_model) }
            SiriPhraseModelStore.ensureDownloaded(app) { ready ->
                if (ready) finishOk() else finishFail()
            }
        }
    }

    private fun buildProgressDialog(activity: Activity, messageView: TextView): AlertDialog {
        val density = activity.resources.displayMetrics.density
        val pad = (24 * density).toInt()
        val accent = TypedValue().let { tv ->
            activity.appDialogContext().theme.resolveAttribute(android.R.attr.colorAccent, tv, true)
            tv.data
        }
        val content = LinearLayout(activity.appDialogContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (8 * density).toInt(), pad, (4 * density).toInt())
            gravity = Gravity.CENTER_HORIZONTAL
            addView(
                messageView,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
            addView(
                ProgressBar(
                    activity.appDialogContext(),
                    null,
                    android.R.attr.progressBarStyleHorizontal,
                ).apply {
                    isIndeterminate = true
                    progressTintList = ColorStateList.valueOf(accent)
                    indeterminateTintList = ColorStateList.valueOf(accent)
                    minimumHeight = (6 * density).toInt()
                },
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    topMargin = (16 * density).toInt()
                },
            )
        }
        return activity.appDialogBuilder()
            .setTitle(R.string.siri_native_preload_title)
            .setView(content)
            .setCancelable(false)
            .create()
    }

    private fun showFailure(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        runCatching {
            activity.appDialogBuilder()
                .setTitle(R.string.siri_native_preload_title)
                .setMessage(R.string.siri_native_preload_failed)
                .setPositiveButton(R.string.siri_native_preload_retry) { _, _ ->
                    maybeStart(activity)
                }
                .setNegativeButton(R.string.close, null)
                .show()
        }
    }
}
