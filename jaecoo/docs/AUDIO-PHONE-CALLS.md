# Desay CarPlay phone calls vs JePlay

Status: **downlink routing confirmed on car (2026-11-29).**
`USAGE_VOICE_COMMUNICATION` → `BUS03_PHONE` → **driver headrest** (ear-checked).
JePlay already uses that usage for `AudioChannel.PHONE`, so no extra stream-63 /
prefer-bus recipe is required for call playback. Still open: mic path, music
resume after call, optional DSP `CHANNEL_PHONE`.

## Stock Desay CarPlay (reference extract)

Paths on this machine: `DesaySVCarPlay/sources/…` (see `agent_docs/` for the
local extract list).

### Microphone

- Telephony stream = CarPlay audio type **3**.
- `AudioPlayerRecordFactory.NormalAudioRecord` builds a plain `AudioRecord`.
- Mic source from platform `getSystemMicStream` → constant **1** =
  `MediaRecorder.AudioSource.MIC` for all streams including calls.
- No app-side `VOICE_COMMUNICATION` source / `MODE_IN_COMMUNICATION` in stock.
- Focus for phone: `USAGE_VOICE_COMMUNICATION`, content SPEECH, legacy stream
  **63**, `AUDIOFOCUS_GAIN_TRANSIENT`.
- Mic mute during call goes through OEM phone-mic status helpers.

### Call audio / «доголовник»

- Stock app does **not** explicitly pin calls to the headrest the way nav uses
  BUS02 + DSP nav/VR.
- Type 3 → stream **63**; cabin vs headrest is left to audio policy / amp.
- DSP constants exist (`VDValueDsp`): `CHANNEL_PHONE=5`, headrest modes
  0/1/2/3, `MODE_BT_PHONE` / `MODE_CAR_PHONE`, ECNR phone — **none** of these
  are written by stock CarPlay for the call track in the code we have.
- Do **not** assume call = copy of nav recipe. Injecting wrong tags for nav
  already sent guidance to the cabin; calls need their own in-car probe.

### Music resume after call

`AudioFocusHandler.handleMediaFocusChange`:

1. Media `AUDIOFOCUS_LOSS_TRANSIENT` → `PluginController.setSourceStatus(0, false)`
   and (if no other conflicting source) **borrow** `audioOff` to the iPhone
   (`ModeChangeType.BorrowID.ID_AUDIOOFF`).
2. Media `AUDIOFOCUS_GAIN` → **unborrow** + `setSourceStatus(0, true)` so the
   iPhone resumes.
3. Permanent loss clears borrow and sets source off; can-duck is ignored for
   this path.
4. Hands-free terminated / phone-source focus loss can also unborrow a
   `phoneCall` screen+audio borrow.

DiPlay/JePlay **never** send borrow / `setSourceStatus`. The iPhone usually
pauses/resumes itself when the telephony stream starts/stops; Android side only
mutes media volume on transient loss and may re-request focus on
`onIphonePlaying(true)`.

## What DiPlay / JePlay do today

| Piece | Behaviour |
|-------|-----------|
| Downlink | `AudioChannel.PHONE` → `USAGE_VOICE_COMMUNICATION`. No stream 63, no DSP phone, no preferred bus. `tagDesayNavigation` only tags MEDIA + NAV. |
| Mic | On telephony: often `MODE_IN_COMMUNICATION` + `VOICE_COMMUNICATION`; with experimental car phone Telecom route → `VOICE_RECOGNITION` (BYD-oriented). Speex AEC / voice filter optional. |
| Speakerphone | `call_speakerphone` — phone/tablet earpiece fallback; **not** for car HU. |
| Resume | Mute on transient loss; no borrow protocol. JePlay default `disable_media_key_audio_focus=true`. |
| Call UI / keys | BYD dashboard/HUD helpers only — nothing in `jaecoo/` for Desay call state VDB. |

### Settings that touch calls (none route to headrest)

| Setting key | Effect |
|-------------|--------|
| `phone_audio_route_experimental` | Self-managed Telecom call (BYD echo path). Unknown on Desay. |
| `phone_audio_route_apps_experimental` | Same for other VoIP apps. |
| `call_echo_cancellation` | Speex AEC. |
| `call_voice_filter` | Bass cut. |
| `call_speakerphone` | Built-in loudspeaker — leave off in car. |
| `car_bluetooth_audio` | Cabin BT / mic path. |
| `audio_focus_*` / `disable_media_key_audio_focus` | Media focus only. |

`jaecoo/assets/diplay-settings-defaults.json` does **not** turn on phone-audio
route or call speakerphone.

## Decision (2026-11-29, updated after live call)

1. **Downlink / headrest:** done by existing `USAGE_VOICE_COMMUNICATION` →
   `BUS03_PHONE`. No PHONE twin of the nav BUS02 recipe.
2. **Uplink (source):** JePlay overlay uses OEM plain `MIC` + no communication
   mode (`JaecooTelephonyMic`, 0.2.21.47). `VOICE_COMMUNICATION` was silenced;
   plain `MIC` alone was **still** silent under HFP `MODE_IN_CALL`.
3. **Uplink (HFP):** while CarPlay is up, hold the car's **HEADSET_CLIENT**
   profile off (`JaecooHfpCallGuard`, 0.2.21.51) so Telecom never enters
   `MODE_IN_CALL` for the mirrored cellular call. Ordinary apps cannot capture
   during a voice call (Android concurrent-capture); OEM CarPlay is
   `sharedUserId=system` and is exempt. Disconnect keeps A2DP sink; no full
   Bluetooth radio restart. Needs ADB shell for `bluetooth_disabled_profiles`
   when the reflection disconnect is not enough to stop reconnects.
4. **Downlink amp (0.2.21.54):** after HFP is held off, AudioTrack still routes
   to `BUS03_PHONE` and writes PCM, but HAL logs
   `unable to find path 'phone-bus-speaker'` and the headrest stays silent.
   JePlay forces the self-managed Telecom phone route (`JaecooCallAudio` /
   `PhoneAudioRoute`) so the car re-enters phone audio state **owned by JePlay**
   (mic stays unsiled), and arms DSP `CHANNEL_PHONE=5` (`DesayDspPhoneChannel`).
5. **Still open after both directions work:** music resume polish.
6. Settings (`call_echo_cancellation`, etc.) do not change bus routing.

## Source chats

- [Desay call functionality review](72d7db79-ac8e-4752-a247-d45f2d9f2c7c)
- [CarPlay audio routing](c4197fda-b6da-495e-bc3b-a696cf23e5e8) (policy background)

## In-car probe (2026-11-29, DesaySV / JePlay 0.2.21.42)

ADB on `DesaySV` (`G7PH_CHERY_T26…`). JePlay `CarPlayHostActivity` up; OEM
CarPlay **disabled** (`enabled=3`); HFP client connected to iPhone; no live call
(`In ring or call: false`).

### Buses (from `dumpsys media.audio_policy`)

| Bus | Role |
|-----|------|
| `BUS00_MEDIA` | media |
| `BUS02_NAV_GUIDANCE` | nav / headrest path |
| **`BUS03_PHONE`** | phone / call |
| `BUS13_RING` | `USAGE_CP_RING` |
| `BUS11_TTS_VR` | Siri / VR / assistant |
| `BUS04_INPUT` | cabin mic input bus |

**Audio Policy Mix 5** → device `BUS03_PHONE` matches:

- `USAGE_VOICE_COMMUNICATION` (+ signalling)
- `USAGE_CP_PHONE` / `USAGE_HICAR_PHONE`
- `USAGE_XCALL` / `BCALL` / `ICALL` / IM / telephony ringtone

So plain `USAGE_VOICE_COMMUNICATION` (what JePlay already uses for
`AudioChannel.PHONE`) is enough for policy to pick the phone bus — **no**
legacy stream 63 and **no** `setPreferredDevice` required for routing.

### Tone probes (`ru.jeplay.app.PROBE_AUDIO`)

| Label | Attrs | `routedDevice` |
|-------|-------|----------------|
| P1_voice | usage=2 VOICE_COMMUNICATION, SPEECH, Builder, focus | **`BUS03_PHONE`** |
| P2_s63 | same + `AudioTrack(stream=63)` ctor | **`BUS03_PHONE`** |
| P3_media | USAGE_MEDIA | `BUS00_MEDIA` |
| P4_nav | USAGE_NAV + prefer BUS02 | `BUS02_NAV_GUIDANCE` |

**Ear check (driver):** P1/P2 (phone bus) heard in the **headrest** first; later
P3 media heard in the **cabin**. So `BUS03_PHONE` is the headrest phone path,
parallel to nav’s `BUS02_NAV_GUIDANCE`.

**Implication:** call **downlink** needs no new Desay attribute recipe — keep
`USAGE_VOICE_COMMUNICATION` (current JePlay). Do **not** pin calls to BUS02
(nav). Stream 63 is optional/redundant for routing on this HU.

### Live JePlay call (2026-11-29 ~17:27)

Outgoing call via CarPlay; far end **could not hear** the driver. Downlink OK
(JePlay `AudioTrack` `USAGE_VOICE_COMMUNICATION` / headrest).

| Observation | Value |
|-------------|--------|
| Telecom | HFP client call `TC@1` (`HfpClientConnectionService`), dialing |
| System | `In ring or call: true`; telecom holds `GAIN_TRANSIENT` LOCK on VOICE |
| JePlay mode | `setMode(MODE_IN_COMMUNICATION)` |
| Mic source | `VOICE_COMMUNICATION` @ 48 kHz mono |
| AudioService | session **silenced:true** (AEC+NS attached) |
| Flinger | client track `Sil=s`; HAL input on `AUDIO_DEVICE_IN_BACK_MIC` still saw speech (~−37 dBFS) |
| JePlay stats | `peakDbfs=silent`, `emptyEncodedFrames` high, UDP still sent |
| Privileged mic | `carstate` keeps `MIC` 8ch `silenced:false` (uid 1000) |

**Root cause:** concurrent-capture policy silences JePlay’s recording while a
phone/HFP call is active. HAL hears the cabin mic; the app client gets zeros.
OEM CarPlay is `sharedUserId=system` and uses plain **`MIC`** without
`MODE_IN_COMMUNICATION` — different privilege/path.

**Fix 1 (JePlay 0.2.21.47):** `JaecooTelephonyMic` — telephony uses plain `MIC`,
skips `MODE_IN_COMMUNICATION`, leaves platform AEC/NS off (OEM-like). Hooks in
`MicrophoneUplink` / `AndroidMediaSink` (`// JAECOO`).

**Re-test 0.2.21.47 (~17:37):** `source=MIC` as intended, but still
`peakDbfs=silent`. Telecom still set `MODE_IN_CALL` from HFP client call
`TC@2`. Plain MIC is not enough while a voice call is active — Android only
lets accessibility / privileged capture during `MODE_IN_CALL` /
`MODE_IN_COMMUNICATION`.

**Fix 2 (JePlay 0.2.21.51):** `JaecooHfpCallGuard` — on CarPlay session start
and again before telephony `AudioRecord`, disconnect HEADSET_CLIENT and set
`bluetooth_disabled_profiles` bit `1<<16` (via ADB shell when needed). In-car
probe: that bitmask + BT profile reload removes `HeadsetClientService` while
`A2dpSink` stays connected. OEM CarPlay also disconnects HEADSET_CLIENT
explicitly (system UID).

**Re-test on car:** during a call, `dumpsys audio` must show **no**
`MODE_IN_CALL` from telecom; JePlay mic `source=MIC` with `peakDbfs` not
`silent` / `silenced:false`. Log lines `HFP: hold off for CarPlay calls`.

Media came back after hangup (`audioType=media` ~17:28:12); full resume/focus
reassert still worth a dedicated check.

**Re-test 0.2.21.53 uplink OK / downlink silent (~18:00):** mic
`peakDbfs=-12` `silenced:false`; CALL track `routedDeviceAddress=BUS03_PHONE`
`playing=true` writing frames; HAL `phone-playback` →
`unable to find path 'phone-bus-speaker'`; volume knob adjusted **music** DSP
channel. Fix 3 in 0.2.21.54.

### Still open

- [ ] Confirm 0.2.21.54 both directions (mic + headrest downlink).
- [ ] Optional OEM CarPlay mid-call dump for mic parity.
- [ ] Music resume polish after hangup.
