package com.shilapi.xcertplay.siri

import android.content.Context
import android.util.Log
import com.shilapi.xcertplay.hud.JaecooSettings

/**
 * Facade for continuous Siri wake on Jaecoo.
 *
 * Prefers on-device [SiriPhraseSpotter] (Vosk «привет сири» / hey siri) when the
 * model is on disk; otherwise keeps [DesayEnhancedSiri] until download finishes,
 * then switches. One mic owner at a time.
 */
object JaecooSiriWake {
    private const val TAG = "JePlay-SiriPhrase"

    private val lock = Any()
    private var app: Context? = null
    private var onVoiceActivation: ((Long) -> Boolean)? = null
    private var attached = false
    /** True while Vosk owns the mic; false while Desay (or idle) does. */
    private var usingVosk = false

    fun start(context: Context, onVoiceActivation: (Long) -> Boolean) {
        synchronized(lock) {
            this.onVoiceActivation = onVoiceActivation
            app = context.applicationContext
            attached = true
            if (!JaecooSettings.enhancedSiri(context.applicationContext)) {
                Log.i(TAG, "setting off; neither engine listening")
                stopEnginesLocked()
                return
            }
            // Kick native packs + Vosk model; Desay can still use OEM libs meanwhile.
            // Do not pass onReady when already ready — ensureDownloaded would
            // invoke it synchronously and deadlock on [lock].
            val appCtx = context.applicationContext
            if (!SiriNativeLibStore.isReady(appCtx)) {
                SiriNativeLibStore.ensureReady(appCtx) {
                    onNativesReady()
                }
            }
            if (!SiriPhraseModelStore.isReady(appCtx)) {
                SiriPhraseModelStore.ensureDownloaded(appCtx) { ready ->
                    if (ready) onModelReady()
                }
            }
            startPreferredLocked()
        }
    }

    fun stop() {
        synchronized(lock) {
            attached = false
            onVoiceActivation = null
            stopEnginesLocked()
            app = null
        }
    }

    fun applySetting(context: Context) {
        synchronized(lock) {
            app = context.applicationContext
            if (!JaecooSettings.enhancedSiri(context.applicationContext)) {
                stopEnginesLocked()
                return
            }
            val appCtx = context.applicationContext
            if (!SiriNativeLibStore.isReady(appCtx)) {
                SiriNativeLibStore.ensureReady(appCtx) {
                    onNativesReady()
                }
            }
            if (!SiriPhraseModelStore.isReady(appCtx)) {
                SiriPhraseModelStore.ensureDownloaded(appCtx) { ready ->
                    if (ready) onModelReady()
                }
            }
            if (!attached) return
            startPreferredLocked()
        }
    }

    fun onSpeechRecognitionStarted() {
        synchronized(lock) {
            if (usingVosk) {
                SiriPhraseSpotter.onSpeechRecognitionStarted()
            } else {
                DesayEnhancedSiri.onSpeechRecognitionStarted()
            }
        }
    }

    fun onSpeechRecognitionStopped() {
        synchronized(lock) {
            if (usingVosk) {
                SiriPhraseSpotter.onSpeechRecognitionStopped()
            } else {
                DesayEnhancedSiri.onSpeechRecognitionStopped()
            }
        }
    }

    fun statusLine(context: Context): String {
        val natives = SiriNativeLibStore.statusLine(context)
        val vosk = SiriPhraseModelStore.statusLine(context)
        val desay = DesayEnhancedSiri.statusLine(context)
        return "$natives; $vosk; desay=$desay"
    }

    private fun onNativesReady() {
        synchronized(lock) {
            if (!attached) return
            val ctx = app ?: return
            if (!JaecooSettings.enhancedSiri(ctx)) return
            if (!SiriNativeLibStore.isReady(ctx)) return
            Log.i(TAG, "native packs ready")
            DesayEnhancedSiriNative.resetLoadState()
            if (!SiriPhraseModelStore.isReady(ctx)) {
                SiriPhraseModelStore.ensureDownloaded(ctx) { ready ->
                    if (ready) onModelReady()
                }
            }
            startPreferredLocked()
        }
    }

    private fun onModelReady() {
        synchronized(lock) {
            if (!attached) return
            if (!JaecooSettings.enhancedSiri(app ?: return)) return
            if (!SiriPhraseModelStore.isReady(app ?: return)) return
            Log.i(TAG, "vosk model ready; switching from Desay fallback")
            startPreferredLocked()
        }
    }

    private fun startPreferredLocked() {
        val ctx = app ?: return
        val callback = onVoiceActivation ?: return
        if (!attached) return
        if (!JaecooSettings.enhancedSiri(ctx)) {
            stopEnginesLocked()
            return
        }
        val voskOk = SiriPhraseModelStore.isReady(ctx) &&
            SiriNativeLibStore.isPackReady(ctx, "vosk")
        if (voskOk) {
            if (!usingVosk) {
                Log.i(TAG, "engine=vosk")
                DesayEnhancedSiri.stop()
            }
            usingVosk = true
            SiriPhraseSpotter.start(ctx, callback)
        } else {
            if (usingVosk) {
                SiriPhraseSpotter.stop()
            }
            usingVosk = false
            Log.i(TAG, "engine=desay (vosk not ready)")
            DesayEnhancedSiri.start(ctx, callback)
        }
    }

    private fun stopEnginesLocked() {
        SiriPhraseSpotter.stop()
        DesayEnhancedSiri.stop()
        usingVosk = false
    }
}
