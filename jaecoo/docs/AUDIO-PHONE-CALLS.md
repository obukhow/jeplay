# Desay CarPlay phone calls vs JePlay

Status: **both directions confirmed on car (2026-11-29, JePlay ≥ 0.2.21.60).**
Far end hears the driver; driver hears the far end in the **headrest**.

Working recipe (required while HFP is held off for mic):

| Direction | Path |
|-----------|------|
| **Uplink** | plain `MIC` (`JaecooTelephonyMic`) + **HEADSET_CLIENT held off** (`JaecooHfpCallGuard`) so Telecom never enters `MODE_IN_CALL` |
| **Downlink** | **nav headrest recipe** — `USAGE_ASSISTANCE_NAVIGATION_GUIDANCE` + prefer `BUS02_NAV_GUIDANCE` + nav focus (`JaecooCallAudio.routeCallViaNavHeadrest`) |

Stock OEM used `USAGE_VOICE_COMMUNICATION` → `BUS03_PHONE` → headrest. With HFP
held off, policy still selects `BUS03_PHONE` and PCM is written, but HAL has no
`phone-bus-speaker` — silent. Until a phone-bus path without HFP exists, JePlay
**borrows the nav guidance amp path** for call downlink.

Code: `JaecooCallAudio`, `JaecooHfpCallGuard`, `JaecooTelephonyMic`,
`DesayAudioAttributes.telephonyDownlink`, `DesayDspPhoneChannel` (best-effort),
hooks in `AndroidMediaSink` / `PhoneAudioRoute` (search `JAECOO` /
`viaNavHeadrest`).

Still open: music resume polish after hangup; revisit true `BUS03` once a
phone-bus path without HFP exists; optional mid-call OEM dump for mic parity.

## Call vs navigation overlap

Call downlink and turn-by-turn prompts share the **same** physical path:
`BUS02_NAV_GUIDANCE` + the same nav focus pool
(`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK` in `AudioFocusCoordinator.navigationTracks`).

If CarPlay starts a navigation prompt **during** a call:

- Both tracks can play on BUS02 at once — voices **mix in the headrest**, there
  is no exclusive lock and no JePlay ducking of call vs nav against each other.
- Cabin media still ducks under that shared nav focus (same as a normal prompt).
- This is the intentional trade-off of the HFP-off workaround; not yet
  special-cased (e.g. suppress nav prompts while telephony is active).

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
- Do **not** assume call = copy of nav recipe for its own sake; JePlay only
  copies the **nav headrest recipe** because HFP-off kills `BUS03` output.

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
| Downlink | `AudioChannel.PHONE` → `DesayAudioAttributes.telephonyDownlink` (nav usage) + prefer `BUS02` + nav focus. Best-effort Telecom phone route + DSP `CHANNEL_PHONE`. |
| Mic | Plain `MIC`, no communication mode (`JaecooTelephonyMic`). |
| HFP | `JaecooHfpCallGuard` holds HEADSET_CLIENT off while CarPlay is up / during telephony. |
| Speakerphone | `call_speakerphone` — phone/tablet earpiece fallback; **not** for car HU. |
| Resume | Mute on transient loss; no borrow protocol. JePlay default `disable_media_key_audio_focus=true`. |
| Call UI / keys | BYD dashboard/HUD helpers only — nothing in `jaecoo/` for Desay call state VDB. |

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

## Decision (2026-11-29, car-confirmed ≥ 0.2.21.60)

1. **Uplink (source):** OEM plain `MIC` + no communication mode
   (`JaecooTelephonyMic`, 0.2.21.47). `VOICE_COMMUNICATION` was silenced; plain
   `MIC` alone was **still** silent under HFP `MODE_IN_CALL`.
2. **Uplink (HFP):** while CarPlay is up, hold the car's **HEADSET_CLIENT**
   profile off (`JaecooHfpCallGuard`, 0.2.21.51) so Telecom never enters
   `MODE_IN_CALL` for the mirrored cellular call. Ordinary apps cannot capture
   during a voice call (Android concurrent-capture); OEM CarPlay is
   `sharedUserId=system` and is exempt. Disconnect keeps A2DP sink; no full
   Bluetooth radio restart. Needs ADB shell for `bluetooth_disabled_profiles`
   when the reflection disconnect is not enough to stop reconnects.
3. **Downlink:** after HFP is held off, `BUS03_PHONE` still gets PCM but HAL has
   no `phone-bus-speaker` (silent). JePlay plays call downlink with the **nav
   headrest recipe** (nav usage + prefer `BUS02` + nav focus) via
   `JaecooCallAudio.routeCallViaNavHeadrest` (shipped from 0.2.21.59; confirmed
   with 0.2.21.60). Best-effort Telecom phone route and DSP `CHANNEL_PHONE`.
4. **Overlap:** call and nav prompts share BUS02 — see above.
5. Settings (`call_echo_cancellation`, etc.) do not change bus routing.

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
| `BUS02_NAV_GUIDANCE` | nav / headrest path (**also call downlink while HFP off**) |
| **`BUS03_PHONE`** | phone / call (policy selects it; silent without HFP phone-bus-speaker) |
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

**Ear check (driver):** P1/P2 (phone bus) heard in the **headrest** when HFP /
phone amp path is alive; P3 media in the **cabin**. With HFP held off for mic,
P1-style tracks write to BUS03 but stay silent — use P4-style (nav) for audible
call downlink.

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

**Fix 3 (0.2.21.59 / confirmed 0.2.21.60):** `JaecooCallAudio.routeCallViaNavHeadrest`
— call downlink uses nav usage + BUS02 + nav focus. Both directions OK on car.

### Still open

- [ ] Music resume polish after hangup.
- [ ] Revisit true `BUS03` / phone-bus-speaker without HFP.
- [ ] Optional OEM CarPlay mid-call dump for mic parity.
- [ ] Optional: suppress or duck nav prompts while telephony is active (today they mix).
