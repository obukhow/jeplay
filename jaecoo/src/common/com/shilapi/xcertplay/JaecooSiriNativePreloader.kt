package com.shilapi.xcertplay

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.shilapi.xcertplay.host.R
import com.shilapi.xcertplay.hud.JaecooSettings
import com.shilapi.xcertplay.siri.JaecooSiriWake
import com.shilapi.xcertplay.siri.SiriNativeLibStore
import com.shilapi.xcertplay.siri.SiriPhraseModelStore
import java.lang.ref.WeakReference

/**
 * Background Hey Siri natives (+ speech model) download with a small corner chip
 * (bottom-left) plus an optional Settings status row. Call [maybeStart] from the
 * home activity; call [reattach] after [Activity.setContentView] so re-renders
 * keep the chip; call [bindSettingsStatus] from the Siri settings card.
 */
object JaecooSiriNativePreloader {
    private const val TAG = "JePlay-SiriNative"
    private const val CHIP_TAG = "jeplay-siri-preload-chip"
    private val main = Handler(Looper.getMainLooper())

    private enum class Phase { IDLE, NATIVES, MODEL, FAILED }

    @Volatile
    private var phase = Phase.IDLE

    private var activityRef: WeakReference<Activity>? = null
    private var messageView: TextView? = null
    private var progressView: ProgressBar? = null
    private var settingsLabelRef: WeakReference<TextView>? = null
    private var settingsSpinnerRef: WeakReference<ProgressBar>? = null

    /**
     * If Hey Siri is enabled and natives/model are not ready, starts the download
     * and shows a non-blocking corner chip on [activity].
     */
    fun maybeStart(activity: Activity) {
        val app = activity.applicationContext
        if (!JaecooSettings.enhancedSiri(app)) return
        if (SiriNativeLibStore.isReady(app) && SiriPhraseModelStore.isReady(app)) {
            clearChip(activity)
            phase = Phase.IDLE
            refreshSettingsStatus(activity)
            return
        }
        activityRef = WeakReference(activity)
        if (phase == Phase.NATIVES || phase == Phase.MODEL) {
            reattach(activity)
            return
        }
        if (phase == Phase.FAILED) {
            // Keep the retry chip; user can tap it. Still ensure a quiet retry path.
            reattach(activity)
            return
        }
        phase = if (SiriNativeLibStore.isReady(app)) Phase.MODEL else Phase.NATIVES
        showChip(activity, downloading = true)
        runPipeline(app)
    }

    /** Re-add the chip after activity content is rebuilt (Settings render). */
    fun reattach(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        activityRef = WeakReference(activity)
        if (phase == Phase.IDLE) {
            refreshSettingsStatus(activity)
            return
        }
        showChip(activity, downloading = phase != Phase.FAILED)
        refreshSettingsStatus(activity)
    }

    /**
     * Wire the Settings card status row (label + spinner under the download button).
     * Survives only until the next Settings re-render — call again from the card builder.
     */
    fun bindSettingsStatus(label: TextView, spinner: ProgressBar) {
        settingsLabelRef = WeakReference(label)
        settingsSpinnerRef = WeakReference(spinner)
        activityRef?.get()?.let { refreshSettingsStatus(it) }
            ?: run {
                // No activity yet — still paint from current phase/packs using the label's context.
                paintSettingsStatus(label.context, label, spinner)
            }
    }

    enum class DownloadRequest {
        ALREADY_READY,
        IN_PROGRESS,
        STARTED,
    }

    /**
     * Settings button: (re)start natives + model download with the corner chip.
     * Works even when the Hey Siri toggle is off, so components can be fetched
     * before enabling listen. Resets a previous failure.
     */
    fun requestDownload(activity: Activity): DownloadRequest {
        val app = activity.applicationContext
        activityRef = WeakReference(activity)
        if (SiriNativeLibStore.isReady(app) && SiriPhraseModelStore.isReady(app)) {
            clearChip(activity)
            phase = Phase.IDLE
            refreshSettingsStatus(activity)
            return DownloadRequest.ALREADY_READY
        }
        if (phase == Phase.NATIVES || phase == Phase.MODEL) {
            reattach(activity)
            return DownloadRequest.IN_PROGRESS
        }
        phase = if (SiriNativeLibStore.isReady(app)) Phase.MODEL else Phase.NATIVES
        showChip(activity, downloading = true)
        refreshSettingsStatus(activity)
        runPipeline(app)
        return DownloadRequest.STARTED
    }

    /** Download without UI — setting toggle / wake start. */
    fun ensureInBackground(context: Context, onReady: (() -> Unit)? = null) {
        val app = context.applicationContext
        if (!JaecooSettings.enhancedSiri(app)) return
        if (SiriNativeLibStore.isReady(app) && SiriPhraseModelStore.isReady(app)) {
            onReady?.invoke()
            return
        }
        val activity = activityRef?.get()?.takeUnless { it.isFinishing || it.isDestroyed }
        if (activity != null && phase == Phase.IDLE) {
            // Prefer the corner chip when the home activity is alive.
            maybeStart(activity)
            return
        }
        if (SiriNativeLibStore.isReady(app)) {
            phase = Phase.MODEL
            SiriPhraseModelStore.ensureDownloaded(app) { ready ->
                finishBackground(app, ready, onReady)
            }
            return
        }
        phase = Phase.NATIVES
        SiriNativeLibStore.ensureReady(app) { nativesOk ->
            if (!nativesOk) {
                finishBackground(app, false, onReady)
                return@ensureReady
            }
            phase = Phase.MODEL
            main.post { activityRef?.get()?.let { updateChipMessage(it, model = true) } }
            SiriPhraseModelStore.ensureDownloaded(app) { ready ->
                finishBackground(app, ready, onReady)
            }
        }
    }

    private fun finishBackground(app: Context, ready: Boolean, onReady: (() -> Unit)?) {
        if (ready) {
            phase = Phase.IDLE
            onReady?.invoke()
            main.post {
                activityRef?.get()?.let {
                    clearChip(it)
                    refreshSettingsStatus(it)
                } ?: refreshSettingsStatus(app)
                JaecooSiriWake.applySetting(app)
            }
        } else {
            phase = Phase.FAILED
            main.post {
                activityRef?.get()?.let {
                    showChip(it, downloading = false)
                    refreshSettingsStatus(it)
                } ?: refreshSettingsStatus(app)
            }
        }
    }

    private fun runPipeline(app: Context) {
        fun finishOk() {
            phase = Phase.IDLE
            main.post {
                activityRef?.get()?.let {
                    clearChip(it)
                    refreshSettingsStatus(it)
                } ?: refreshSettingsStatus(app)
                Log.i(TAG, "siri packs ready")
                JaecooSiriWake.applySetting(app)
            }
        }
        fun finishFail() {
            phase = Phase.FAILED
            main.post {
                Log.w(TAG, "siri download failed")
                activityRef?.get()?.let {
                    showChip(it, downloading = false)
                    refreshSettingsStatus(it)
                } ?: refreshSettingsStatus(app)
            }
        }

        if (SiriNativeLibStore.isReady(app)) {
            phase = Phase.MODEL
            main.post {
                activityRef?.get()?.let {
                    updateChipMessage(it, model = true)
                    refreshSettingsStatus(it)
                }
            }
            SiriPhraseModelStore.ensureDownloaded(app) { ready ->
                if (ready) finishOk() else finishFail()
            }
            return
        }

        phase = Phase.NATIVES
        SiriNativeLibStore.ensureReady(app) { nativesOk ->
            if (!nativesOk) {
                finishFail()
                return@ensureReady
            }
            phase = Phase.MODEL
            main.post {
                activityRef?.get()?.let {
                    updateChipMessage(it, model = true)
                    refreshSettingsStatus(it)
                }
            }
            SiriPhraseModelStore.ensureDownloaded(app) { ready ->
                if (ready) finishOk() else finishFail()
            }
        }
    }

    private fun showChip(activity: Activity, downloading: Boolean) {
        if (activity.isFinishing || activity.isDestroyed) return
        val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val existing = content.findViewWithTag<View>(CHIP_TAG)
        if (existing != null) {
            bindChip(existing, activity, downloading)
            existing.bringToFront()
            return
        }
        val density = activity.resources.displayMetrics.density
        val night = (activity as? AppAppearanceOwner)?.currentAppNight
            ?: activity.resolveAppNightNow()
        val palette = DiPlayPalette.of(night)
        val padH = (14 * density).toInt()
        val padV = (10 * density).toInt()
        val gap = (10 * density).toInt()
        val margin = (16 * density).toInt()

        val spinner = ProgressBar(activity).apply {
            isIndeterminate = true
            indeterminateTintList = ColorStateList.valueOf(palette.accent)
            val size = (18 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size)
        }
        val label = TextView(activity).apply {
            setTextColor(palette.primaryText)
            textSize = 13f
            maxLines = 2
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padH, padV, padH, padV)
            background = GradientDrawable().apply {
                cornerRadius = 14 * density
                setColor(palette.surface)
                setStroke((1 * density).toInt().coerceAtLeast(1), palette.outline)
            }
            elevation = 12 * density
            translationZ = 12 * density
            tag = CHIP_TAG
            addView(spinner)
            addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = gap
            })
            isClickable = true
            isFocusable = true
        }
        messageView = label
        progressView = spinner
        // Bottom-left: bottom-right sits under the climate / system chrome on Jaecoo.
        content.addView(
            row,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.START,
            ).apply {
                width = (280 * density).toInt()
                setMargins(margin, margin, margin, margin)
            },
        )
        row.bringToFront()
        bindChip(row, activity, downloading)
    }

    private fun bindChip(chip: View, activity: Activity, downloading: Boolean) {
        val label = messageView ?: (chip as? ViewGroup)?.let { group ->
            (0 until group.childCount).map { group.getChildAt(it) }.firstOrNull { it is TextView } as? TextView
        }
        val spinner = progressView ?: (chip as? ViewGroup)?.let { group ->
            (0 until group.childCount).map { group.getChildAt(it) }.firstOrNull { it is ProgressBar } as? ProgressBar
        }
        messageView = label
        progressView = spinner
        spinner?.visibility = if (downloading) View.VISIBLE else View.GONE
        if (downloading) {
            updateChipMessage(activity, model = phase == Phase.MODEL)
            chip.setOnClickListener(null)
            chip.isClickable = false
        } else {
            label?.text = failureMessage(activity)
            chip.isClickable = true
            chip.setOnClickListener {
                phase = Phase.IDLE
                requestDownload(activity)
            }
        }
        refreshSettingsStatus(activity)
    }

    private fun failureMessage(context: Context): String {
        val detail = SiriPhraseModelStore.lastError
            ?: SiriNativeLibStore.lastError
        val base = context.getString(R.string.siri_native_preload_chip_failed)
        return if (detail.isNullOrBlank()) base else "$base\n$detail"
    }

    private fun updateChipMessage(activity: Activity, model: Boolean) {
        messageView?.setText(
            if (model) R.string.siri_native_preload_chip_model
            else R.string.siri_native_preload_chip,
        )
    }

    private fun clearChip(activity: Activity) {
        val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        content.findViewWithTag<View>(CHIP_TAG)?.let { content.removeView(it) }
        messageView = null
        progressView = null
    }

    private fun refreshSettingsStatus(context: Context) {
        val label = settingsLabelRef?.get()
        val spinner = settingsSpinnerRef?.get()
        if (label == null && spinner == null) return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            paintSettingsStatus(context, label, spinner)
        } else {
            main.post { paintSettingsStatus(context, label, spinner) }
        }
    }

    private fun paintSettingsStatus(
        context: Context,
        label: TextView?,
        spinner: ProgressBar?,
    ) {
        val app = context.applicationContext
        val ready = SiriNativeLibStore.isReady(app) && SiriPhraseModelStore.isReady(app)
        val downloading = phase == Phase.NATIVES || phase == Phase.MODEL
        when {
            downloading -> {
                spinner?.visibility = View.VISIBLE
                label?.visibility = View.VISIBLE
                label?.setText(
                    if (phase == Phase.MODEL) R.string.siri_native_preload_chip_model
                    else R.string.siri_native_preload_chip,
                )
            }
            phase == Phase.FAILED -> {
                spinner?.visibility = View.GONE
                label?.visibility = View.VISIBLE
                label?.text = failureMessage(context)
            }
            ready -> {
                spinner?.visibility = View.GONE
                label?.visibility = View.VISIBLE
                label?.setText(R.string.settings_jaecoo_siri_download_ready)
            }
            else -> {
                spinner?.visibility = View.GONE
                label?.visibility = View.VISIBLE
                label?.setText(R.string.settings_jaecoo_siri_download_missing)
            }
        }
    }
}
