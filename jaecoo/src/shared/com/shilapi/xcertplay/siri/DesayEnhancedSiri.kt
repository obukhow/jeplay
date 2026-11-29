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
     * Cabin array used by `com.desaysv.ivi.vds.carstate` on this HU
     * (`dumpsys audio`: MIC 8ch @ 16 kHz, channel mask 0x3FC).
     */
    private const val CABIN_CHANNEL_INDEX_MASK = 0x3FC
    private const val CABIN_CHANNEL_COUNT = 8

    private val handler = Handler(Looper.getMainLooper())
    private val lock = Any()
    private val capturing = AtomicBoolean(false)

    private var app: Context? = null
    private var onVoiceActivation: ((Long) -> Boolean)? = null
    private var controller: EnhanceSiriController? = null
    private var recordThread: Thread? = null
    private var engineRunning = false
    private var attached = false

    private val detectionCallback = VoiceDetectionCallback { sampleIndex ->
        Log.i(TAG, "wake word sampleIndex=$sampleIndex")
        val callback = synchronized(lock) { onVoiceActivation }
        val sent = runCatching { callback?.invoke(sampleIndex) == true }.getOrDefault(false)
        Log.i(TAG, "voice activation sent=$sent sampleIndex=$sampleIndex")
        // Free the mic so CarPlay speech-recognition uplink can open.
        handler.post {
            synchronized(lock) { stopEngineLocked(restartLater = true) }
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
        recordThread = null
        val c = controller
        if (engineRunning && c != null) {
            runCatching { c.stopEnhancedSiri() }
                .onFailure { Log.w(TAG, "stopEnhancedSiri failed", it) }
        }
        engineRunning = false
        if (restartLater && attached) {
            handler.removeCallbacksAndMessages(null)
            handler.postDelayed({
                synchronized(lock) {
                    if (attached && JaecooSettings.enhancedSiri(app ?: return@synchronized)) {
                        startEngineLocked()
                    }
                }
            }, RESTART_AFTER_DETECT_MILLIS)
        }
    }

    private fun startCaptureLocked(engine: EnhanceSiriController) {
        if (capturing.getAndSet(true)) return
        val samplesPerFrame = SAMPLE_RATE * FRAME_MILLIS / 1000
        val monoFrameBytes = samplesPerFrame * 2
        // Prefer the cabin 8ch MIC array (Alice / carstate). Mono VOICE_RECOGNITION
        // opens a different input that stays active but never hears "Hey Siri".
        val opened = openCabinArrayRecorder(samplesPerFrame)
            ?: openMonoRecorder(MediaRecorder.AudioSource.MIC, monoFrameBytes)?.let {
                CaptureSetup(it, channelCount = 1, label = "MIC-mono")
            }
            ?: openMonoRecorder(MediaRecorder.AudioSource.VOICE_RECOGNITION, monoFrameBytes)?.let {
                CaptureSetup(it, channelCount = 1, label = "VOICE_RECOGNITION-mono")
            }
        if (opened == null) {
            Log.w(TAG, "AudioRecord init failed")
            capturing.set(false)
            return
        }
        val recorder = opened.recorder
        val channels = opened.channelCount
        val interleaveFrameBytes = samplesPerFrame * channels * 2
        Log.i(
            TAG,
            "AudioRecord source=${recorder.audioSource} rate=$SAMPLE_RATE " +
                "channels=$channels via=${opened.label}",
        )
        val thread = Thread({
            val interleaved = ByteArray(interleaveFrameBytes)
            val mono = if (channels == 1) interleaved else ByteArray(monoFrameBytes)
            var frames = 0
            var peak = 0
            try {
                recorder.startRecording()
                while (capturing.get()) {
                    val read = recorder.read(interleaved, 0, interleaved.size)
                    if (read > 0) {
                        val monoBytes = if (channels == 1) {
                            read
                        } else {
                            downmixToMono(interleaved, read, channels, mono)
                        }
                        val feed = if (channels == 1) interleaved else mono
                        engine.inputData(feed, monoBytes)
                        peak = maxOf(peak, pcmPeak(feed, monoBytes))
                        frames++
                        // ~2 s at 20 ms frames — confirm the mic is not silent.
                        if (frames % 100 == 0) {
                            val silenced = clientSilenced(recorder)
                            Log.i(
                                TAG,
                                "capture peak=$peak frames=$frames via=${opened.label} " +
                                    "silenced=$silenced",
                            )
                            peak = 0
                        }
                    } else if (read < 0) {
                        Log.w(TAG, "AudioRecord read error=$read")
                        break
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "capture ended: ${t.message}")
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                capturing.set(false)
            }
        }, "jeplay-enhanced-siri")
        recordThread = thread
        thread.start()
    }

    private data class CaptureSetup(
        val recorder: AudioRecord,
        val channelCount: Int,
        val label: String,
    )

    /** 8ch cabin MIC via channel-index mask 0x3FC — same path as carstate wake. */
    private fun openCabinArrayRecorder(samplesPerFrame: Int): CaptureSetup? {
        val frameBytes = samplesPerFrame * CABIN_CHANNEL_COUNT * 2
        val format = runCatching {
            AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setEncoding(ENCODING)
                .setChannelIndexMask(CABIN_CHANNEL_INDEX_MASK)
                .build()
        }.getOrNull() ?: return null
        val bufferSize = frameBytes * 8
        val recorder = runCatching {
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.MIC)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferSize)
                .build()
        }.getOrNull()
        if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder?.release()
            Log.i(TAG, "cabin 8ch MIC unavailable; falling back to mono")
            return null
        }
        return CaptureSetup(recorder, channelCount = CABIN_CHANNEL_COUNT, label = "MIC-8ch")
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

    /**
     * Pick the loudest cabin channel per frame (wake is usually on one mic),
     * write mono PCM16 into [out], return byte count.
     */
    private fun downmixToMono(
        interleaved: ByteArray,
        length: Int,
        channels: Int,
        out: ByteArray,
    ): Int {
        val frameSamples = length / (channels * 2)
        var outIndex = 0
        var inIndex = 0
        repeat(frameSamples) {
            var bestAbs = -1
            var bestLo = 0
            var bestHi = 0
            var ch = 0
            while (ch < channels && inIndex + 1 < length) {
                val lo = interleaved[inIndex].toInt() and 0xff
                val hi = interleaved[inIndex + 1].toInt()
                val sample = ((hi shl 8) or lo).toShort().toInt()
                val abs = if (sample < 0) -sample else sample
                if (abs > bestAbs) {
                    bestAbs = abs
                    bestLo = interleaved[inIndex].toInt()
                    bestHi = interleaved[inIndex + 1].toInt()
                }
                inIndex += 2
                ch++
            }
            if (outIndex + 1 < out.size) {
                out[outIndex] = bestLo.toByte()
                out[outIndex + 1] = bestHi.toByte()
                outIndex += 2
            }
        }
        return outIndex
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
