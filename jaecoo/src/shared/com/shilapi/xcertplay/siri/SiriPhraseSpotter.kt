package com.shilapi.xcertplay.siri

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.shilapi.xcertplay.hud.JaecooSettings
import org.vosk.Model
import org.vosk.Recognizer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Always-on MIC phrase spotter for «привет сири» / hey siri via Vosk grammar.
 *
 * On hit: same mic-release → settle → [onVoiceActivation] handoff as
 * [DesayEnhancedSiri] (button Siri 2→3). Coordinates with CarPlay
 * speechrecognition start/stop so wake does not steal the uplink.
 */
object SiriPhraseSpotter {
    private const val TAG = "JePlay-SiriPhrase"

    private const val SAMPLE_RATE = 16_000
    private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
    private const val FRAME_MILLIS = 20
    private const val MIC_RELEASE_SETTLE_MS = 500L
    private const val RESTART_IF_NO_SIRI_MIC_MS = 3_500L
    private const val RESTART_AFTER_SIRI_MIC_MS = 400L
    private const val SILENT_FAILOVER_FRAMES = 100 // ~2 s at 20 ms

    private val handler = Handler(Looper.getMainLooper())
    private val lock = Any()
    private val capturing = AtomicBoolean(false)

    private var app: Context? = null
    private var onVoiceActivation: ((Long) -> Boolean)? = null
    private var model: Model? = null
    private var recordThread: Thread? = null
    private var engineRunning = false
    private var attached = false
    private var awaitingSiriMic = false
    private var siriMicActive = false
    private var firedThisUtterance = false

    fun available(context: Context): Boolean =
        SiriPhraseModelStore.isReady(context.applicationContext)

    fun statusLine(context: Context): String =
        SiriPhraseModelStore.statusLine(context.applicationContext)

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
            if (!SiriPhraseModelStore.isReady(context.applicationContext)) {
                Log.i(TAG, "model not ready; not listening")
                stopEngineLocked(restartLater = false)
                return
            }
            startEngineLocked()
        }
    }

    fun stop() {
        synchronized(lock) {
            attached = false
            onVoiceActivation = null
            awaitingSiriMic = false
            siriMicActive = false
            handler.removeCallbacksAndMessages(null)
            stopEngineLocked(restartLater = false)
            closeModelLocked()
            app = null
        }
    }

    fun applySetting(context: Context) {
        synchronized(lock) {
            app = context.applicationContext
            if (!attached) return
            if (JaecooSettings.enhancedSiri(context.applicationContext) &&
                SiriPhraseModelStore.isReady(context.applicationContext)
            ) {
                startEngineLocked()
            } else {
                stopEngineLocked(restartLater = false)
            }
        }
    }

    fun onSpeechRecognitionStarted() {
        synchronized(lock) {
            siriMicActive = true
            awaitingSiriMic = true
            handler.removeCallbacks(fallbackRestartRunnable)
            if (engineRunning || capturing.get()) {
                Log.i(TAG, "speechrecognition uplink started; releasing wake mic")
                beginReleaseForSiriLocked(clearHandler = false)
            } else {
                Log.i(TAG, "speechrecognition uplink started; wake already idle")
            }
        }
    }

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
            val ctx = app ?: return@synchronized
            if (JaecooSettings.enhancedSiri(ctx) && SiriPhraseModelStore.isReady(ctx)) {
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
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "RECORD_AUDIO missing")
            return
        }
        if (!SiriPhraseModelStore.isReady(ctx)) {
            Log.w(TAG, "model missing")
            return
        }
        if (!SiriNativeLibStore.ensureVoskLoaded(ctx)) {
            Log.w(TAG, "libvosk.so not loaded")
            return
        }
        val path = SiriPhraseModelStore.modelDir(ctx).absolutePath
        val nextModel = model ?: runCatching {
            Model(path).also { model = it }
        }.getOrElse {
            Log.w(TAG, "failed to open Vosk model at $path", it)
            return
        }
        engineRunning = true
        startCaptureLocked(nextModel)
        Log.i(TAG, "listening grammar=${SiriPhraseMatcher.GRAMMAR_JSON}")
    }

    private fun startCaptureLocked(voskModel: Model) {
        if (capturing.getAndSet(true)) return
        firedThisUtterance = false
        val samplesPerFrame = SAMPLE_RATE * FRAME_MILLIS / 1000
        val monoFrameBytes = samplesPerFrame * 2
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
                    val heard = runCapture(voskModel, recorder, monoFrameBytes, label)
                    if (heard || !capturing.get()) return@Thread
                    Log.w(TAG, "capture silent via=$label; trying next source")
                }
                Log.w(TAG, "all capture sources silent or unavailable")
            } catch (t: Throwable) {
                Log.w(TAG, "capture ended: ${t.message}")
            } finally {
                capturing.set(false)
                synchronized(lock) {
                    if (recordThread === Thread.currentThread()) {
                        recordThread = null
                    }
                }
            }
        }, "vosk-siri-capture")
        recordThread = thread
        thread.start()
    }

    /**
     * Feeds Vosk until stopped, read error, phrase hit, or silent failover.
     * @return true if any non-zero PCM was seen (keep this source / stop failover).
     */
    private fun runCapture(
        voskModel: Model,
        recorder: AudioRecord,
        frameBytes: Int,
        label: String,
    ): Boolean {
        val buffer = ByteArray(frameBytes)
        var frames = 0
        var peak = 0
        var heard = false
        var silentStreak = 0
        var recognizer: Recognizer? = null
        try {
            recognizer = Recognizer(
                voskModel,
                SAMPLE_RATE.toFloat(),
                SiriPhraseMatcher.GRAMMAR_JSON,
            )
            recorder.startRecording()
            while (capturing.get()) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read > 0) {
                    val framePeak = pcmPeak(buffer, read)
                    peak = maxOf(peak, framePeak)
                    if (framePeak > 0) {
                        heard = true
                        silentStreak = 0
                    } else if (!heard) {
                        silentStreak++
                        if (silentStreak >= SILENT_FAILOVER_FRAMES) {
                            Log.w(TAG, "capture peak=0 for $silentStreak frames via=$label")
                            break
                        }
                    }
                    val accepted = recognizer.acceptWaveForm(buffer, read)
                    val json = if (accepted) {
                        firedThisUtterance = false
                        recognizer.result
                    } else {
                        recognizer.partialResult
                    }
                    val text = SiriPhraseMatcher.extractHeard(json)
                    if (!firedThisUtterance && SiriPhraseMatcher.matches(text)) {
                        firedThisUtterance = true
                        Log.i(TAG, "phrase hit heard=\"$text\" via=$label")
                        val callback: ((Long) -> Boolean)?
                        val captureThread: Thread?
                        synchronized(lock) {
                            callback = onVoiceActivation
                            captureThread = beginReleaseForSiriLocked()
                        }
                        handler.post {
                            finishReleaseAndOpenSiri(captureThread, callback)
                        }
                        return true
                    }
                    frames++
                    if (frames % 100 == 0) {
                        Log.i(TAG, "capture peak=$peak frames=$frames via=$label")
                        peak = 0
                    }
                } else if (read < 0) {
                    Log.w(TAG, "AudioRecord read error=$read via=$label")
                    break
                }
            }
        } finally {
            runCatching { recognizer?.close() }
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
        }
        return heard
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

    private fun pcmPeak(buffer: ByteArray, length: Int): Int {
        var peak = 0
        var i = 0
        while (i + 1 < length) {
            val sample =
                ((buffer[i].toInt() and 0xff) or (buffer[i + 1].toInt() shl 8)).toShort().toInt()
            val abs = if (sample < 0) -sample else sample
            if (abs > peak) peak = abs
            i += 2
        }
        return peak
    }

    private fun beginReleaseForSiriLocked(clearHandler: Boolean = true): Thread? {
        capturing.set(false)
        val thread = recordThread
        recordThread = null
        engineRunning = false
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
    ) {
        if (captureThread != null && captureThread.isAlive) {
            val joined =
                runCatching { captureThread.join(2_000) }.isSuccess && !captureThread.isAlive
            Log.i(TAG, "mic released for Siri uplink joined=$joined")
        } else {
            Log.i(TAG, "mic released for Siri uplink (capture already done)")
        }
        handler.postDelayed({
            val sent = runCatching { callback?.invoke(0L) == true }.getOrDefault(false)
            Log.i(TAG, "siri open after mic release sent=$sent")
            synchronized(lock) {
                if (!attached) return@synchronized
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
                val ctx = app ?: return@synchronized
                if (attached && !siriMicActive && !awaitingSiriMic &&
                    JaecooSettings.enhancedSiri(ctx) &&
                    SiriPhraseModelStore.isReady(ctx)
                ) {
                    startEngineLocked()
                }
            }
        }, delayMs)
    }

    private fun stopEngineLocked(restartLater: Boolean) {
        capturing.set(false)
        val thread = recordThread
        recordThread = null
        engineRunning = false
        if (thread != null && thread !== Thread.currentThread()) {
            runCatching { thread.join(500) }
        }
        if (restartLater && attached) {
            scheduleRestartLocked(RESTART_AFTER_SIRI_MIC_MS)
        }
    }

    private fun closeModelLocked() {
        runCatching { model?.close() }
        model = null
    }
}
