package com.shilapi.xcertplay

import android.content.Context
import com.shilapi.xcertplay.hud.DesaySmsKeys
import com.shilapi.xcertplay.hud.JaecooClusterNaviPresence

/**
 * Keep Desay SMS subscribed for the steering-wheel circle even before CarPlay.
 *
 * CabinLan `1114113` is often SELinux-blocked for data-app installs; without an SMS
 * LONG_PRESS handler QNX waits forever after [RequestNaviAreaDisplay] and freezes the
 * meter. [CarPlayMediaKeys] upgrades this with VR/call callbacks while a session is up
 * and must restore this guard on detach instead of [DesaySmsKeys.stop].
 */
internal object JaecooDesayWheelGuard {
    fun ensure(context: Context) {
        val app = context.applicationContext
        DesaySmsKeys.start(
            app,
            onVrRelease = { /* Siri only while CarPlayMediaKeys is attached */ },
            onClusterMapMode = {
                JaecooClusterNaviPresence.onCircleMapMode(
                    presentationIsWell = JaecooClusterMeter.showsWell(app),
                    allowed = JaecooClusterMeter.allowsCircleMapToggle(app),
                )
            },
        )
    }
}
