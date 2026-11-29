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
 * [onVoiceActivation] (CarPlay `siriAction = 4` + sample index).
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
    private const val RESTART_AFTER_DETECT_MILLIS = 20_000L

    /**
     * Wait after releasing our AudioRecord before opening Siri.
     * Without this, CarPlay speechrecognition opens on a dead path
     * (`peakDbfs=-90`); the wheel button works because our mic is already free.
     */
    private const val MIC_RELEASE_SETTLE_MS = 400L

    /**
     * If a capture path stays silent this long, try the next source.
     * On this HU the carstate 8ch MIC array opens but feeds zeros to apps;
     * cabin wake (Alice / VR spotter) uses plain mono [MediaRecorder.AudioSource.MIC].
     */
    private const val SILENT_FAILOVER_FRAMES = 100 // ~2 s at 20 ms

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

    private val detectionCallback = VoiceDetectionCallback { sampleIndex ->
        Log.i(TAG, "wake word sampleIndex=$sampleIndex")
        val callback = synchronized(lock) { onVoiceActivation }
        // Free AudioRecord *before* opening Siri. Opening first left the
        // speechrecognition uplink at peakDbfs=-90 while the wheel path worked.
        releaseMicForSiri()
        handler.postDelayed({
            val sent = runCatching { callback?.invoke(sampleIndex) == true }.getOrDefault(false)
            Log.i(TAG, "siri open after mic release sent=$sent sampleIndex=$sampleIndex")
        }, MIC_RELEASE_SETTLE_MS)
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

    private fun startEngineLocked() {
        val ctx = app ?: return
        if (engineRunning) return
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
        // Join outside callers that already hold [lock] only when not on capture thread.
        if (thread != null && thread !== Thread.currentThread()) {
            // Best-effort; stop() path can afford a short wait.
            runCatching { thread.join(500) }
        }
        if (restartLater && attached) {
            scheduleRestartLocked()
        }
    }

    /**
     * Stops capture + MVW and joins the record thread so AudioRecord is released
     * before CarPlay opens speechrecognition. Safe from the MVW callback thread.
     */
    private fun releaseMicForSiri() {
        val thread = synchronized(lock) {
            capturing.set(false)
            val t = recordThread
            recordThread = null
            val c = controller
            if (engineRunning && c != null) {
                runCatching { c.stopEnhancedSiri() }
                    .onFailure { Log.w(TAG, "stopEnhancedSiri failed", it) }
                engineRunning = false
            }
            // Next start must new up the JNI controller — reuse after 40010 never wakes.
            recreateController = true
            if (attached) scheduleRestartLocked()
            t
        }
        if (thread != null && thread !== Thread.currentThread()) {
            val joined = runCatching { thread.join(1_500) }.isSuccess && !thread.isAlive
            Log.i(TAG, "mic released for Siri uplink joined=$joined")
        } else {
            Log.i(TAG, "mic release requested (no capture thread)")
        }
    }

    private fun scheduleRestartLocked() {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({
            synchronized(lock) {
                if (attached && JaecooSettings.enhancedSiri(app ?: return@synchronized)) {
                    startEngineLocked()
                }
            }
        }, RESTART_AFTER_DETECT_MILLIS)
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
     * Feeds [engine] until stopped, read error, or [SILENT_FAILOVER_FRAMES] of peak=0.
     * @return true if any non-zero PCM was seen (keep this source).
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
                    if (framePeak > 0) {
                        heard = true
                        silentStreak = 0
                    } else if (!heard) {
                        silentStreak++
                        if (silentStreak >= SILENT_FAILOVER_FRAMES) {
                            Log.w(TAG, "capture peak=0 for ${silentStreak} frames via=$label")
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
