package com.shilapi.xcertplay.media

import android.content.Context
import android.util.Log
import com.shilapi.xcertplay.hud.BydOutputSettings
import com.shilapi.xcertplay.telecom.PhoneAudioRoute

/**
 * Desay call downlink needs the car's phone amp path. Holding HFP off (for mic) removes the
 * Telecom [android.media.AudioManager.MODE_IN_CALL] that normally opens that path, so JePlay
 * arms DSP [CHANNEL_PHONE], self-managed Telecom phone audio, and OEM-like `cp_phone` attrs.
 *
 * Default: [USAGE_VOICE_COMMUNICATION] + `key_car_audio_type=cp_phone` / `key_source_id=63` →
 * BUS03 / PhoneVolume (OEM live capture). If that path is silent from JePlay's UID, flip
 * [routeCallViaNavHeadrest] to true for the nav/BUS02 workaround.
 *
 * See [jaecoo/docs/AUDIO-PHONE-CALLS.md].
 */
object JaecooCallAudio {
    private const val TAG = "JePlay-CallAudio"

    /** Always treat CarPlay calls as needing the car's phone audio state on JePlay. */
    fun useCarPhoneAudio(): Boolean = true

    /**
     * Emergency fallback: play call downlink on the nav headrest path (BUS02 + nav usage/focus)
     * when OEM `cp_phone` tags leave BUS03 silent with HFP held off. Default **false** — use
     * [DesayAudioAttributes.telephonyDownlink] (phone volume group) instead.
     */
    fun routeCallViaNavHeadrest(): Boolean = false

    /** Before telephony capture/playback: HFP off, self-managed phone state on, DSP phone channel. */
    fun onTelephonyStarted(context: Context?) {
        val ctx = context?.applicationContext
        if (ctx != null) {
            JaecooHfpCallGuard.ensureHeldForCall(ctx)
            if (!BydOutputSettings.phoneAudioRoute(ctx)) {
                BydOutputSettings.setPhoneAudioRoute(ctx, true)
                Log.i(TAG, "enabled phone_audio_route_experimental for Desay call amp")
            }
            PhoneAudioRoute.attach(ctx)
            PhoneAudioRoute.settingsChanged(ctx)
            PhoneAudioRoute.carPlayCall(true)
        } else {
            Log.w(TAG, "telephony started without context; HFP/Telecom skipped")
        }
        DesayDspPhoneChannel.setPhoneActive(true)
        Log.i(
            TAG,
            "telephony downlink viaNavHeadrest=${routeCallViaNavHeadrest()} " +
                "oemCpPhone=${!routeCallViaNavHeadrest()}",
        )
    }

    /** Telephony stream ended; leave PhoneAudioRoute to [PhoneAudioRoute.carPlayCall] from call state. */
    fun onTelephonyStopped() {
        DesayDspPhoneChannel.setPhoneActive(false)
        Log.i(TAG, "telephony downlink released")
    }
}
