# Desay media + navigation audio (JePlay)

Status: **implemented** for media hold and nav → driver headrest. Channel-number
settings are hidden/ignored on Jaecoo.

Code: `DesayAudioAttributes`, `DesayDspNavChannel`, hooks in
`AndroidMediaSink` / `AudioChannelMapping` (search `JAECOO`).

## How stock Desay classifies streams

Native `libcarplayunit.so` maps AirPlay `audioType` + stream type →
`AudioTypeEnum` 0–8, then Java asks the platform for `AudioAttributes`
(legacy stream + often `key_source_id`). The CarPlay APK has **no** headrest
code; stock nav→headrest is policy on usage/stream **62**. Stock **Android Auto**
arms DSP `CHANNEL_VR` (4) on type-6 focus; stock CarPlay does not.

| AirPlay `audioType` | Native type (typical) |
|---------------------|----------------------:|
| `media` / `measurement` | 0 |
| `telephony` | 3 |
| `alert` | 2 |
| `default` on alt stream **101** | 6 (log: forced to alert; nav prompts) |
| `speechRecognition` / AuxIn | 4 / 7 / 8 depending on stream 106/107 |
| `soundEffect` | 5 |

Legacy streams (`m0.a.A`): **60** media, **62** alert/nav, **63** phone
([AUDIO-PHONE-CALLS.md](AUDIO-PHONE-CALLS.md)), 61/64/65/87 others.

`key_source_id` focus listener map (partial): **38** → nav (6), **60** →
CarPlay media-card type 18, 42 → BT-like, 30/32 → phone-ish. OEM stream 62 +
source 38 only works for the **OEM UID** — JePlay must not copy that pair.

Exact `p1.h.j()` attribute builder did not decompile; treat stream→bus mapping
as firmware-only.

## What JePlay does

### Media

- Attributes: `USAGE_MEDIA` + `CONTENT_TYPE_MUSIC` + legacy stream **60**.
- Plain `USAGE_MEDIA` without stream 60 is granted then revoked within ~30 ms on
  this ROM; the iPhone pauses.
- Fresh defaults: `audio_focus_enabled=true`, `disable_media_key_audio_focus=true`.
- MediaSession publishes title / artist / artwork for the home widget path.
- iPhone `duckAudio` / `unduckAudio` attenuates media volume (session duck).

### Navigation → headrest

Verified by adb probes (do not invent alternate recipes). Probe action
`ru.jeplay.app.PROBE_AUDIO` → `AudioRouteProbeReceiver` (logcat
`JePlay-AudioProbe`).

| Probe | Setup | Heard |
|------:|-------|-------|
| T1 | legacy stream 12 + usage 12 + focus | Silence → `BUS10_BTMEDIA` |
| T2 | plain media usage 1 | Cabin → `BUS00_MEDIA` |
| **T3** | nav usage 12 + SPEECH + prefer BUS02 + focus, **no** stream / source id | **Headrest** |
| T6→**T7** | media focus, then nav+BUS02 (`dsp=0`) | **Headrest** (user-confirmed) |

Working recipe in product code:

1. Request **navigation** audio focus **before** creating the `AudioTrack`
   (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`, independent of the media-focus toggle).
   Focus after track creation sent nav to the cabin; BUS02 with PCM playing but
   no focus was silent until the volume knob woke the group.
2. Attributes: `USAGE_ASSISTANCE_NAVIGATION_GUIDANCE` + SPEECH
   (`DesayAudioAttributes.navigation()`).
   - Do **not** set OEM stream **62** from JePlay’s UID → cabin.
   - Do **not** inject `key_source_id=38` → cabin (OEM UID only).
3. Pin with `AudioTrack.setPreferredDevice` → **`BUS02_NAV_GUIDANCE`**; pin again
   after `play()`.
4. Arm Desay DSP via VDBus (`DesayDspNavChannel`): event `983041`,
   `CHANNEL_NAVI=3` + `CHANNEL_VR=4`; force headrest mode **DRIVE (2)** while
   active if OFF/SHARED, then restore.
   - Early probe: `ServiceManager.getService(DspService)` blocked for
     `untrusted_app` (shell `app_process` helper used). Later code binds
     `IVDBus` — re-verify from app UID with `dsp=0` vs `dsp=1`.
5. On Jaecoo, `audioType=compatibility` maps to **NAV** (not MEDIA) so spoken
   prompts that share the media type still hit BUS02.

Settings `media_audio_channel` / `navigation_audio_channel` are ignored
(`JaecooAudioChannelUi.hideChannelPickers`). Channel pickers 12/14 retired.

## In-car check

1. Music in cabin; turn-by-turn prompts in the **driver headrest**; music ducks.
2. Diagnostic report: distinct `routedDeviceAddress` for nav vs media
   (`BUS02_NAV_GUIDANCE` vs `BUS00_MEDIA`). Expect
   `Audio: focus requested channel=NAVIGATION … granted=1`.
3. If nav is still in the cabin: `dumpsys audio` during an OEM CarPlay prompt —
   do not guess stream tags.

## Probe tooling

- Extras on `PROBE_AUDIO`: `label`, `stream`, `usage`, `content`, `prefer_bus`,
  `focus`, `source_id`, `dsp`, `ms`.
- `AudioChannelPreview` for short tones; `DiPlay-DesayDsp` for channel set.

## Source chats (Cursor)

- [CarPlay audio routing](c4197fda-b6da-495e-bc3b-a696cf23e5e8)
- [CarPlay audio integration](24a417f9-d838-45ca-a28c-399a982212fc)
- [Desay call review](72d7db79-ac8e-4752-a247-d45f2d9f2c7c) (phone gap vs this recipe)

## Nav prompts inside the media stream

Some navigators (observed: **Yandex Maps** on CarPlay) only open
`type=102 audioType=media` → cabin `BUS00_MEDIA`, with no separate
`101/default/alert` nav stream. DiPlay cannot unmix prompts already baked into
media PCM.

Apple Maps on the same HU showed alternating `101/default` → NAVIGATION and
`102/media`. No code change for Yandex mix-in; hygiene: keep `compatibility` →
NAV on Jaecoo, force payload 102 → MEDIA in the mapper.

Log tells: separate nav =
`airplay audio format type=101 audioType=default` + `channel=NAVIGATION`.
Mixed-in = `type=102 audioType=media` + `channel=MEDIA`.

## Related buses (same HU)

| Bus | Typical usage | Heard |
|-----|---------------|-------|
| `BUS00_MEDIA` | `USAGE_MEDIA` | cabin |
| `BUS02_NAV_GUIDANCE` | nav guidance (+ prefer); **also JePlay call downlink** while HFP held off | headrest |
| `BUS03_PHONE` | `USAGE_VOICE_COMMUNICATION` | headrest when phone amp is alive; silent without HFP |

Call details (including call↔nav mix on BUS02): [AUDIO-PHONE-CALLS.md](AUDIO-PHONE-CALLS.md).

## Open

- Firmware stream 60–65 → bus table; re-check `DesayDspNavChannel` from app UID
  (`dsp=0` vs `1`).
- T4/T5 (content MUSIC / DSP) never recorded.
- A/B Apple Maps vs Yandex for a real alt nav stream on this car.
