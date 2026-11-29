package com.shilapi.xcertplay.media

/**
 * Desay / Jaecoo telephony microphone path.
 *
 * Stock OEM CarPlay records with plain [android.media.MediaRecorder.AudioSource.MIC] and does
 * not set [android.media.AudioManager.MODE_IN_COMMUNICATION]. JePlay's default
 * `VOICE_COMMUNICATION` + communication mode was **silenced** by concurrent-capture policy
 * during an HFP/CarPlay call (in-car 2026-11-29): HAL still saw speech on `BACK_MIC`, but the
 * app client got zeros (`silenced:true`, `peakDbfs=silent`) so the far end heard nothing.
 *
 * Always on for the JePlay overlay; see [jaecoo/docs/AUDIO-PHONE-CALLS.md].
 */
object JaecooTelephonyMic {
    /**
     * Prefer OEM plain MIC for CarPlay telephony **and** speechrecognition uplink.
     * After Enhanced Siri stops its MIC capture, `VOICE_RECOGNITION` opens but stays
     * silent (`peakDbfs=-90`); MIC hears again (same Puremic path as calls).
     */
    fun useOemMicPath(): Boolean = true

    /** Do not enter MODE_IN_COMMUNICATION; telecom/HFP already owns call audio. */
    fun skipCommunicationMode(): Boolean = true
}
