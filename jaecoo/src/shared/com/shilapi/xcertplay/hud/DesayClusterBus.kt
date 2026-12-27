package com.shilapi.xcertplay.hud

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Binder
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.os.Process
import android.util.Log
import com.desaysv.ivi.vdb.event.VDEvent
import com.desaysv.ivi.vdb.event.id.carlan.bean.VDNaviAreaDisplay

/**
 * CarLan publishes 721705 to the ordinary IVDBus event list. Unlike SMS, its
 * subscribeCustomizedEvent implementation accepts the call but never delivers events.
 * Use the same connection to answer so the publisher is ready on the first notify.
 */
internal class DesayClusterBus(
    private val app: Context,
    private val onArea: (Int) -> Unit,
    private val onSubscribed: () -> Unit,
    private val onDisconnect: () -> Unit,
) : ServiceConnection {
    private val main = Handler(Looper.getMainLooper())
    private val client = DesayVdbClient()
    private var bound = false
    private var remote: IBinder? = null
    private var callback: Callback? = null
    private val retry = Runnable { start() }

    fun start() {
        main.removeCallbacks(retry)
        if (!bound) {
            if (!client.available(app)) return
            val intent = Intent(DesayVdbClient.CARLAN_ACTION).setPackage(DesayVdbClient.CARLAN_PACKAGE)
            bound = runCatching { app.bindService(intent, this, Context.BIND_AUTO_CREATE) }
                .onFailure { Log.w(TAG, "CarLan bind failed", it) }.getOrDefault(false)
            if (!bound) main.postDelayed(retry, RETRY_MS)
            return
        }
        val service = remote ?: return
        if (callback != null) return
        val endpoint = Callback()
        if (subscribe(service, endpoint, intArrayOf(VDNaviAreaDisplay.EVENT_ID))) {
            callback = endpoint
            Log.i(TAG, "CarLan subscribe [721705] via IVDBusCallback")
            onSubscribed()
        } else {
            main.postDelayed(retry, RETRY_MS)
        }
    }

    fun publish(event: VDEvent): Boolean =
        remote?.takeIf { callback != null }?.let { client.transactPublish(it, event) } ?: false

    fun close() {
        main.removeCallbacks(retry)
        val endpoint = callback
        callback = null
        val service = remote
        remote = null
        // An empty list removes only this callback's registrations.
        if (service != null && endpoint != null) subscribe(service, endpoint, intArrayOf())
        if (bound) runCatching { app.unbindService(this) }
        bound = false
    }

    override fun onServiceConnected(name: ComponentName, service: IBinder) {
        if (!bound) return
        remote = service
        start()
    }

    override fun onServiceDisconnected(name: ComponentName) {
        if (!bound) return
        callback = null
        remote = null
        onDisconnect()
        // Android keeps the binding and reconnects when the process returns.
    }

    override fun onBindingDied(name: ComponentName) {
        if (!bound) return
        onServiceDisconnected(name)
        close()
        main.postDelayed(retry, RETRY_MS)
    }

    private fun subscribe(service: IBinder, endpoint: Callback, ids: IntArray): Boolean {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(DesayVdbClient.IVDBUS_DESCRIPTOR)
            data.writeIntArray(ids)
            data.writeInt(Process.myPid())
            data.writeString(app.packageName)
            data.writeStrongBinder(endpoint)
            check(service.transact(SUBSCRIBE, data, reply, 0))
            reply.readException()
            true
        } catch (e: Exception) {
            Log.w(TAG, "CarLan subscribe ${ids.contentToString()} failed", e)
            false
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    private inner class Callback : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            when (code) {
                INTERFACE_TRANSACTION -> reply?.writeString(DESCRIPTOR)
                CALLBACK, NOTIFY -> {
                    data.enforceInterface(DESCRIPTOR)
                    val event = if (data.readInt() != 0) VDEvent.CREATOR.createFromParcel(data) else null
                    if (code == CALLBACK) reply?.writeNoException()
                    // Only one-way onVDBusNotify carries published area requests.
                    if (code == NOTIFY && event?.id == VDNaviAreaDisplay.EVENT_ID) {
                        val area = VDNaviAreaDisplay.getValue(event)?.requestNaviAreaDisplay ?: return true
                        main.post { if (callback === this) onArea(area) }
                    }
                }
                else -> return super.onTransact(code, data, reply, flags)
            }
            return true
        }
    }

    private companion object {
        const val TAG = "DiPlay-JaecooNavi"
        const val DESCRIPTOR = "com.desaysv.ivi.vdb.IVDBusCallback"
        const val SUBSCRIBE = 3
        const val CALLBACK = 1
        const val NOTIFY = 2
        const val RETRY_MS = 3_000L
    }
}
