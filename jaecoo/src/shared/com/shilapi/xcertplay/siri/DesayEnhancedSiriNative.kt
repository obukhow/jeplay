package com.shilapi.xcertplay.siri

import android.content.Context
import android.os.Build
import android.util.Log
import com.desaysv.enhancesiri.EnhanceSiriController
import java.io.File

/**
 * Loads Desay Enhanced Siri native libraries for Jaecoo.
 *
 * Order:
 * 1. Downloaded pack under [SiriNativeLibStore] (`filesDir/siri-native-libs/`).
 * 2. APK `jniLibs` / [System.loadLibrary] (legacy fat builds).
 * 3. Absolute paths on the head unit / leftover OEM CarPlay install.
 */
object DesayEnhancedSiriNative {
    private const val TAG = "JePlay-EnhanceSiri"

    /** Primary JNI entry; depends on the wake-word / iFlytek stack below. */
    private const val JNI_LIB = "enhancesiri_jni"

    /**
     * Load order matters: dependencies before [JNI_LIB]. Names match OEM
     * libNAME.so from Desay CarPlay (without the lib prefix or .so suffix).
     *
     * `issmvw` needs websockets, issauth, SpWord, iFlyNLI, wake_word_evaluate,
     * w_ivpr before it; `enhancesiri_jni` also needs issmvw and w_ivw.
     */
    private val DEPENDENCY_LIBS = listOf(
        "websockets",
        "issauth",
        "SpWord",
        "iFlyNLI",
        "wake_word_evaluate",
        "w_ivpr",
        "w_ivw",
        "w_ivw_proton",
        "issmvw",
    )

    /** Soft deps — missing is OK; everything else in [DEPENDENCY_LIBS] is required. */
    private val OPTIONAL_LIBS = setOf("w_ivw_proton")

    /** Where OEM models live on Jaecoo / Desay firmware. */
    val MODEL_PATHS = listOf(
        "/product/etc/Res/MVWRes/FirstRes",
        "/data_extra/carplay/Res/MVWRes/FirstRes",
        "/system/etc/Res/MVWRes/FirstRes",
    )

    /** Places to look for unpackaged native libraries on the head unit. */
    private val LIB_SEARCH_DIRS = listOf(
        "/product/lib64",
        "/system/lib64",
        "/vendor/lib64",
        "/product/app/DesaySVCarPlay/lib/arm64",
        "/system/priv-app/DesaySVCarPlay/lib/arm64",
        "/system/app/DesaySVCarPlay/lib/arm64",
        "/product/app/IflytekSpeechClient/lib/arm64",
        "/data_extra/carplay/lib",
    )

    @Volatile
    private var loaded: Boolean? = null

    @Volatile
    private var loadDetail: String = "not attempted"

    fun loadDetail(): String = loadDetail

    fun isLoaded(): Boolean = loaded == true

    /** Clears a failed load so a later download pack can be tried. */
    @Synchronized
    fun resetLoadState() {
        loaded = null
        loadDetail = "not attempted"
    }

    /** First existing OEM model directory, or null. */
    fun findModelPath(): String? = MODEL_PATHS.firstOrNull { File(it).isDirectory }

    fun modelsAvailable(): Boolean = findModelPath() != null

    /**
     * Loads natives once. Safe to call from any thread; returns whether
     * [EnhanceSiriController] JNI methods may be used.
     */
    @Synchronized
    fun ensureLoaded(context: Context? = null): Boolean {
        if (loaded == true) return true
        // Retry after a failed attempt once the download pack lands.
        if (loaded == false && context != null && SiriNativeLibStore.desayLibDir(context) == null) {
            return false
        }
        loaded = null
        if (!EnhanceSiriController.shouldLoadNatives()) {
            loaded = false
            loadDetail = "skipped on ${Build.FINGERPRINT}"
            return false
        }
        val downloadedDir = context?.let { SiriNativeLibStore.desayLibDir(it)?.absolutePath }
        val apkNativeDir = context?.applicationInfo?.nativeLibraryDir
        val ok = runCatching {
            for (name in DEPENDENCY_LIBS) {
                loadOne(name, downloadedDir, apkNativeDir)
            }
            loadOne(JNI_LIB, downloadedDir, apkNativeDir)
            true
        }.onFailure {
            Log.w(TAG, "native load failed: ${it.message}")
            loadDetail = "failed: ${it.message}"
        }.getOrDefault(false)
        loaded = ok
        if (ok) {
            loadDetail =
                "loaded downloaded=${downloadedDir ?: "none"} apkNative=${apkNativeDir ?: "none"} " +
                    "models=${findModelPath() ?: "missing"}"
            Log.i(TAG, loadDetail)
        }
        return ok
    }

    private fun loadOne(name: String, downloadedDir: String?, apkNativeDir: String?) {
        if (loadFromDir(name, downloadedDir)) return
        // Legacy fat APK copy (extractNativeLibs=true path).
        if (loadFromDir(name, apkNativeDir)) return
        try {
            System.loadLibrary(name)
            Log.i(TAG, "loadLibrary($name)")
            return
        } catch (e: UnsatisfiedLinkError) {
            Log.w(TAG, "loadLibrary($name) failed: ${e.message}")
            // Fall through to absolute paths on the head unit.
        }
        for (dir in LIB_SEARCH_DIRS) {
            val file = File(dir, "lib$name.so")
            if (file.isFile) {
                System.load(file.absolutePath)
                Log.i(TAG, "loaded ${file.absolutePath}")
                return
            }
        }
        if (name in OPTIONAL_LIBS) {
            Log.i(TAG, "optional lib$name.so missing; continuing")
            return
        }
        throw UnsatisfiedLinkError(
            "lib$name.so not found in download pack, APK, or $LIB_SEARCH_DIRS",
        )
    }

    private fun loadFromDir(name: String, dir: String?): Boolean {
        if (dir == null) return false
        val packaged = File(dir, "lib$name.so")
        if (!packaged.isFile) return false
        System.load(packaged.absolutePath)
        Log.i(TAG, "loaded ${packaged.absolutePath}")
        return true
    }
}
