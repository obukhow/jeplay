package com.shilapi.xcertplay.hud

import android.content.Context
import android.os.Bundle
import com.desaysv.ivi.vdb.event.VDEvent

/** Around-view (360°) via the Desay RVC VDB. */
class DesayRvcClient {
    private val client = DesayVdbClient(
        packageName = PACKAGE,
        serviceAction = ACTION,
        logLabel = "RVC",
        serviceMinEventId = null,
    )

    fun initialize(context: Context) = client.initialize(context)

    fun available(context: Context? = null): Boolean = client.available(context)

    fun release() = client.release()

    fun openAroundView(): Boolean {
        val event = VDEvent(AVM_ICON_PRESS, Bundle()).also { it.createTimeMillis() }
        return client.publish(event)
    }

    companion object {
        const val PACKAGE = "com.desaysv.ivi.vds.rvc"
        const val ACTION = "action.desaysv.ivi.vds.rvc.SERVICE"
        const val AVM_ICON_PRESS = 786834
    }
}
