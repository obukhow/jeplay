package com.shilapi.xcertplay.hud

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.desaysv.ivi.vdb.event.id.carlan.bean.VDNaviDisplayArea
import com.desaysv.ivi.vdb.event.id.carlan.bean.VDNaviDisplayCluster

/** Main-thread state shared by the meter receiver, Presentation and CarLan callback. */
object JaecooClusterNaviPresence {
    private const val TAG = "DiPlay-JaecooNavi"
    private const val AREA_ANSWER_DELAY_MS = 400L
    private const val DUPLICATE_MS = 500L
    const val AREA_CLOSED = 1
    /** Full-panel area when `map_status=1` and `map_area=1`. */
    const val AREA_FULL = 10
    /** Well / small-window area. */
    const val AREA_WELL = 9
    private val handler = Handler(Looper.getMainLooper())
    private var bus: DesayClusterBus? = null
    private var announced = false
    private var pendingArea: Int? = null
    private var lastAnswer: Int? = null
    private var lastAnswerAt = 0L
    private var carPlayOwnsClusterMap = false
    private var onAreaLayout: ((area: Int) -> Unit)? = null

    private val answerArea = Runnable {
        val area = pendingArea ?: return@Runnable
        pendingArea = null
        answer(area, updateLayout = true)
    }

    fun start(context: Context) {
        if (bus == null) {
            bus = DesayClusterBus(context.applicationContext, ::onAreaRequest, ::announceIfReady) {
                cancelRequests()
                announced = false
            }
        }
        bus?.start()
    }

    fun stop() {
        setCarPlayOwnsClusterMap(false)
        cancelRequests()
        bus?.close()
        bus = null
    }

    fun setAreaLayoutListener(listener: ((area: Int) -> Unit)?) {
        onAreaLayout = listener
    }

    fun setCarPlayOwnsClusterMap(owns: Boolean) {
        if (owns == carPlayOwnsClusterMap) return
        carPlayOwnsClusterMap = owns
        lastAnswer = null
        if (owns) {
            announceIfReady()
        } else {
            // Finish a live request before dropping its window. An old FULL must
            // neither keep the instrument waiting nor reopen a replacement window.
            val area = pendingArea
            cancelRequests()
            if (area != null) answer(area, updateLayout = false)
            if (announced) {
                publishCluster(false)
                announced = false
            }
        }
        Log.i(TAG, "carPlayOwnsClusterMap=$owns")
    }

    // The instrument may still have our negative reply from before CarPlay attached.
    // A pending request already carries availability in its ordered area + cluster reply.
    private fun announceIfReady() {
        if (!carPlayOwnsClusterMap || announced || pendingArea != null) return
        announced = publishCluster(true)
        if (announced) Log.i(TAG, "CarLan map ready DisplayCluster=true")
    }

    /** A newer meter close or non-map request supersedes even a scheduled FULL. */
    fun cancelRequests() {
        handler.removeCallbacks(answerArea)
        pendingArea = null
        lastAnswer = null
    }

    private fun onAreaRequest(area: Int) {
        Log.i(TAG, "721705 RequestNaviAreaDisplay=$area owns=$carPlayOwnsClusterMap")
        if (!JaecooClusterMapPolicy.isMapArea(area)) {
            cancelRequests()
            if (area == AREA_CLOSED && carPlayOwnsClusterMap) onAreaLayout?.invoke(area)
            return
        }
        // Repeated notifications must not push the first answer into the future.
        if (pendingArea == area) return
        if (pendingArea == null && lastAnswer == area &&
            SystemClock.elapsedRealtime() - lastAnswerAt < DUPLICATE_MS) return
        handler.removeCallbacks(answerArea)
        pendingArea = area
        handler.postDelayed(answerArea, AREA_ANSWER_DELAY_MS)
    }

    /** Explicit diagnostic recovery only. Never queue a second, opposite area. */
    fun unfreezeMeter(preferredArea: Int = AREA_FULL) {
        if (!carPlayOwnsClusterMap || !JaecooClusterMapPolicy.isMapArea(preferredArea)) return
        if (pendingArea == null) answer(preferredArea, updateLayout = false)
    }

    private fun answer(area: Int, updateLayout: Boolean) {
        val available = carPlayOwnsClusterMap
        val displayArea = VDNaviDisplayArea()
        displayArea.setNaviDisplayArea(area)
        // A real request before CarPlay starts gets a negative result, not a
        // transient DisplayCluster=true that could displace another widget.
        displayArea.setNaviDisplayAreaResult(available.toString())
        val areaOk = bus?.publish(VDNaviDisplayArea.createEvent(displayArea)) == true
        val clusterOk = areaOk && publishCluster(available)
        Log.i(TAG, "answer area=$area available=$available areaOk=$areaOk clusterOk=$clusterOk")
        if (!clusterOk) return
        lastAnswer = area
        lastAnswerAt = SystemClock.elapsedRealtime()
        announced = available
        // Do not mirror a broadcast back to ourselves or overwrite HUD guidance (721701).
        if (available && updateLayout) onAreaLayout?.invoke(area)
    }

    private fun publishCluster(available: Boolean): Boolean {
        val flag = if (available) "true" else "false"
        val cluster = VDNaviDisplayCluster()
        cluster.setNaviFrontDeskStatus(flag)
        cluster.setDisplayCluster(flag)
        cluster.setPerspective(0)
        cluster.setPerspectiveResult("false")
        cluster.setRequestDisplayNaviArea("false")
        return bus?.publish(VDNaviDisplayCluster.createEvent(cluster)) == true
    }
}
