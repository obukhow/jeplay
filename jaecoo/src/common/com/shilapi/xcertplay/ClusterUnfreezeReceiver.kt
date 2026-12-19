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
 * Re-acknowledges one selected area only while CarPlay owns the map.
 * A pending instrument request takes priority. Requires DUMP (shell has it).
 */
class ClusterUnfreezeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION) return
        val area = intent.getIntExtra(
            EXTRA_NAVI_AREA,
            intent.getIntExtra("area", JaecooClusterNaviPresence.AREA_FULL),
        )
        Log.i(TAG, "unfreeze requested area=$area")
        System.out.println("UNFREEZE_RECEIVER area=$area")
        JaecooClusterNaviPresence.unfreezeMeter(area)
    }

    companion object {
        const val ACTION = "com.shilapi.xcertplay.action.UNFREEZE_CLUSTER"
        /** CarLan navi area (9/10) — not ambient-light `area`. */
        const val EXTRA_NAVI_AREA = "navi_area"
        private const val TAG = "DiPlay-ClusterUnfreeze"
    }
}
