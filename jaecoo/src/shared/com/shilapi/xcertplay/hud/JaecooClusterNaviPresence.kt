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
import com.desaysv.ivi.vdb.event.id.carlan.bean.VDNaviAreaDisplay
import com.desaysv.ivi.vdb.event.id.carlan.bean.VDNaviDigitalInfo
import com.desaysv.ivi.vdb.event.id.carlan.bean.VDNaviDisplayArea
import com.desaysv.ivi.vdb.event.id.carlan.bean.VDNaviDisplayCluster

/**
 * Tell the Desay instrument that JePlay has a cluster map, so the meter stops showing
 * «карт нет».
 *
 * Protocol (OEM-like — do not invent WELL↔FULL from the wheel SMS key):
 * - Subscribe CarLan [VDNaviAreaDisplay.EVENT_ID] (721705) when it reaches the app.
 * - Subscribe CabinLan `CABIN_LAN_MSG_COMMON` (1114113): circle → QNX JSON
 *   `{"RequestNaviAreaDisplay":9|10}` (721705 often never arrives).
 * - After ~400 ms answer with [VDNaviDisplayCluster] (721699) + [VDNaviDisplayArea] (721702)
 *   echoing the **requested** area, then notify the host to apply WELL/FULL.
 * - Keep announcing while the cluster Presentation / stream 111 is up.
 */
object JaecooClusterNaviPresence {
    private const val TAG = "DiPlay-JaecooNavi"
    private const val RETRY_MILLIS = 3_000L
    /** Match the local HUD reference APK: answer area requests after a short delay. */
    private const val AREA_ANSWER_DELAY_MS = 400L
    private const val IVDBUS_NOTIFY_DESCRIPTOR = "com.desaysv.ivi.vdb.IVDBusNotify"
    private const val TRANSACTION_SUBSCRIBE_CUSTOMIZED = 4
    private const val TRANSACTION_UNSUBSCRIBE_CUSTOMIZED = 5
    private const val TRANSACTION_ON_NOTIFY = 1

    /** CabinLan common message — QNX `RequestNaviAreaDisplay` JSON. */
    const val CABIN_LAN_MSG_COMMON = 1114113
    private const val CABIN_LAN_SERVICE = "com.desaysv.ivi.vds.cabinlan.service.CabinLanService"
    private const val CABIN_CONTENT_KEY = "CabinLanMessageData_Content"

    /** Full-panel area when `map_status=1` and `map_area=1`. */
    const val AREA_FULL = 10
    /** Well / small-window area. */
    const val AREA_WELL = 9
    /** Other well variant used by some HUD apps — treat as well for layout. */
    const val AREA_WELL_ALT = 11
    /**
     * Digital status when navi is present but not actively guiding.
     * Guiding stays [VDNaviDigitalInfo.STATUS_GUIDING] from [DesayHudOutput].
     */
    const val STATUS_AVAILABLE = 4

    private val handler = Handler(Looper.getMainLooper())
    private val lock = Any()
    private val cabinLanAreaRegex = Regex("\"RequestNaviAreaDisplay\"\\s*:\\s*(-?\\d+)")

    private var app: Context? = null
    private var client = DesayVdbClient()
    private var binder: IBinder? = null
    private var binding = false
    private var subscribed = false
    private var notifyStub: NotifyStub? = null
    private var cabinBinder: IBinder? = null
    private var cabinSubscribed = false
    private var cabinNotifyStub: NotifyStub? = null
    private var cabinDeath: IBinder.DeathRecipient? = null
    private var clusterMapShown = false
    private var announced = false
    private var lastArea: Int = AREA_WELL
    private var lastAvailable: Boolean = false
    private var pendingArea: Int? = null
    /** Invoked on the main thread after an area answer is published (WELL/FULL layout). */
    private var onAreaLayout: ((area: Int) -> Unit)? = null

    private val answerArea = Runnable {
        val area: Int
        synchronized(lock) {
            area = pendingArea ?: return@Runnable
            pendingArea = null
            if (app == null) return@Runnable
            publishPresenceLocked(available = true, area = area, force = true)
        }
        val layout = onAreaLayout
        if (layout == null) {
            Log.w(TAG, "area=$area answered but no layout listener (Presentation not bound)")
        } else {
            runCatching { layout.invoke(area) }
                .onFailure { Log.w(TAG, "area layout callback failed", it) }
        }
    }

    fun start(context: Context) = synchronized(lock) {
        val application = context.applicationContext
        app = application
        client.initialize(application)
        if (!client.available(application)) {
            Log.i(TAG, "CarLan missing; cluster navi presence skipped")
            return
        }
        ensureBoundLocked()
        ensureCabinLanLocked()
        // Proactive announce — the instrument often asks only once, and Desay may
        // already be in a map slot with no new 721705 after JePlay connects.
        publishPresenceLocked(available = true, area = lastArea, force = true)
    }

    fun stop() = synchronized(lock) { stopLocked() }

    /**
     * Host callback when the instrument asks for a navi area (721705 / CabinLan).
     * Receives CarLan area codes [AREA_FULL] / [AREA_WELL] / [AREA_WELL_ALT].
     */
    fun setAreaLayoutListener(listener: ((area: Int) -> Unit)?) = synchronized(lock) {
        onAreaLayout = listener
    }

    private fun stopLocked() {
        handler.removeCallbacks(answerArea)
        pendingArea = null
        if (announced || lastAvailable) {
            publishPresenceLocked(available = false, area = lastArea, force = true)
        }
        clusterMapShown = false
        announced = false
        val remote = binder
        val stub = notifyStub
        if (remote != null && stub != null && subscribed) {
            runCatching { transactUnsubscribe(remote, carlanSubscribeEvent(), stub) }
        }
        subscribed = false
        notifyStub = null
        val cabin = cabinBinder
        val cabinStub = cabinNotifyStub
        if (cabin != null && cabinStub != null && cabinSubscribed) {
            runCatching { transactUnsubscribe(cabin, cabinSubscribeEvent(), cabinStub) }
        }
        cabinDeath?.let { recipient ->
            runCatching { cabin?.unlinkToDeath(recipient, 0) }
        }
        cabinDeath = null
        cabinSubscribed = false
        cabinNotifyStub = null
        cabinBinder = null
        handler.removeCallbacksAndMessages(null)
        val ctx = app
        if (ctx != null && (binder != null || binding)) {
            runCatching { ctx.unbindService(connection) }
        }
        binder = null
        binding = false
        client.release()
        client = DesayVdbClient()
        app = null
        // Keep onAreaLayout: JaecooClusterMeter owns it across presence restarts.
        Log.i(TAG, "cluster navi presence stopped")
    }

    /** Cluster Presentation / stream 111 visibility from the host. */
    fun setClusterMapShown(shown: Boolean) = synchronized(lock) {
        if (clusterMapShown == shown && announced == shown) return
        clusterMapShown = shown
        if (app == null) return
        publishPresenceLocked(available = shown, area = lastArea, force = true)
    }

    /**
     * Meter slot from `desay.broadcast.map.meter.interaction`.
     * @param available false when Desay sends `close_all_variants`
     * @param full true for full panel (`map_status=1` + `map_area=1`), else well
     */
    fun onMeterSlot(available: Boolean, full: Boolean) = synchronized(lock) {
        val area = if (full) AREA_FULL else AREA_WELL
        lastArea = area
        if (app != null) publishPresenceLocked(available = available, area = area, force = true)
    }

    /**
     * Instrument asked for a navi area (CarLan 721705 or CabinLan JSON).
     * Echo that area — do not invent a toggle from the wheel SMS key.
     */
    fun onAreaRequest(requestArea: Int) {
        if (!isHandledNaviArea(requestArea)) {
            Log.i(TAG, "ignore RequestNaviAreaDisplay=$requestArea")
            return
        }
        Log.i(TAG, "RequestNaviAreaDisplay=$requestArea → schedule area=$requestArea in ${AREA_ANSWER_DELAY_MS}ms")
        synchronized(lock) {
            pendingArea = requestArea
            lastArea = if (requestArea == AREA_WELL_ALT) AREA_WELL else requestArea
        }
        handler.removeCallbacks(answerArea)
        handler.postDelayed(answerArea, AREA_ANSWER_DELAY_MS)
    }

    /** Test hook. */
    internal fun resetForTest(publisher: ((VDEvent) -> Boolean)?, appContext: Context?) = synchronized(lock) {
        stopLocked()
        client = if (publisher != null) DesayVdbClient(publisher) else DesayVdbClient()
        app = appContext
        clusterMapShown = false
        announced = false
        lastArea = AREA_WELL
        lastAvailable = false
        pendingArea = null
        onAreaLayout = null
        if (appContext != null) {
            client.initialize(appContext)
            publishPresenceLocked(available = true, area = AREA_WELL, force = true)
        }
    }

    /** Test hook: run a pending delayed answer immediately. */
    internal fun flushPendingAreaAnswerForTest() {
        handler.removeCallbacks(answerArea)
        answerArea.run()
    }

    /** Parse CabinLan `CABIN_LAN_MSG_COMMON` JSON content for the area request. */
    fun parseCabinLanNaviArea(content: String?): Int? {
        if (content.isNullOrBlank()) return null
        val match = cabinLanAreaRegex.find(content) ?: return null
        return match.groupValues[1].toIntOrNull()
    }

    fun isHandledNaviArea(area: Int): Boolean =
        area == AREA_FULL || area == AREA_WELL || area == AREA_WELL_ALT

    private fun publishPresenceLocked(available: Boolean, area: Int, force: Boolean) {
        if (!force && lastAvailable == available && lastArea == area && announced == available) return
        lastAvailable = available
        lastArea = area
        val flag = if (available) "true" else "false"
        val cluster = VDNaviDisplayCluster()
        cluster.setNaviFrontDeskStatus(flag)
        cluster.setDisplayCluster(flag)
        cluster.setPerspective(0)
        cluster.setPerspectiveResult("false")
        cluster.setRequestDisplayNaviArea("false")
        val clusterOk = client.publish(VDNaviDisplayCluster.createEvent(cluster))

        var areaOk = true
        if (available) {
            val displayArea = VDNaviDisplayArea()
            displayArea.setNaviDisplayArea(area)
            displayArea.setNaviDisplayAreaResult("true")
            areaOk = client.publish(VDNaviDisplayArea.createEvent(displayArea))
            val digital = VDNaviDigitalInfo()
            digital.setNaviStatus(STATUS_AVAILABLE)
            client.publish(VDNaviDigitalInfo.createEvent(digital))
        }

        announced = available && clusterOk
        Log.i(
            TAG,
            "presence available=$available area=$area " +
                "clusterOk=$clusterOk areaOk=$areaOk",
        )
        if (available && !clusterOk) {
            handler.postDelayed({
                synchronized(lock) {
                    if (app != null && lastAvailable) {
                        publishPresenceLocked(available = true, area = lastArea, force = true)
                    }
                }
            }, RETRY_MILLIS)
        }
    }

    private fun ensureBoundLocked() {
        val ctx = app ?: return
        if (binder != null) {
            ensureSubscribedLocked()
            return
        }
        if (binding) return
        if (!packagePresent(ctx)) return
        binding = true
        val intent = Intent(DesayVdbClient.CARLAN_ACTION).setPackage(DesayVdbClient.CARLAN_PACKAGE)
        try {
            val ok = ctx.bindService(intent, connection, Context.BIND_AUTO_CREATE)
            if (!ok) {
                binding = false
                Log.w(TAG, "bindService(${DesayVdbClient.CARLAN_PACKAGE}) returned false")
            }
        } catch (e: Exception) {
            binding = false
            Log.w(TAG, "bindService failed: ${e.message}")
        }
    }

    private fun ensureCabinLanLocked() {
        if (cabinBinder != null) {
            ensureCabinSubscribedLocked()
            return
        }
        val remote = serviceManagerBinder(CABIN_LAN_SERVICE)
        if (remote == null) {
            Log.w(TAG, "CabinLan ServiceManager binder missing; will retry")
            handler.postDelayed({
                synchronized(lock) {
                    if (app != null && cabinBinder == null) ensureCabinLanLocked()
                }
            }, RETRY_MILLIS)
            return
        }
        val recipient = IBinder.DeathRecipient {
            synchronized(lock) {
                cabinBinder = null
                cabinSubscribed = false
                cabinNotifyStub = null
                cabinDeath = null
                Log.w(TAG, "CabinLan VDB died")
            }
            handler.postDelayed({
                synchronized(lock) {
                    if (app != null) ensureCabinLanLocked()
                }
            }, RETRY_MILLIS)
        }
        val linked = runCatching {
            remote.linkToDeath(recipient, 0)
            true
        }.getOrDefault(false)
        cabinBinder = remote
        cabinDeath = if (linked) recipient else null
        Log.i(TAG, "CabinLan VDB connected via ServiceManager")
        ensureCabinSubscribedLocked()
    }

    private fun ensureSubscribedLocked() {
        val remote = binder ?: return
        if (subscribed) return
        val stub = NotifyStub { event -> dispatchCarLan(event) }
        notifyStub = stub
        val ok = runCatching {
            transactSubscribe(remote, carlanSubscribeEvent(), stub)
            true
        }.onFailure { Log.w(TAG, "subscribe 721705 failed", it) }.getOrDefault(false)
        subscribed = ok
        if (ok) Log.i(TAG, "subscribed NAVIGATION_AREA_DISPLAY_REQUEST (721705)")
    }

    private fun ensureCabinSubscribedLocked() {
        val remote = cabinBinder ?: return
        if (cabinSubscribed) return
        val stub = NotifyStub { event -> dispatchCabinLan(event) }
        cabinNotifyStub = stub
        val ok = runCatching {
            transactSubscribe(remote, cabinSubscribeEvent(), stub)
            true
        }.onFailure { Log.w(TAG, "subscribe CabinLan 1114113 failed", it) }.getOrDefault(false)
        cabinSubscribed = ok
        if (ok) Log.i(TAG, "subscribed CabinLan CABIN_LAN_MSG_COMMON (1114113)")
    }

    private fun dispatchCarLan(event: VDEvent?) {
        if (event == null || event.id != VDNaviAreaDisplay.EVENT_ID) return
        val value = VDNaviAreaDisplay.getValue(event) ?: return
        Log.i(TAG, "721705 RequestNaviAreaDisplay=${value.requestNaviAreaDisplay}")
        onAreaRequest(value.requestNaviAreaDisplay)
    }

    private fun dispatchCabinLan(event: VDEvent?) {
        if (event == null || event.id != CABIN_LAN_MSG_COMMON) return
        val content = event.payload?.getString(CABIN_CONTENT_KEY)
        val area = parseCabinLanNaviArea(content)
        Log.i(TAG, "CabinLan 1114113 content=$content → area=$area")
        if (area != null) onAreaRequest(area)
    }

    private fun carlanSubscribeEvent(): VDEvent =
        VDEvent(VDNaviAreaDisplay.EVENT_ID, Bundle()).also { it.createTimeMillis() }

    private fun cabinSubscribeEvent(): VDEvent =
        VDEvent(CABIN_LAN_MSG_COMMON, Bundle()).also { it.createTimeMillis() }

    private fun packagePresent(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(DesayVdbClient.CARLAN_PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun serviceManagerBinder(name: String): IBinder? = try {
        val clazz = Class.forName("android.os.ServiceManager")
        val method = clazz.getMethod("getService", String::class.java)
        method.invoke(null, name) as? IBinder
    } catch (e: Exception) {
        Log.w(TAG, "ServiceManager.getService($name) failed: ${e.message}")
        null
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            synchronized(lock) {
                binder = service
                binding = false
                Log.i(TAG, "CarLan VDB connected for navi presence ($name)")
                ensureSubscribedLocked()
                if (lastAvailable || clusterMapShown) {
                    publishPresenceLocked(available = true, area = lastArea, force = true)
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            val retry: Boolean
            synchronized(lock) {
                binder = null
                binding = false
                subscribed = false
                notifyStub = null
                retry = app != null
                Log.w(TAG, "CarLan VDB disconnected (navi presence)")
            }
            if (retry) {
                handler.postDelayed({
                    synchronized(lock) {
                        if (app != null && binder == null) ensureBoundLocked()
                    }
                }, RETRY_MILLIS)
            }
        }
    }

    private fun transactSubscribe(remote: IBinder, event: VDEvent, notify: IBinder) {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(DesayVdbClient.IVDBUS_DESCRIPTOR)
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
            data.writeInterfaceToken(DesayVdbClient.IVDBUS_DESCRIPTOR)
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
