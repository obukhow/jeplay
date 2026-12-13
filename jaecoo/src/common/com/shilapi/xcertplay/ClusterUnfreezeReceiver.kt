package com.shilapi.xcertplay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.shilapi.xcertplay.hud.JaecooClusterNaviPresence

/**
 * ADB recovery when the instrument freezes waiting for a CarLan area answer:
 * `am broadcast -a com.shilapi.xcertplay.action.UNFREEZE_CLUSTER -f 0x01000000`
 *
 * Publishes 721699+721702 for FULL then WELL so QNX can leave the pending
 * RequestNaviAreaDisplay wait. Requires DUMP (shell has it).
 */
class ClusterUnfreezeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION) return
        val app = context.applicationContext
        val area = intent.getIntExtra(
            EXTRA_NAVI_AREA,
            intent.getIntExtra("area", JaecooClusterNaviPresence.AREA_FULL),
        )
        Log.i(TAG, "unfreeze requested area=$area")
        System.out.println("UNFREEZE_RECEIVER area=$area")
        JaecooClusterNaviPresence.start(app)
        JaecooClusterNaviPresence.unfreezeMeter(area)
    }

    companion object {
        const val ACTION = "com.shilapi.xcertplay.action.UNFREEZE_CLUSTER"
        /** CarLan navi area (9/10/11) — not ambient-light `area`. */
        const val EXTRA_NAVI_AREA = "navi_area"
        private const val TAG = "DiPlay-ClusterUnfreeze"
    }
}
