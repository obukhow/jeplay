package com.shilapi.xcertplay.siri

import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipInputStream
import kotlin.concurrent.thread

/**
 * Downloads versioned Hey Siri native packs from jeplay.ru into
 * `filesDir/siri-native-libs/`, verifies SHA-256, and exposes load paths.
 *
 * Packs stay out of the APK so web install stays small. The app embeds the
 * required pack versions; when those bump, [ensureReady] fetches again.
 */
object SiriNativeLibStore {
    private const val TAG = "JePlay-SiriNative"

    const val MANIFEST_URL = "https://jeplay.ru/download/libs/manifest.json"
    private const val DIR_NAME = "siri-native-libs"
    private const val INSTALLED_NAME = "installed.json"

    /** Pack ids / versions this APK needs. Bump when natives change. */
    val REQUIRED = mapOf(
        "vosk" to "0.3.75",
        "desay-siri" to "1",
    )

    private val downloading = AtomicBoolean(false)
    private val listeners = mutableListOf<(Boolean) -> Unit>()
    private val lock = Any()

    @Volatile
    private var voskLoaded = false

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

    fun packDir(context: Context, packId: String, version: String = requiredVersion(packId)): File =
        File(rootDir(context), "$packId/$version")

    fun requiredVersion(packId: String): String =
        REQUIRED[packId] ?: error("unknown pack $packId")

    fun desayLibDir(context: Context): File? {
        val dir = packDir(context, "desay-siri")
        return dir.takeIf { isPackReady(context, "desay-siri") }
    }

    fun voskLibFile(context: Context): File? {
        val file = File(packDir(context, "vosk"), "libvosk.so")
        return file.takeIf { isPackReady(context, "vosk") && file.isFile }
    }

    fun isReady(context: Context): Boolean =
        REQUIRED.keys.all { isPackReady(context, it) }

    fun status(context: Context): Status = when {
        isReady(context) -> Status.READY
        downloading.get() -> Status.DOWNLOADING
        else -> Status.MISSING
    }

    fun statusLine(context: Context): String {
        val parts = REQUIRED.keys.map { id ->
            val ver = requiredVersion(id)
            val state = when {
                isPackReady(context, id) -> "ready"
                downloading.get() -> "downloading"
                else -> "missing"
            }
            "$id=$state/$ver"
        }
        return "natives=${parts.joinToString(",")}"
    }

    fun isPackReady(context: Context, packId: String): Boolean {
        val version = requiredVersion(packId)
        val installed = readInstalled(context)[packId]
        if (installed != version) return false
        return packFilesPresent(context, packId, version)
    }

    /**
     * Required `.so` files for [packId] are on disk. Independent of
     * `installed.json`, which [downloadRequired] writes only after unzip.
     */
    internal fun packFilesPresent(
        context: Context,
        packId: String,
        version: String = requiredVersion(packId),
    ): Boolean {
        val dir = packDir(context, packId, version)
        if (!dir.isDirectory) return false
        return when (packId) {
            "vosk" -> File(dir, "libvosk.so").isFile
            "desay-siri" -> File(dir, "libenhancesiri_jni.so").isFile &&
                File(dir, "libissmvw.so").isFile
            else -> dir.list()?.isNotEmpty() == true
        }
    }

    /**
     * Loads `libvosk.so` from the downloaded pack once. Call before constructing
     * [org.vosk.Model] so JNA finds the already-mapped library.
     */
    @Synchronized
    fun ensureVoskLoaded(context: Context): Boolean {
        if (voskLoaded) return true
        val file = voskLibFile(context) ?: return false
        return runCatching {
            System.load(file.absolutePath)
            voskLoaded = true
            Log.i(TAG, "loaded ${file.absolutePath}")
            true
        }.onFailure {
            Log.w(TAG, "load vosk failed: ${it.message}")
        }.getOrDefault(false)
    }

    /**
     * Starts a background download when packs are missing or outdated.
     * [onDone] receives whether [isReady] after the attempt (worker thread).
     */
    fun ensureReady(context: Context, onDone: ((Boolean) -> Unit)? = null) {
        val app = context.applicationContext
        if (isReady(app)) {
            onDone?.invoke(true)
            return
        }
        if (onDone != null) {
            synchronized(lock) { listeners.add(onDone) }
        }
        if (!downloading.compareAndSet(false, true)) {
            Log.i(TAG, "native pack download already in progress")
            return
        }
        thread(name = "siri-native-download", isDaemon = true) {
            var ok = false
            try {
                lastError = null
                ok = downloadRequired(app)
                if (!ok) lastError = "native packs incomplete after download"
            } catch (t: Throwable) {
                lastError = t.message ?: t.javaClass.simpleName
                Log.w(TAG, "native pack download failed: $lastError", t)
                ok = false
            } finally {
                downloading.set(false)
                val pending = synchronized(lock) {
                    listeners.toList().also { listeners.clear() }
                }
                val ready = ok && isReady(app)
                if (ready) lastError = null
                pending.forEach { runCatching { it(ready) } }
            }
        }
    }

    private fun downloadRequired(context: Context): Boolean {
        val manifest = fetchManifest()
        val installed = readInstalled(context).toMutableMap()
        for ((packId, version) in REQUIRED) {
            if (isPackReady(context, packId)) continue
            val pack = manifest.packs.firstOrNull { it.id == packId && it.version == version }
                ?: throw IllegalStateException("manifest missing $packId@$version")
            installPack(context, pack)
            installed[packId] = version
            writeInstalled(context, installed)
        }
        return isReady(context)
    }

    private fun installPack(context: Context, pack: ManifestPack) {
        val root = rootDir(context)
        root.mkdirs()
        val zipFile = File(root, "${pack.id}-${pack.version}.zip")
        val dest = packDir(context, pack.id, pack.version)
        if (dest.exists()) dest.deleteRecursively()
        dest.mkdirs()

        val url = resolveUrl(pack.file)
        Log.i(TAG, "downloading $url → ${zipFile.absolutePath}")
        downloadTo(url, zipFile)
        val actual = sha256(zipFile)
        if (!actual.equals(pack.sha256, ignoreCase = true)) {
            zipFile.delete()
            throw IllegalStateException(
                "sha256 mismatch for ${pack.id}@${pack.version}: expected ${pack.sha256}, got $actual",
            )
        }
        Log.i(TAG, "unzipping ${pack.id}@${pack.version} (${zipFile.length()} bytes)")
        unzipFlat(zipFile, dest)
        zipFile.delete()
        // installed.json is written by downloadRequired after this returns, so
        // isPackReady() is still false here even when unzip succeeded.
        if (!packFilesPresent(context, pack.id, pack.version)) {
            throw IllegalStateException("pack ${pack.id}@${pack.version} incomplete after unzip")
        }
    }

    private fun resolveUrl(file: String): String {
        if (file.startsWith("https://") || file.startsWith("http://")) return file
        val base = MANIFEST_URL.substringBeforeLast('/') + "/"
        return base + file.trimStart('/')
    }

    private fun fetchManifest(): Manifest {
        val conn = (URL(MANIFEST_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            requestMethod = "GET"
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("manifest HTTP $code")
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            return parseManifest(text)
        } finally {
            conn.disconnect()
        }
    }

    /** Visible for tests. */
    internal fun parseManifest(json: String): Manifest {
        val root = JSONObject(json)
        val packsJson = root.getJSONArray("packs")
        val packs = buildList {
            for (i in 0 until packsJson.length()) {
                val o = packsJson.getJSONObject(i)
                add(
                    ManifestPack(
                        id = o.getString("id"),
                        version = o.getString("version"),
                        file = o.getString("file"),
                        sha256 = o.getString("sha256"),
                    ),
                )
            }
        }
        return Manifest(abi = root.optString("abi", "arm64-v8a"), packs = packs)
    }

    private fun downloadTo(url: String, dest: File) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 180_000
            instanceFollowRedirects = true
            requestMethod = "GET"
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code for $url")
            conn.inputStream.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { b -> "%02x".format(b) }
    }

    /**
     * Unzips into [targetDir]. Staging zips keep `.so` files at the archive root;
     * a single top-level folder (if present) is stripped.
     */
    internal fun unzipFlat(zip: File, targetDir: File) {
        ZipInputStream(BufferedInputStream(zip.inputStream())).use { zis ->
            val root = targetDir.canonicalFile
            while (true) {
                val entry = zis.nextEntry ?: break
                val relative = flattenZipEntryName(entry.name) ?: run {
                    zis.closeEntry()
                    continue
                }
                val out = File(root, relative).canonicalFile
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

    /** Visible for tests. */
    internal fun flattenZipEntryName(raw: String): String? {
        var name = raw.trimStart('/').trimEnd('/')
        if (name.isEmpty()) return null
        // pack-1/libfoo.so → libfoo.so (one directory prefix)
        val slash = name.indexOf('/')
        if (slash > 0) {
            name = name.substring(slash + 1)
        }
        return name.takeIf { it.isNotEmpty() && !it.contains('/') }
    }

    private fun installedFile(context: Context) = File(rootDir(context), INSTALLED_NAME)

    private fun readInstalled(context: Context): Map<String, String> {
        val file = installedFile(context)
        if (!file.isFile) return emptyMap()
        return runCatching {
            val o = JSONObject(file.readText())
            o.keys().asSequence().associateWith { o.getString(it) }
        }.getOrDefault(emptyMap())
    }

    private fun writeInstalled(context: Context, map: Map<String, String>) {
        val root = rootDir(context)
        root.mkdirs()
        val o = JSONObject()
        map.forEach { (k, v) -> o.put(k, v) }
        installedFile(context).writeText(o.toString())
    }

    data class Manifest(val abi: String, val packs: List<ManifestPack>)
    data class ManifestPack(
        val id: String,
        val version: String,
        val file: String,
        val sha256: String,
    )
}
