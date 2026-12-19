package com.shilapi.xcertplay.siri

import android.content.Context
import android.util.Log
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipInputStream
import kotlin.concurrent.thread

/**
 * Downloads and keeps the on-device Vosk Russian small model for
 * [SiriPhraseSpotter]. ~45 MB zip; extracted under `filesDir/vosk-siri/`.
 * Not bundled in the APK.
 */
object SiriPhraseModelStore {
    private const val TAG = "JePlay-SiriPhrase"

    const val MODEL_NAME = "vosk-model-small-ru-0.22"

    /**
     * Primary host is jeplay.ru (same CDN as native packs). alphacephei.com is a
     * fallback only — from Russian head units it often stalls or drops TLS mid-transfer.
     */
    val MODEL_URLS = listOf(
        "https://jeplay.ru/download/libs/vosk-model-small-ru-0.22.zip",
        "https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip",
    )

    /** @deprecated Prefer [MODEL_URLS]; kept for older call sites / docs. */
    const val MODEL_URL = "https://jeplay.ru/download/libs/vosk-model-small-ru-0.22.zip"

    private const val DIR_NAME = "vosk-siri"
    private const val MARKER = ".ready"
    private const val EXPECTED_ZIP_BYTES = 46_236_750L

    private val downloading = AtomicBoolean(false)
    private val listeners = mutableListOf<(Boolean) -> Unit>()
    private val lock = Any()

    @Volatile
    var lastError: String? = null
        private set

    enum class Status {
        READY,
        DOWNLOADING,
        MISSING,
    }

    fun rootDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME)

    fun modelDir(context: Context): File =
        File(rootDir(context), MODEL_NAME)

    fun isReady(context: Context): Boolean {
        val dir = modelDir(context)
        val marker = File(dir, MARKER)
        // Minimal Vosk layout check — avoid treating a partial unzip as ready.
        return marker.isFile &&
            File(dir, "am").isDirectory &&
            File(dir, "graph").isDirectory &&
            File(dir, "conf").isDirectory
    }

    fun status(context: Context): Status = when {
        isReady(context) -> Status.READY
        downloading.get() -> Status.DOWNLOADING
        else -> Status.MISSING
    }

    fun statusLine(context: Context): String =
        "vosk=${status(context).name.lowercase()}"

    /**
     * Starts a background download when the model is missing.
     * No-op when already ready or a download is in flight.
     * [onDone] receives whether [isReady] after the attempt (worker thread).
     */
    fun ensureDownloaded(context: Context, onDone: ((Boolean) -> Unit)? = null) {
        val app = context.applicationContext
        if (isReady(app)) {
            onDone?.invoke(true)
            return
        }
        if (onDone != null) {
            synchronized(lock) { listeners.add(onDone) }
        }
        if (!downloading.compareAndSet(false, true)) {
            Log.i(TAG, "model download already in progress")
            return
        }
        thread(name = "vosk-siri-download", isDaemon = true) {
            var ok = false
            try {
                lastError = null
                downloadAndExtract(app)
                ok = isReady(app)
                if (ok) {
                    lastError = null
                    Log.i(TAG, "model ready at ${modelDir(app).absolutePath}")
                } else {
                    lastError = "download finished but model not ready"
                    Log.w(TAG, lastError!!)
                }
            } catch (t: Throwable) {
                lastError = t.message ?: t.javaClass.simpleName
                Log.w(TAG, "model download failed: $lastError", t)
                ok = false
            } finally {
                downloading.set(false)
                val pending = synchronized(lock) {
                    listeners.toList().also { listeners.clear() }
                }
                pending.forEach { runCatching { it(ok) } }
            }
        }
    }

    private fun downloadAndExtract(context: Context) {
        val root = rootDir(context)
        root.mkdirs()
        val zipFile = File(root, "$MODEL_NAME.zip")
        val dest = modelDir(context)
        if (dest.exists()) {
            dest.deleteRecursively()
        }
        var lastFailure: Throwable? = null
        for (url in MODEL_URLS) {
            try {
                Log.i(TAG, "downloading $url → ${zipFile.absolutePath}")
                downloadTo(url, zipFile)
                if (zipFile.length() < EXPECTED_ZIP_BYTES / 2) {
                    throw IllegalStateException(
                        "zip too small (${zipFile.length()} bytes) from $url",
                    )
                }
                lastFailure = null
                break
            } catch (t: Throwable) {
                lastFailure = t
                Log.w(TAG, "model fetch failed from $url: ${t.message}")
                zipFile.delete()
            }
        }
        if (lastFailure != null || !zipFile.isFile) {
            throw lastFailure ?: IllegalStateException("model download failed from all mirrors")
        }
        Log.i(TAG, "unzipping ${zipFile.length()} bytes")
        unzip(zipFile, root)
        zipFile.delete()
        if (!dest.isDirectory) {
            throw IllegalStateException("expected $MODEL_NAME after unzip")
        }
        File(dest, MARKER).writeText("ok\n")
    }

    private fun downloadTo(url: String, dest: File) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            // ~45 MB over slow car Wi‑Fi; keep the socket alive between chunks.
            readTimeout = 300_000
            instanceFollowRedirects = true
            requestMethod = "GET"
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code for $url")
            }
            conn.inputStream.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    /** Extracts [zip] into [targetDir], rejecting path traversal. */
    internal fun unzip(zip: File, targetDir: File) {
        ZipInputStream(BufferedInputStream(zip.inputStream())).use { zis ->
            val root = targetDir.canonicalFile
            while (true) {
                val entry = zis.nextEntry ?: break
                val out = File(root, entry.name).canonicalFile
                if (!out.path.startsWith(root.path + File.separator) && out != root) {
                    throw IllegalStateException("zip path traversal: ${entry.name}")
                }
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    FileOutputStream(out).use { zis.copyTo(it) }
                }
                zis.closeEntry()
            }
        }
    }
}
