package com.shilapi.xcertplay.media

import android.content.Context
import android.util.Log
import com.shilapi.xcertplay.hud.BydOutputSettings
import com.shilapi.xcertplay.telecom.PhoneAudioRoute

/**
 * Desay call downlink needs the car's phone amp path. Holding HFP off (for mic) removes the
 * Telecom [android.media.AudioManager.MODE_IN_CALL] that normally opens that path, so JePlay
 * must hold its own self-managed Telecom call and arm DSP [CHANNEL_PHONE] while telephony plays.
 *
 * See [jaecoo/docs/AUDIO-PHONE-CALLS.md].
 */
object JaecooCallAudio {
    private const val TAG = "JePlay-CallAudio"

    /** Always treat CarPlay calls as needing the car's phone audio state on JePlay. */
    fun useCarPhoneAudio(): Boolean = true

    /**
     * Play call downlink on the nav headrest path (BUS02 + nav usage/focus). BUS03 stays
     * selected by policy for [android.media.AudioAttributes.USAGE_VOICE_COMMUNICATION], but
     * with HFP held off the HAL has no `phone-bus-speaker` route — PCM is written and silent.
     */
    fun routeCallViaNavHeadrest(): Boolean = true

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
        // DSP binder is best-effort (may be blocked for untrusted_app); nav-bus downlink is the reliable path.
        DesayDspPhoneChannel.setPhoneActive(true)
        Log.i(TAG, "telephony downlink viaNavHeadrest=${routeCallViaNavHeadrest()}")
    }

    /** Telephony stream ended; leave PhoneAudioRoute to [PhoneAudioRoute.carPlayCall] from call state. */
    fun onTelephonyStopped() {
        DesayDspPhoneChannel.setPhoneActive(false)
        Log.i(TAG, "telephony downlink released")
    }
}
