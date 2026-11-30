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
    const val MODEL_URL =
        "https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip"

    private const val DIR_NAME = "vosk-siri"
    private const val MARKER = ".ready"

    private val downloading = AtomicBoolean(false)
    private val listeners = mutableListOf<() -> Unit>()
    private val lock = Any()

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
     * [onReady] runs on a worker thread after a successful install.
     */
    fun ensureDownloaded(context: Context, onReady: (() -> Unit)? = null) {
        val app = context.applicationContext
        if (isReady(app)) {
            onReady?.invoke()
            return
        }
        if (onReady != null) {
            synchronized(lock) { listeners.add(onReady) }
        }
        if (!downloading.compareAndSet(false, true)) {
            Log.i(TAG, "model download already in progress")
            return
        }
        thread(name = "vosk-siri-download", isDaemon = true) {
            try {
                downloadAndExtract(app)
                if (isReady(app)) {
                    Log.i(TAG, "model ready at ${modelDir(app).absolutePath}")
                    val pending = synchronized(lock) {
                        listeners.toList().also { listeners.clear() }
                    }
                    pending.forEach { runCatching(it) }
                } else {
                    Log.w(TAG, "download finished but model not ready")
                    synchronized(lock) { listeners.clear() }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "model download failed", t)
                synchronized(lock) { listeners.clear() }
            } finally {
                downloading.set(false)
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
        Log.i(TAG, "downloading $MODEL_URL → ${zipFile.absolutePath}")
        val conn = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 120_000
            instanceFollowRedirects = true
            requestMethod = "GET"
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code for $MODEL_URL")
            }
            conn.inputStream.use { input ->
                FileOutputStream(zipFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
        } finally {
            conn.disconnect()
        }
        Log.i(TAG, "unzipping ${zipFile.length()} bytes")
        unzip(zipFile, root)
        zipFile.delete()
        if (!dest.isDirectory) {
            throw IllegalStateException("expected $MODEL_NAME after unzip")
        }
        File(dest, MARKER).writeText("ok\n")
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
