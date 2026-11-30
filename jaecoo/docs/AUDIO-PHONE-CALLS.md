# Desay CarPlay phone calls vs JePlay

Status: **both directions + volume + wheel keys confirmed on car
(JePlay ≥ 0.2.21.68, 2026-11-30).**

## How we got there (recipe that works)

JePlay is not `sharedUserId=system`, so a stock-like call needs three layers:

1. **Mic:** plain `MIC`, no `MODE_IN_COMMUNICATION` (`JaecooTelephonyMic`).
2. **Keep Android out of `MODE_IN_CALL`:** hold the car’s **HEADSET_CLIENT** off
   while CarPlay is up (`JaecooHfpCallGuard` + `bluetooth_disabled_profiles`
   bit `1<<16` when needed). Otherwise concurrent-capture zeroes the app’s
   `AudioRecord` even though the HAL still hears the cabin mic.
3. **Downlink on the phone amp (not nav):** mirror OEM focus/attrs from a live
   stock-CarPlay capture — `USAGE_VOICE_COMMUNICATION` + Bundle
   `key_car_audio_type=cp_phone`, `key_source_id=63`, prefer `BUS03_PHONE`.
   That puts the track on ExtCarAudioService **groupId=4** / DSP **PhoneVolume**,
   so the volume knob raises/lowers the far end (media bar stays put).

Wheel keys (OEM remaps prev→hangup at platform level when *it* sees a call;
JePlay may not get that remap): subscribe Desay SMS VDB and on release while a
CarPlay call card is present map **prev / hangup → `endCall()`**,
**next / answer → `answerCall()`** (`DesaySmsKeys` + `DesaySmsKeyPolicy`,
wired from `CarPlayMediaKeys`).

| Direction | Path |
|-----------|------|
| **Uplink** | `MIC` + HFP hold-off |
| **Downlink** | `cp_phone` + source **63** + prefer `BUS03_PHONE` (`DesayAudioAttributes.telephonyDownlink`) |
| **Volume** | same phone group as OEM (`PhoneVolume` / BUS03 gain) |
| **Keys** | SMS prev→hang up, next→answer |
| **Fallback** | `JaecooCallAudio.routeCallViaNavHeadrest() = true` → nav/BUS02 (used briefly in 0.2.21.59–60 when BUS03 was silent under HFP-off *without* `cp_phone` tags) |

Also on telephony start: self-managed Telecom phone route + best-effort DSP
`CHANNEL_PHONE` (`PhoneAudioRoute`, `DesayDspPhoneChannel`).

Code entry points: `JaecooCallAudio`, `JaecooHfpCallGuard`, `JaecooTelephonyMic`,
`DesayAudioAttributes`, `DesaySmsKeys`, hooks in `AndroidMediaSink` /
`CarPlayMediaKeys` (search `JAECOO` / `cp_phone` / `viaNavHeadrest`).

## Call vs navigation overlap

Default path: call on **BUS03**, nav prompts on **BUS02** — separate amp groups.
Nav-fallback only (if ever re-enabled): call and TBT share BUS02 and can mix.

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
- Live OEM uses `cp_phone` + `key_source_id=63` (not a bare stream-63 ctor).
  JePlay mirrors those tags by default; nav/BUS02 is only a fallback.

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

## What DiPlay / JePlay do today (Jaecoo)

| Piece | Behaviour |
|-------|-----------|
| Downlink | Default: `telephonyDownlink` (`cp_phone` + source 63) + prefer `BUS03_PHONE`. Fallback: `telephonyDownlinkViaNav` + BUS02. Telecom phone route + DSP `CHANNEL_PHONE` on telephony start. |
| Mic | Plain `MIC`, no communication mode (`JaecooTelephonyMic`). |
| HFP | `JaecooHfpCallGuard` holds HEADSET_CLIENT off while CarPlay is up / during telephony. |
| Speakerphone | `call_speakerphone` — phone/tablet earpiece fallback; **not** for car HU. |
| Resume | Mute on transient loss; no borrow protocol. JePlay default `disable_media_key_audio_focus=true`. |
| Call UI / keys | Desay SMS prev/next → hang up / answer while call active. BYD call-key helpers remain for other HU. |

### Settings that touch calls (none route to headrest)

| Setting key | Effect |
|-------------|--------|
| `phone_audio_route_experimental` | Self-managed Telecom call (BYD echo path). JePlay enables for Desay call amp on telephony start. |
| `phone_audio_route_apps_experimental` | Same for other VoIP apps. |
| `call_echo_cancellation` | Speex AEC. |
| `call_voice_filter` | Bass cut. |
| `call_speakerphone` | Built-in loudspeaker — leave off in car. |
| `car_bluetooth_audio` | Cabin BT / mic path. |
| `audio_focus_*` / `disable_media_key_audio_focus` | Media focus only. |

`jaecoo/assets/diplay-settings-defaults.json` does **not** turn on phone-audio
route or call speakerphone at install; telephony start may enable the
experimental Telecom route for the call amp.

## Decision (car-confirmed: uplink/downlink ≥ 0.2.21.60; OEM bus + keys ≥ 0.2.21.68)

1. **Uplink (source):** OEM plain `MIC` + no communication mode
   (`JaecooTelephonyMic`, 0.2.21.47). `VOICE_COMMUNICATION` was silenced; plain
   `MIC` alone was **still** silent under HFP `MODE_IN_CALL`.
2. **Uplink (HFP):** while CarPlay is up, hold the car's **HEADSET_CLIENT**
   profile off (`JaecooHfpCallGuard`, 0.2.21.51) so Telecom never enters
   `MODE_IN_CALL`. Ordinary apps cannot capture during a voice call (Android
   concurrent-capture); OEM CarPlay is `sharedUserId=system` and is exempt.
   Disconnect keeps A2DP sink. May need ADB shell for
   `bluetooth_disabled_profiles` when reflection disconnect is not enough.
3. **Downlink interim (0.2.21.59–60):** nav/BUS02 while HFP off — audible, but
   volume knob did not track PhoneVolume.
4. **Downlink final (0.2.21.68):** OEM tags `cp_phone` + `key_source_id=63` +
   prefer BUS03 (from stock capture). Audible **and** volume keys work from
   JePlay’s UID — tags were enough without system UID.
5. **Keys (0.2.21.68):** Desay SMS prev/next (and hangup/answer codes) →
   `endCall` / `answerCall` while a call card is present — confirmed on wheel.
6. Settings (`call_echo_cancellation`, etc.) do not change bus routing.

## Source chats

- [Desay call functionality review](72d7db79-ac8e-4752-a247-d45f2d9f2c7c)
- [CarPlay audio routing](c4197fda-b6da-495e-bc3b-a696cf23e5e8) (policy background)

## In-car probe history (2026-11-29)

ADB on `DesaySV` (`G7PH_CHERY_T26…`). JePlay `CarPlayHostActivity` up; OEM
CarPlay **disabled** (`enabled=3`).

### Buses (from `dumpsys media.audio_policy`)

| Bus | Role |
|-----|------|
| `BUS00_MEDIA` | media |
| `BUS02_NAV_GUIDANCE` | nav / headrest (call **fallback** only) |
| **`BUS03_PHONE`** | phone / call + PhoneVolume (JePlay default with `cp_phone` tags) |
| `BUS13_RING` | `USAGE_CP_RING` |
| `BUS11_TTS_VR` | Siri / VR / assistant |
| `BUS04_INPUT` | cabin mic input bus |

**Audio Policy Mix 5** → device `BUS03_PHONE` matches:

- `USAGE_VOICE_COMMUNICATION` (+ signalling)
- `USAGE_CP_PHONE` / `USAGE_HICAR_PHONE`
- `USAGE_XCALL` / `BCALL` / `ICALL` / IM / telephony ringtone

### Tone probes (`ru.jeplay.app.PROBE_AUDIO`)

| Label | Attrs | `routedDevice` |
|-------|-------|----------------|
| P1_voice | usage=2 VOICE_COMMUNICATION, SPEECH, Builder, focus | **`BUS03_PHONE`** |
| P2_s63 | same + `AudioTrack(stream=63)` ctor | **`BUS03_PHONE`** |
| P3_media | USAGE_MEDIA | `BUS00_MEDIA` |
| P4_nav | USAGE_NAV + prefer BUS02 | `BUS02_NAV_GUIDANCE` |

**Ear check (driver):** P1/P2 (phone bus) heard in the **headrest** when the
phone amp path is armed; P3 media in the **cabin**. Plain VOICE usage under
HFP-off used to write BUS03 silently (`phone-bus-speaker` missing); OEM
`cp_phone` + source 63 from JePlay (0.2.21.68) opens that path without HFP.

### Live call timeline

Outgoing call via CarPlay; early builds: far end **could not hear** the driver
while downlink on BUS03 still worked (before HFP hold-off).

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

**Root cause (uplink):** concurrent-capture policy silences JePlay’s recording
while a phone/HFP call is active. HAL hears the cabin mic; the app client gets
zeros. OEM CarPlay is `sharedUserId=system` and uses plain **`MIC`** without
`MODE_IN_COMMUNICATION` — different privilege/path.

**Fix 1 (0.2.21.47):** `JaecooTelephonyMic` — plain `MIC`, no
`MODE_IN_COMMUNICATION`. Still silent under HFP `MODE_IN_CALL`.

**Fix 2 (0.2.21.51):** `JaecooHfpCallGuard` — disconnect HEADSET_CLIENT +
`bluetooth_disabled_profiles` bit `1<<16`. Uplink works; downlink on BUS03
writes PCM but HAL `unable to find path 'phone-bus-speaker'`.

**Fix 3 (0.2.21.59 / confirmed 0.2.21.60):** temporary nav/BUS02 downlink while
HFP off — both directions OK, volume knob wrong group.

**Fix 4 (0.2.21.68, car-confirmed):** OEM `cp_phone` + source 63 + prefer BUS03
(`telephonyDownlink`, `routeCallViaNavHeadrest=false`) + Desay SMS prev/next →
hang up / answer. Both directions, PhoneVolume, and wheel keys OK on JePlay.

### OEM live call capture (2026-11-30, stock `com.desaysv.vehicle.carplayapp`)

What we copied into JePlay (local capture under `agent_docs/oem-call-capture/`):

| Piece | OEM behaviour |
|-------|----------------|
| Stream | CarPlay `telephony` / streamType **100** → native type **3** |
| Downlink attrs | `USAGE_VOICE_COMMUNICATION` + bundle **`key_car_audio_type=cp_phone`**, **`key_source_id=63`** (`SvCarAudioType` / focus `stream=cp_phone`) |
| Bus / volume | `ExtCarAudioService` **groupId=4** → DSP **`PhoneVolume`** → HAL gain on **`BUS03_PHONE`**. Media volume UI stays unchanged. |
| Mic | `AUDIO_SOURCE_MIC` @ 48 kHz; process **uid 1000** (system). Telecom `In ring or call` stayed **false** (no HFP client Telecom call). |
| Steering prev | Platform remaps to **`PHONE_HANG_UP`** (`systemKeyCode: 14`); JePlay instead handles SMS media prev/next itself. |

### Still open

- [ ] Music resume polish after hangup.
