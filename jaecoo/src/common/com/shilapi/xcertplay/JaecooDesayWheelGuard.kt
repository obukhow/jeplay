package com.shilapi.xcertplay

import android.content.Context
import com.shilapi.xcertplay.hud.DesaySmsKeys

/** Pre-bind VR and call keys only. The instrument owns the steering-wheel circle. */
internal object JaecooDesayWheelGuard {
    fun ensure(context: Context) = DesaySmsKeys.prepare(context.applicationContext)
}
