package com.shilapi.xcertplay.media

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.provider.Settings
import android.util.Log
import com.shilapi.xcertplay.hud.BydAdbShell
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Keeps the car's HFP client profile off while CarPlay is active so Telecom never enters
 * [android.media.AudioManager.MODE_IN_CALL] for the mirrored phone call.
 *
 * On Desay, that HFP Telecom call silences third-party [android.media.AudioRecord] (JePlay
 * `peakDbfs=silent` / `silenced:true`) even with the OEM plain-MIC path. Stock CarPlay is
 * `sharedUserId=system` and is exempt; JePlay is not. Disconnecting HEADSET_CLIENT leaves
 * A2DP sink up and lets CarPlay carry call audio without the concurrent-capture mute.
 *
 * Profile bit `1 << 16` matches [BluetoothProfile] HEADSET_CLIENT / Settings
 * `bluetooth_disabled_profiles`. Writes go through the head-unit ADB shell when available;
 * disconnect of the live profile uses the public profile proxy + reflection (same shape as
 * OEM CarPlay). See [jaecoo/docs/AUDIO-PHONE-CALLS.md].
 */
object JaecooHfpCallGuard {
    private const val TAG = "JePlay-HfpGuard"
    private const val PREFS = "jeplay_hfp_call_guard"
    private const val KEY_HELD = "held"
    private const val KEY_PRIOR_MASK = "prior_mask"
    /** Hidden [BluetoothProfile.HEADSET_CLIENT]. */
    const val PROFILE_HEADSET_CLIENT = 16
    const val HEADSET_CLIENT_MASK = 1L shl PROFILE_HEADSET_CLIENT
    private const val SETTINGS_DISABLED_PROFILES = "bluetooth_disabled_profiles"
    private const val PROXY_TIMEOUT_MS = 2_500L

    private val worker = Executors.newSingleThreadExecutor { task ->
        Thread(task, "jeplay-hfp-guard").apply { isDaemon = true }
    }
    private val shell = BydAdbShell(TAG)
    private val gate = Any()
    @Volatile private var app: Context? = null

    fun attach(context: Context) {
        app = context.applicationContext
    }

    /** CarPlay session became active: drop HFP before the next phone call can create MODE_IN_CALL. */
    fun onSessionStarted(context: Context? = app) {
        val ctx = context?.applicationContext ?: return
        app = ctx
        worker.execute { holdOff(ctx, reason = "session") }
    }

    /** CarPlay session ended: allow HFP client again. */
    fun onSessionEnded(context: Context? = app) {
        val ctx = context?.applicationContext ?: return
        app = ctx
        worker.execute { release(ctx, reason = "session-end") }
    }

    /**
     * Telephony mic is starting: make sure HFP is still down before [android.media.AudioRecord]
     * opens. Runs on the caller thread (waits for the profile proxy) so capture does not begin
     * under an HFP [android.media.AudioManager.MODE_IN_CALL].
     */
    fun ensureHeldForCall(context: Context? = app) {
        val ctx = context?.applicationContext ?: return
        app = ctx
        holdOff(ctx, reason = "telephony-mic")
    }

    internal fun headsetClientMask(): Long = HEADSET_CLIENT_MASK

    internal fun withHeadsetClientDisabled(prior: Long): Long = prior or HEADSET_CLIENT_MASK

    internal fun withoutHeadsetClientDisabled(prior: Long, ourBitWasSet: Boolean): Long =
        if (ourBitWasSet) prior and HEADSET_CLIENT_MASK.inv() else prior

    private fun holdOff(context: Context, reason: String) {
        synchronized(gate) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_HELD, false)) {
                val prior = readDisabledProfiles(context)
                prefs.edit()
                    .putBoolean(KEY_HELD, true)
                    .putLong(KEY_PRIOR_MASK, prior)
                    .commit()
                val next = withHeadsetClientDisabled(prior)
                if (next != prior) {
                    writeDisabledProfiles(context, next)
                    Log.i(TAG, "disabled HEADSET_CLIENT bit prior=$prior next=$next reason=$reason")
                }
            }
        }
        val disconnected = disconnectHeadsetClient(context)
        Log.i(TAG, "HFP hold reason=$reason disconnected=$disconnected")
        sessionNote("HFP: hold off for CarPlay calls reason=$reason disconnected=$disconnected")
    }

    private fun release(context: Context, reason: String) {
        synchronized(gate) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_HELD, false)) return
            val prior = prefs.getLong(KEY_PRIOR_MASK, 0L)
            writeDisabledProfiles(context, prior)
            prefs.edit().putBoolean(KEY_HELD, false).remove(KEY_PRIOR_MASK).commit()
            Log.i(TAG, "HFP release reason=$reason restored=$prior")
            sessionNote("HFP: release after CarPlay reason=$reason restored=$prior")
        }
    }

    private fun readDisabledProfiles(context: Context): Long {
        shell.run(context, "settings get global $SETTINGS_DISABLED_PROFILES")
            ?.trim()
            ?.takeIf { it.isNotEmpty() && it != "null" }
            ?.toLongOrNull()
            ?.let { return it }
        return runCatching {
            Settings.Global.getLong(context.contentResolver, SETTINGS_DISABLED_PROFILES, 0L)
        }.getOrDefault(0L)
    }

    private fun writeDisabledProfiles(context: Context, value: Long): Boolean {
        val viaAdb = shell.run(context, "settings put global $SETTINGS_DISABLED_PROFILES $value")
        if (viaAdb != null) return true
        return runCatching {
            Settings.Global.putLong(context.contentResolver, SETTINGS_DISABLED_PROFILES, value)
            true
        }.getOrElse {
            Log.w(TAG, "could not write $SETTINGS_DISABLED_PROFILES=$value", it)
            false
        }
    }

    /**
     * Disconnect every device on HEADSET_CLIENT. Returns true when at least one disconnect was
     * attempted successfully (or nothing was connected).
     */
    private fun disconnectHeadsetClient(context: Context): Boolean {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: runCatching { BluetoothAdapter.getDefaultAdapter() }.getOrNull()
            ?: return false
        if (!adapter.isEnabled) return true
        val latch = CountDownLatch(1)
        val outcome = AtomicBoolean(false)
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                try {
                    val devices = runCatching { proxy.connectedDevices.orEmpty() }.getOrDefault(emptyList())
                    if (devices.isEmpty()) {
                        outcome.set(true)
                        return
                    }
                    var any = false
                    for (device in devices) {
                        any = disconnectDevice(proxy, device) || any
                    }
                    outcome.set(any)
                } finally {
                    runCatching { adapter.closeProfileProxy(profile, proxy) }
                    latch.countDown()
                }
            }

            override fun onServiceDisconnected(profile: Int) {
                latch.countDown()
            }
        }
        val bound = runCatching {
            adapter.getProfileProxy(context, listener, PROFILE_HEADSET_CLIENT)
        }.getOrDefault(false)
        if (!bound) {
            Log.w(TAG, "HEADSET_CLIENT proxy unavailable")
            return false
        }
        if (!latch.await(PROXY_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
            Log.w(TAG, "HEADSET_CLIENT proxy timed out")
        }
        return outcome.get()
    }

    private fun disconnectDevice(proxy: BluetoothProfile, device: BluetoothDevice): Boolean {
        return try {
            val method = proxy.javaClass.methods.firstOrNull { method ->
                method.name == "disconnect" &&
                    method.parameterTypes.size == 1 &&
                    method.parameterTypes[0].isAssignableFrom(BluetoothDevice::class.java)
            } ?: return false
            val result = method.invoke(proxy, device)
            val ok = result as? Boolean ?: true
            Log.i(TAG, "disconnect HEADSET_CLIENT device=${device.address} ok=$ok")
            ok
        } catch (error: ReflectiveOperationException) {
            Log.w(TAG, "HEADSET_CLIENT disconnect failed for ${device.address}", error)
            false
        } catch (error: SecurityException) {
            Log.w(TAG, "HEADSET_CLIENT disconnect not permitted for ${device.address}", error)
            false
        } catch (error: RuntimeException) {
            Log.w(TAG, "HEADSET_CLIENT disconnect error for ${device.address}", error)
            false
        }
    }

    private fun sessionNote(line: String) {
        runCatching {
            com.shilapi.xcertplay.hud.BydNavigationOutputs.sessionNote?.invoke(line)
        }
    }
}
