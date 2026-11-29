package com.shilapi.xcertplay.siri

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.desaysv.enhancesiri.EnhanceSiriController
import com.desaysv.enhancesiri.VoiceDetectionCallback
import com.shilapi.xcertplay.hud.JaecooSettings
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Jaecoo continuous "Hey Siri" via the OEM Desay Enhanced Siri stack.
 *
 * While CarPlay is attached and the setting is on: capture PCM, feed
 * [EnhanceSiriController.inputData], and on wake-word fire
 * [onVoiceActivation] (CarPlay button Siri 2→3 after mic release).
 *
 * Models stay on the head unit ([DesayEnhancedSiriNative.MODEL_PATHS]);
 * natives come from the APK jniLibs folder or OEM system paths.
 */
object DesayEnhancedSiri {
    private const val TAG = "JePlay-EnhanceSiri"

    /** OEM [CommonType.VoiceActivationMode.KEYWORD]. */
    const val MODE_KEYWORD = 1

    /** iFlytek MVW expects 16 kHz mono PCM16 — same as Desay AUXIN wake path. */
    private const val SAMPLE_RATE = 16_000
    private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
    private const val FRAME_MILLIS = 20

    /**
     * Wait after [AudioRecord] is fully released before opening Siri.
     * Opening while our wake capture still holds MIC leaves speechrecognition silent.
     */
    private const val MIC_RELEASE_SETTLE_MS = 500L

    /**
     * If the phone never opens a speechrecognition uplink after wake (dismissed /
     * ignored), resume listening. When uplink does start, restart happens on stop
     * instead — no fixed 20 s dead time.
     */
    private const val RESTART_IF_NO_SIRI_MIC_MS = 3_500L

    /** Brief pause after Siri uplink ends before grabbing MIC for the next wake. */
    private const val RESTART_AFTER_SIRI_MIC_MS = 400L

    /**
     * If a capture path stays this quiet, try the next source.
     * peak=1 is HAL noise floor on this HU, not real speech — treat as silent.
     */
    private const val SILENT_FAILOVER_FRAMES = 100 // ~2 s at 20 ms
    private const val HEARD_PEAK_MIN = 64

    private val handler = Handler(Looper.getMainLooper())
    private val lock = Any()
    private val capturing = AtomicBoolean(false)

    private var app: Context? = null
    private var onVoiceActivation: ((Long) -> Boolean)? = null
    private var controller: EnhanceSiriController? = null
    private var recordThread: Thread? = null
    private var engineRunning = false
    private var attached = false
    /** After a wake, stop/start alone leaves MVW soft-exhausted (msg 40010); recreate. */
    private var recreateController = false
    /** Wake fired; waiting for CarPlay speechrecognition start/stop (or fallback). */
    private var awaitingSiriMic = false
    private var siriMicActive = false

    private val detectionCallback = VoiceDetectionCallback { sampleIndex ->
        Log.i(TAG, "wake word sampleIndex=$sampleIndex")
        val callback: ((Long) -> Boolean)?
        val captureThread: Thread?
        synchronized(lock) {
            callback = onVoiceActivation
            captureThread = beginReleaseForSiriLocked()
        }
        // Always finish release + open Siri on the main handler so we can join the
        // capture thread (JNI may invoke this from that same thread during inputData).
        handler.post {
            finishReleaseAndOpenSiri(captureThread, callback, sampleIndex)
        }
    }

    fun available(context: Context): Boolean {
        DesayEnhancedSiriNative.ensureLoaded(context.applicationContext)
        return DesayEnhancedSiriNative.isLoaded() && DesayEnhancedSiriNative.modelsAvailable()
    }

    fun statusLine(context: Context): String {
        DesayEnhancedSiriNative.ensureLoaded(context.applicationContext)
        val models = DesayEnhancedSiriNative.findModelPath() ?: "missing"
        return "natives=${DesayEnhancedSiriNative.loadDetail()}; models=$models"
    }

    /**
     * Starts listening when CarPlay is attached and the setting is on.
     * Safe to call repeatedly; [onVoiceActivation] may run on the capture thread.
     */
    fun start(context: Context, onVoiceActivation: (Long) -> Boolean) {
        synchronized(lock) {
            this.onVoiceActivation = onVoiceActivation
            app = context.applicationContext
            attached = true
            if (!JaecooSettings.enhancedSiri(context.applicationContext)) {
                Log.i(TAG, "setting off; not listening")
                stopEngineLocked(restartLater = false)
                return
            }
            startEngineLocked()
        }
    }

    /** Stops listening when CarPlay ends. */
    fun stop() {
        synchronized(lock) {
            attached = false
            onVoiceActivation = null
            awaitingSiriMic = false
            siriMicActive = false
            handler.removeCallbacksAndMessages(null)
            stopEngineLocked(restartLater = false)
            app = null
        }
    }

    /** Re-reads the setting; call after the toggle changes while CarPlay is up. */
    fun applySetting(context: Context) {
        synchronized(lock) {
            app = context.applicationContext
            if (!attached) return
            if (JaecooSettings.enhancedSiri(context.applicationContext)) {
                startEngineLocked()
            } else {
                stopEngineLocked(restartLater = false)
            }
        }
    }

    /**
     * CarPlay opened the speechrecognition uplink (Siri is listening).
     * Drop wake capture so it cannot starve the uplink (wheel button or Hey Siri).
     */
    fun onSpeechRecognitionStarted() {
        synchronized(lock) {
            siriMicActive = true
            awaitingSiriMic = true
            handler.removeCallbacks(fallbackRestartRunnable)
            if (engineRunning || capturing.get()) {
                Log.i(TAG, "speechrecognition uplink started; releasing wake mic")
                // Do not clearHandler — a Hey Siri open may still be posted.
                beginReleaseForSiriLocked(clearHandler = false)
            } else {
                Log.i(TAG, "speechrecognition uplink started; wake already idle")
            }
        }
    }

    /**
     * CarPlay closed speechrecognition. Resume Hey Siri promptly (no 20 s wait).
     */
    fun onSpeechRecognitionStopped() {
        synchronized(lock) {
            val wasActive = siriMicActive || awaitingSiriMic
            siriMicActive = false
            awaitingSiriMic = false
            handler.removeCallbacks(fallbackRestartRunnable)
            if (!wasActive || !attached) return
            Log.i(TAG, "speechrecognition uplink ended; restarting wake soon")
            scheduleRestartLocked(RESTART_AFTER_SIRI_MIC_MS)
        }
    }

    private val fallbackRestartRunnable = Runnable {
        synchronized(lock) {
            if (!attached || siriMicActive) return@synchronized
            if (!awaitingSiriMic) return@synchronized
            awaitingSiriMic = false
            Log.i(TAG, "no speechrecognition uplink after wake; restarting listen")
            if (JaecooSettings.enhancedSiri(app ?: return@synchronized)) {
                startEngineLocked()
            }
        }
    }

    private fun startEngineLocked() {
        val ctx = app ?: return
        if (engineRunning) return
        if (awaitingSiriMic || siriMicActive) {
            Log.i(TAG, "skip start; Siri mic handoff in progress")
            return
        }
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "RECORD_AUDIO missing")
            return
        }
        if (!DesayEnhancedSiriNative.ensureLoaded(ctx)) {
            Log.w(TAG, "natives unavailable: ${DesayEnhancedSiriNative.loadDetail()}")
            return
        }
        val modelPath = DesayEnhancedSiriNative.findModelPath()
        if (modelPath == null) {
            Log.w(TAG, "MVW models missing at ${DesayEnhancedSiriNative.MODEL_PATHS}")
            return
        }
        if (recreateController) {
            Log.i(TAG, "recreating EnhanceSiriController after wake")
            controller = null
            recreateController = false
        }
        val next = controller ?: EnhanceSiriController(detectionCallback).also {
            it.markNativesReady()
            it.init()
            controller = it
        }
        val language = wakeLanguage(ctx, modelPath)
        runCatching {
            next.startEnhancedSiri(language, MODE_KEYWORD, modelPath)
        }.onFailure {
            Log.w(TAG, "startEnhancedSiri failed", it)
            return
        }
        engineRunning = true
        startCaptureLocked(next)
        Log.i(TAG, "listening language=$language models=$modelPath")
    }

    private fun stopEngineLocked(restartLater: Boolean) {
        capturing.set(false)
        val thread = recordThread
        recordThread = null
        val c = controller
        if (engineRunning && c != null) {
            runCatching { c.stopEnhancedSiri() }
                .onFailure { Log.w(TAG, "stopEnhancedSiri failed", it) }
        }
        engineRunning = false
        if (thread != null && thread !== Thread.currentThread()) {
            runCatching { thread.join(500) }
        }
        if (restartLater && attached) {
            scheduleRestartLocked(RESTART_AFTER_SIRI_MIC_MS)
        }
    }

    /**
     * Stops MVW + capture without joining (may run on the capture thread).
     * @return the capture thread to join from another thread.
     */
    private fun beginReleaseForSiriLocked(clearHandler: Boolean = true): Thread? {
        capturing.set(false)
        val thread = recordThread
        recordThread = null
        val c = controller
        if (engineRunning && c != null) {
            runCatching { c.stopEnhancedSiri() }
                .onFailure { Log.w(TAG, "stopEnhancedSiri failed", it) }
            engineRunning = false
        }
        recreateController = true
        awaitingSiriMic = true
        if (clearHandler) {
            siriMicActive = false
            handler.removeCallbacksAndMessages(null)
        }
        return thread
    }

    private fun finishReleaseAndOpenSiri(
        captureThread: Thread?,
        callback: ((Long) -> Boolean)?,
        sampleIndex: Long,
    ) {
        if (captureThread != null && captureThread.isAlive) {
            val joined = runCatching { captureThread.join(2_000) }.isSuccess && !captureThread.isAlive
            Log.i(TAG, "mic released for Siri uplink joined=$joined")
        } else {
            Log.i(TAG, "mic released for Siri uplink (capture already done)")
        }
        handler.postDelayed({
            val sent = runCatching { callback?.invoke(sampleIndex) == true }.getOrDefault(false)
            Log.i(TAG, "siri open after mic release sent=$sent sampleIndex=$sampleIndex")
            synchronized(lock) {
                if (!attached) return@synchronized
                // Resume wake if the phone never takes the mic (wheel-free open failed, etc.).
                handler.removeCallbacks(fallbackRestartRunnable)
                handler.postDelayed(fallbackRestartRunnable, RESTART_IF_NO_SIRI_MIC_MS)
            }
        }, MIC_RELEASE_SETTLE_MS)
    }

    private fun scheduleRestartLocked(delayMs: Long) {
        handler.removeCallbacks(fallbackRestartRunnable)
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({
            synchronized(lock) {
                if (attached && !siriMicActive && !awaitingSiriMic &&
                    JaecooSettings.enhancedSiri(app ?: return@synchronized)
                ) {
                    startEngineLocked()
                }
            }
        }, delayMs)
    }

    private fun startCaptureLocked(engine: EnhanceSiriController) {
        if (capturing.getAndSet(true)) return
        val samplesPerFrame = SAMPLE_RATE * FRAME_MILLIS / 1000
        val monoFrameBytes = samplesPerFrame * 2
        // Same order as cabin VR wake on this HU: mono MIC first, then VOICE_RECOGNITION.
        val sources = listOf(
            MediaRecorder.AudioSource.MIC to "MIC-mono",
            MediaRecorder.AudioSource.VOICE_RECOGNITION to "VOICE_RECOGNITION-mono",
        )
        val thread = Thread({
            try {
                for ((source, label) in sources) {
                    if (!capturing.get()) return@Thread
                    val recorder = openMonoRecorder(source, monoFrameBytes) ?: continue
                    Log.i(
                        TAG,
                        "AudioRecord source=${recorder.audioSource} rate=$SAMPLE_RATE " +
                            "channels=1 via=$label",
                    )
                    val heard = runCapture(engine, recorder, monoFrameBytes, label)
                    if (heard || !capturing.get()) return@Thread
                    Log.w(TAG, "capture silent via=$label; trying next source")
                }
                Log.w(TAG, "all capture sources silent or unavailable")
            } catch (t: Throwable) {
                Log.w(TAG, "capture ended: ${t.message}")
            } finally {
                capturing.set(false)
            }
        }, "jeplay-enhanced-siri")
        recordThread = thread
        thread.start()
    }

    /**
     * Feeds [engine] until stopped, read error, or [SILENT_FAILOVER_FRAMES] below [HEARD_PEAK_MIN].
     * @return true if any real PCM was seen (keep this source).
     */
    private fun runCapture(
        engine: EnhanceSiriController,
        recorder: AudioRecord,
        frameBytes: Int,
        label: String,
    ): Boolean {
        val buffer = ByteArray(frameBytes)
        var frames = 0
        var peak = 0
        var heard = false
        var silentStreak = 0
        try {
            recorder.startRecording()
            while (capturing.get()) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read > 0) {
                    engine.inputData(buffer, read)
                    val framePeak = pcmPeak(buffer, read)
                    peak = maxOf(peak, framePeak)
                    if (framePeak >= HEARD_PEAK_MIN) {
                        heard = true
                        silentStreak = 0
                    } else if (!heard) {
                        silentStreak++
                        if (silentStreak >= SILENT_FAILOVER_FRAMES) {
                            Log.w(
                                TAG,
                                "capture peak<$HEARD_PEAK_MIN for $silentStreak frames via=$label",
                            )
                            break
                        }
                    }
                    frames++
                    if (frames % 100 == 0) {
                        Log.i(
                            TAG,
                            "capture peak=$peak frames=$frames via=$label " +
                                "silenced=${clientSilenced(recorder)}",
                        )
                        peak = 0
                    }
                } else if (read < 0) {
                    Log.w(TAG, "AudioRecord read error=$read via=$label")
                    break
                }
            }
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
        }
        return heard
    }

    private fun clientSilenced(recorder: AudioRecord): Boolean? {
        if (Build.VERSION.SDK_INT < 29) return null
        return runCatching {
            recorder.activeRecordingConfiguration?.isClientSilenced
        }.getOrNull()
    }

    private fun openMonoRecorder(source: Int, monoFrameBytes: Int): AudioRecord? {
        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            ENCODING,
        )
        if (minBuffer <= 0) return null
        val bufferSize = maxOf(minBuffer * 2, monoFrameBytes * 4)
        val next = runCatching {
            AudioRecord(source, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, ENCODING, bufferSize)
        }.getOrNull()
        if (next == null || next.state != AudioRecord.STATE_INITIALIZED) {
            next?.release()
            return null
        }
        return next
    }

    /** Max abs PCM16 sample in the frame — rough mic-level check. */
    private fun pcmPeak(buffer: ByteArray, length: Int): Int {
        var peak = 0
        var i = 0
        while (i + 1 < length) {
            val sample = ((buffer[i].toInt() and 0xff) or (buffer[i + 1].toInt() shl 8)).toShort().toInt()
            val abs = if (sample < 0) -sample else sample
            if (abs > peak) peak = abs
            i += 2
        }
        return peak
    }

    /**
     * Language code for [EnhanceSiriController.startEnhancedSiri].
     *
     * Jaecoo firmware checked so far only ships [ResEnglishSiri] under FirstRes
     * (Hey Siri). Prefer a locale match when that Res* folder exists; otherwise
     * fall back to en-US so wake-word still starts.
     */
    internal fun wakeLanguage(
        context: Context,
        modelPath: String? = DesayEnhancedSiriNative.findModelPath(),
    ): String {
        val preferred = when (
            context.resources.configuration.locales[0]?.language
                ?: Locale.getDefault().language
        ) {
            "ru" -> "ru-RU"
            "zh" -> "zh-CN"
            else -> "en-US"
        }
        if (modelPath == null) return "en-US"
        if (hasLanguageRes(modelPath, preferred)) return preferred
        if (preferred != "en-US" && hasLanguageRes(modelPath, "en-US")) {
            Log.i(TAG, "no Res* for $preferred under $modelPath; using en-US")
            return "en-US"
        }
        return preferred
    }

    /** OEM layout: FirstRes/ResEnglishSiri, ResChineseSiri, … */
    internal fun hasLanguageRes(modelPath: String, language: String): Boolean {
        val folder = when (language) {
            "en-US" -> "ResEnglishSiri"
            "ru-RU" -> "ResRussianSiri"
            "zh-CN" -> "ResChineseSiri"
            else -> return false
        }
        return java.io.File(modelPath, folder).isDirectory
    }
}
