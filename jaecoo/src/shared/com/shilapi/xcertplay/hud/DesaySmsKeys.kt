package com.shilapi.xcertplay.hud

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Binder
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.util.Log
import com.desaysv.ivi.vdb.event.VDEvent
import com.desaysv.ivi.vdb.event.base.VDKey
import com.desaysv.ivi.vdb.event.id.sms.VDEventSms
import com.desaysv.ivi.vdb.event.id.sms.VDValueKey

/**
 * Jaecoo/Desay steering-wheel keys over VDB SMS.
 *
 * Keys are not Android [android.view.KeyEvent]s: `com.desaysv.ivi.vds.sms` publishes
 * [VDEventSms.ID_SMS_KEY_EVENT] with `type` / `action`. This listener mirrors OEM subscribe and
 * forwards VR → Siri, and during a CarPlay call media prev/next (or hangup/answer codes) →
 * hang up / answer.
 *
 * VDB is fan-out — other subscribers (OEM CarPlay, iFlytek) still receive the same event.
 */
object DesaySmsKeys {
    private const val TAG = "DiPlay-DesaySms"
    private const val SMS_PACKAGE = "com.desaysv.ivi.vds.sms"
    private const val SMS_ACTION = "action.desaysv.ivi.vds.sms.SERVICE"
    private const val RETRY_MILLIS = 3_000L
    private const val IVDBUS_DESCRIPTOR = DesayVdbClient.IVDBUS_DESCRIPTOR
    private const val IVDBUS_NOTIFY_DESCRIPTOR = "com.desaysv.ivi.vdb.IVDBusNotify"
    private const val TRANSACTION_SUBSCRIBE_CUSTOMIZED = 4
    private const val TRANSACTION_UNSUBSCRIBE_CUSTOMIZED = 5
    private const val TRANSACTION_ON_NOTIFY = 1

    private val handler = Handler(Looper.getMainLooper())
    private val lock = Any()

    private var app: Context? = null
    private var onVrRelease: (() -> Unit)? = null
    private var onCallAnswer: (() -> Unit)? = null
    private var onCallHangUp: (() -> Unit)? = null
    private var onClusterMapMode: (() -> Unit)? = null
    private var callActive: (() -> Boolean)? = null
    private var binder: IBinder? = null
    private var binding = false
    private var subscribed = false
    private var notifyStub: NotifyStub? = null
    /** Ignore repeat LONG_PRESS chatter from one physical circle hold. */
    private var lastClusterMapModeAt = 0L
    private const val CLUSTER_MAP_MODE_DEDUP_MS = 1_500L

    fun available(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(SMS_PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    /** Binds and subscribes while CarPlay is active; safe to call repeatedly. */
    fun start(
        context: Context,
        onVrRelease: () -> Unit,
        onCallAnswer: (() -> Unit)? = null,
        onCallHangUp: (() -> Unit)? = null,
        callActive: (() -> Boolean)? = null,
        onClusterMapMode: (() -> Unit)? = null,
    ) {
        synchronized(lock) {
            this.onVrRelease = onVrRelease
            this.onCallAnswer = onCallAnswer
            this.onCallHangUp = onCallHangUp
            this.callActive = callActive
            this.onClusterMapMode = onClusterMapMode
            app = context.applicationContext
            if (!available(context.applicationContext)) {
                Log.i(TAG, "SMS VDB package missing; wheel VR/call keys ignored")
                return
            }
            ensureBoundLocked()
        }
    }

    /** Unsubscribes and unbinds when CarPlay ends. */
    fun stop() {
        synchronized(lock) {
            val remote = binder
            val stub = notifyStub
            if (remote != null && stub != null && subscribed) {
                runCatching { transactUnsubscribe(remote, subscribeEvent(), stub) }
            }
            subscribed = false
            notifyStub = null
            onVrRelease = null
            onCallAnswer = null
            onCallHangUp = null
            onClusterMapMode = null
            callActive = null
            lastClusterMapModeAt = 0L
            handler.removeCallbacksAndMessages(null)
            val ctx = app
            if (ctx != null && (binder != null || binding)) {
                runCatching { ctx.unbindService(connection) }
            }
            binder = null
            binding = false
            app = null
        }
    }

    private fun ensureBoundLocked() {
        val ctx = app ?: return
        if (binder != null) {
            ensureSubscribedLocked()
            return
        }
        if (binding) return
        binding = true
        val intent = Intent(SMS_ACTION).setPackage(SMS_PACKAGE)
        try {
            val ok = ctx.bindService(intent, connection, Context.BIND_AUTO_CREATE)
            if (!ok) {
                binding = false
                Log.w(TAG, "bindService($SMS_PACKAGE) returned false")
            } else {
                Log.i(TAG, "bind SMS VDB requested")
            }
        } catch (e: SecurityException) {
            binding = false
            Log.w(TAG, "bindService denied: ${e.message}")
        } catch (e: Exception) {
            binding = false
            Log.w(TAG, "bindService failed: ${e.message}")
        }
    }

    private fun ensureSubscribedLocked() {
        val remote = binder ?: return
        if (subscribed) return
        val stub = NotifyStub { event -> dispatch(event) }
        notifyStub = stub
        val ok = runCatching {
            transactSubscribe(remote, subscribeEvent(), stub)
            true
        }.onFailure { Log.w(TAG, "subscribeCustomizedEvent failed", it) }.getOrDefault(false)
        subscribed = ok
        if (ok) {
            Log.i(
                TAG,
                "subscribed SMS key event types=[" +
                    "${VDValueKey.KEYCODE_VR}," +
                    "${VDValueKey.KEYCODE_MEDIA_NEXT}," +
                    "${VDValueKey.KEYCODE_MEDIA_PREVIOUS}," +
                    "${VDValueKey.KEYCODE_ANSWER_PHONE}," +
                    "${VDValueKey.KEYCODE_HANGUP_PHONE}," +
                    "${VDValueKey.KEYCODE_PLAY_OR_PAUSE}]",
            )
        }
    }

    private fun dispatch(event: VDEvent?) {
        if (event == null || event.id != VDEventSms.ID_SMS_KEY_EVENT) return
        val payload = event.payload ?: return
        val type = payload.getInt(VDKey.TYPE, Int.MIN_VALUE)
        val action = payload.getInt(VDKey.ACTION, Int.MIN_VALUE)
        val vr: (() -> Unit)?
        val answer: (() -> Unit)?
        val hangUp: (() -> Unit)?
        val clusterMode: (() -> Unit)?
        val active: (() -> Boolean)?
        synchronized(lock) {
            vr = onVrRelease
            answer = onCallAnswer
            hangUp = onCallHangUp
            clusterMode = onClusterMapMode
            active = callActive
        }
        val inCall = active?.invoke() == true || BydNavigationOutputs.carPlayCall() != null
        when (DesaySmsKeyPolicy.callKeyAction(type, action, inCall)) {
            DesaySmsKeyPolicy.CallKeyAction.ANSWER -> {
                Log.i(TAG, "call key type=$type action=$action → answer")
                runCatching { answer?.invoke() }
                    .onFailure { Log.w(TAG, "answer callback failed", it) }
                return
            }
            DesaySmsKeyPolicy.CallKeyAction.HANG_UP -> {
                Log.i(TAG, "call key type=$type action=$action → hang up")
                runCatching { hangUp?.invoke() }
                    .onFailure { Log.w(TAG, "hang-up callback failed", it) }
                return
            }
            DesaySmsKeyPolicy.CallKeyAction.NONE -> Unit
        }
        if (DesaySmsKeyPolicy.togglesClusterMapMode(type, action) && clusterMode != null) {
            val now = android.os.SystemClock.uptimeMillis()
            val fire: Boolean
            synchronized(lock) {
                fire = now - lastClusterMapModeAt > CLUSTER_MAP_MODE_DEDUP_MS
                if (fire) lastClusterMapModeAt = now
            }
            if (fire) {
                Log.i(TAG, "circle map mode type=$type action=$action")
                runCatching { clusterMode() }
                    .onFailure { Log.w(TAG, "cluster map mode callback failed", it) }
            }
            return
        }
        if (!DesaySmsKeyPolicy.opensSiri(type, action)) return
        if (vr == null) return
        Log.i(TAG, "VR release type=$type action=$action → Siri")
        runCatching { vr() }
            .onFailure { Log.w(TAG, "Siri callback failed", it) }
    }

    private fun subscribeEvent(): VDEvent {
        val payload = Bundle()
        payload.putIntArray(
            VDKey.TYPE,
            intArrayOf(
                VDValueKey.KEYCODE_VR,
                VDValueKey.KEYCODE_MEDIA_NEXT,
                VDValueKey.KEYCODE_MEDIA_PREVIOUS,
                VDValueKey.KEYCODE_ANSWER_PHONE,
                VDValueKey.KEYCODE_HANGUP_PHONE,
                VDValueKey.KEYCODE_PLAY_OR_PAUSE,
            ),
        )
        return VDEvent(VDEventSms.ID_SMS_KEY_EVENT, payload).also { it.createTimeMillis() }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            synchronized(lock) {
                binder = service
                binding = false
                Log.i(TAG, "SMS VDB connected ($name)")
                ensureSubscribedLocked()
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            val retry: Boolean
            synchronized(lock) {
                binder = null
                binding = false
                subscribed = false
                notifyStub = null
                retry = app != null && onVrRelease != null
                Log.w(TAG, "SMS VDB disconnected")
            }
            if (retry) {
                handler.postDelayed({
                    synchronized(lock) {
                        if (app != null && onVrRelease != null && binder == null) {
                            ensureBoundLocked()
                        }
                    }
                }, RETRY_MILLIS)
            }
        }
    }

    private fun transactSubscribe(remote: IBinder, event: VDEvent, notify: IBinder) {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(IVDBUS_DESCRIPTOR)
            data.writeInt(1)
            event.writeToParcel(data, 0)
            data.writeStrongBinder(notify)
            remote.transact(TRANSACTION_SUBSCRIBE_CUSTOMIZED, data, reply, 0)
            reply.readException()
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    private fun transactUnsubscribe(remote: IBinder, event: VDEvent, notify: IBinder) {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(IVDBUS_DESCRIPTOR)
            data.writeInt(1)
            event.writeToParcel(data, 0)
            data.writeStrongBinder(notify)
            remote.transact(TRANSACTION_UNSUBSCRIBE_CUSTOMIZED, data, reply, 0)
            reply.readException()
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    /**
     * Local [IVDBusNotify] endpoint. Do not [attachInterface]: the SMS service must take the
     * Proxy/transact path (we are not the OEM [IVDBusNotify] type).
     */
    private class NotifyStub(
        private val onNotify: (VDEvent?) -> Unit,
    ) : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code == INTERFACE_TRANSACTION) {
                reply?.writeString(IVDBUS_NOTIFY_DESCRIPTOR)
                return true
            }
            if (code != TRANSACTION_ON_NOTIFY) {
                return super.onTransact(code, data, reply, flags)
            }
            data.enforceInterface(IVDBUS_NOTIFY_DESCRIPTOR)
            val event = if (data.readInt() != 0) {
                VDEvent.CREATOR.createFromParcel(data)
            } else {
                null
            }
            onNotify(event)
            return true
        }
    }
}
