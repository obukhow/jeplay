package com.shilapi.xcertplay.hud

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.desaysv.ivi.vdb.event.VDEvent

/**
 * Thin publisher/reader for Desay carinfo HVAC / seat setting.
 * Payload matches OEM SVHvac: `CMD_ID` + `VALUE` int array on the module event id.
 * Reads use IVDBus.get with `CMD_ID` only (OEM CarInfoProxy.e).
 */
class DesayHvacClient {
    private val client = DesayVdbClient(
        packageName = CARINFO_PACKAGE,
        serviceAction = CARINFO_ACTION,
        logLabel = "CarInfo-HVAC",
        serviceMinEventId = null,
    )

    fun initialize(context: Context) = client.initialize(context)

    fun available(context: Context? = null): Boolean = client.available(context)

    fun release() = client.release()

    fun send(moduleId: Int, cmdId: Int, value: Int): Boolean =
        send(moduleId, cmdId, intArrayOf(value))

    fun send(moduleId: Int, cmdId: Int, values: IntArray): Boolean {
        val payload = Bundle().apply {
            putInt(DesayHvacCodes.KEY_CMD_ID, cmdId)
            putIntArray(DesayHvacCodes.KEY_VALUE, values)
        }
        val event = VDEvent(moduleId, payload).also { it.createTimeMillis() }
        val ok = client.publish(event)
        if (!ok) {
            Log.w(TAG, "publish module=$moduleId cmd=$cmdId values=${values.contentToString()} failed")
        }
        return ok
    }

    fun sendHvac(cmdId: Int, value: Int): Boolean =
        send(DesayHvacCodes.MODULE_HVAC, cmdId, value)

    fun sendSeat(cmdId: Int, level: Int): Boolean =
        send(DesayHvacCodes.MODULE_CAR_SETTING, cmdId, level.coerceIn(0, 3))

    /** Read first VALUE int for [moduleId]/[cmdId], or null if get failed. */
    fun read(moduleId: Int, cmdId: Int): Int? {
        val values = readValues(moduleId, cmdId) ?: return null
        return values.firstOrNull()
    }

    fun readValues(moduleId: Int, cmdId: Int): IntArray? {
        val payload = Bundle().apply {
            putInt(DesayHvacCodes.KEY_CMD_ID, cmdId)
        }
        val request = VDEvent(moduleId, payload).also { it.createTimeMillis() }
        val reply = client.get(request) ?: return null
        return reply.payload?.getIntArray(DesayHvacCodes.KEY_VALUE)
    }

    fun readHvac(cmdId: Int): Int? = read(DesayHvacCodes.MODULE_HVAC, cmdId)

    fun readSeat(cmdId: Int): Int? = read(DesayHvacCodes.MODULE_CAR_SETTING, cmdId)

    /**
     * Ask OEM [HvacService] to show/hide the fullscreen climate overlay.
     * Not an Activity embed — system window. May be denied to non-system UIDs.
     */
    fun openOemPanel(context: Context, page: Int = 0): Boolean =
        startHvacService(context, DesayHvacCodes.TYPE_OPEN_PANEL, page)

    fun closeOemPanel(context: Context): Boolean =
        startHvacService(context, DesayHvacCodes.TYPE_CLOSE_PANEL, 0)

    private fun startHvacService(context: Context, type: String, page: Int): Boolean {
        val intent = Intent().apply {
            component = ComponentName(DesayHvacCodes.SVHVAC_PACKAGE, DesayHvacCodes.SVHVAC_SERVICE)
            putExtra(DesayHvacCodes.EXTRA_TYPE, type)
            putExtra(DesayHvacCodes.EXTRA_PAGE, page)
        }
        return try {
            val started = context.startForegroundService(intent) ?: context.startService(intent)
            started != null
        } catch (e: Exception) {
            Log.w(TAG, "HvacService $type failed: ${e.message}")
            false
        }
    }

    companion object {
        private const val TAG = "DiPlay-DesayHvac"
        const val CARINFO_PACKAGE = "com.desaysv.ivi.vds.carinfo"
        const val CARINFO_ACTION = "action.desaysv.ivi.vds.carinfo.SERVICE"
    }
}
