package com.shilapi.xcertplay.hud

import com.desaysv.ivi.vdb.event.id.sms.VDValueAction
import com.desaysv.ivi.vdb.event.id.sms.VDValueKey

/** Pure policy for Desay SMS steering-wheel keys → CarPlay actions. */
object DesaySmsKeyPolicy {
    enum class CallKeyAction { NONE, ANSWER, HANG_UP }

    /** Short click on the VR / voice key (same edge the OEM voice key uses). */
    fun opensSiri(type: Int, action: Int): Boolean =
        type == VDValueKey.KEYCODE_VR && action == VDValueAction.ACTION_RELEASE

    /**
     * Jaecoo steering-wheel circle: Desay SMS [VDValueKey.KEYCODE_PLAY_OR_PAUSE] long-press
     * asks the meter for WELL↔FULL. Fire once on [VDValueAction.ACTION_LONG_PRESS] only —
     * [VDValueAction.ACTION_LONG_RELEASE] arrives ~1 s later and must not toggle back.
     * Short press stays free for media play/pause.
     *
     * Needed when CabinLan ServiceManager is blocked for untrusted apps (SELinux) and
     * CarLan 721705 never arrives — without an area answer the instrument freezes.
     */
    fun togglesClusterMapMode(type: Int, action: Int): Boolean =
        type == VDValueKey.KEYCODE_PLAY_OR_PAUSE &&
            action == VDValueAction.ACTION_LONG_PRESS

    /**
     * During a CarPlay call, OEM remaps media prev/next to hang-up / answer. With JePlay the
     * platform may not remap, so we treat SMS [VDValueKey.KEYCODE_MEDIA_PREVIOUS] /
     * [VDValueKey.KEYCODE_MEDIA_NEXT] the same way on release while a call card is present.
     */
    fun callKeyAction(type: Int, action: Int, callActive: Boolean): CallKeyAction {
        if (!callActive || action != VDValueAction.ACTION_RELEASE) return CallKeyAction.NONE
        return when (type) {
            VDValueKey.KEYCODE_MEDIA_PREVIOUS,
            VDValueKey.KEYCODE_HANGUP_PHONE,
            -> CallKeyAction.HANG_UP
            VDValueKey.KEYCODE_MEDIA_NEXT,
            VDValueKey.KEYCODE_ANSWER_PHONE,
            -> CallKeyAction.ANSWER
            else -> CallKeyAction.NONE
        }
    }
}
