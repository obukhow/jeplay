# Continuous «Hey Siri» / «Привет, Siri»

Status: **implemented (experimental)**; **v0.2.21.62** — hard-release wake mic
before Siri; uplink on **OEM MIC**; Siri TTS on **media** (not assistant/TTS
bus — cabin VR exclusive focus muted it); resume wake when uplink ends.

UI: Settings → **«Слушать „Привет, Siri“» / Hey Siri listen (experimental)**.
Off by default. Needs `RECORD_AUDIO`. Description shows `natives=…; models=…`.

Code: `DesayEnhancedSiri`, `DesayEnhancedSiriNative`,
`com.desaysv.enhancesiri.EnhanceSiriController` (exact FQCN required by JNI),
`jaecoo/jni/enhanced-siri/`.

## Why OEM stack

Stock DiPlay only has button Siri (`siriAction` 2 down / 3 up). Desay CarPlay
has **Enhanced Siri**: wake-word via iFlytek MVW + JNI.

Decision ([Слушающий режим Siri](aecf3650-a08f-4b67-989d-19c6f27d9843)): reuse
OEM natives on this car (user has rights to the vehicle libs). Open-source
wake-word was rejected for this HU.

## OEM protocol (stock CarPlay)

| Piece | Detail |
|-------|--------|
| JNI entry | `libenhancesiri_jni.so` → `Java_com_desaysv_enhancesiri_EnhanceSiriController_*` |
| Deps | `websockets`, `issauth`, `SpWord`, `iFlyNLI`, `wake_word_evaluate`, `w_ivpr`, `w_ivw`, `issmvw` (then JNI). **v0.2.21.46** missed `iFlyNLI` / `websockets` / `w_ivpr` → `issmvw` failed to load on device. |
| Mode | `KEYWORD = 1` |
| Callback | `onVoiceDetectionMode(long sampleIndex)` |
| Phone trigger | iPhone `PROPERTY_AUXIN_STATE` (mode + start/stop + language) |
| Languages advertised by OEM | **zh-CN**, **en-US** only (JSON on enhance-Siri languages property) |
| CarPlay action | `siriAction = 4` (`VOICE_ACTIVATION`) + `sampleIndex` |

Models stay on the head unit (not in the APK):

- `/product/etc/Res/MVWRes/FirstRes`
- `/data_extra/carplay/Res/MVWRes/FirstRes`
- `/system/etc/Res/MVWRes/FirstRes`

Without a model directory the toggle stays inert (`models=missing`).

## What JePlay does

1. Load deps then `enhancesiri_jni` from APK `jniLibs` or OEM
   `/product|/system|/vendor/lib64` and leftover Desay CarPlay install dirs.
2. While CarPlay is attached and the setting is on: `AudioRecord`
   **MIC mono @ 16 kHz PCM16**, 20 ms frames →
   `EnhanceSiriController.inputData` (same source as cabin VR wake). If the
   path stays at exact `peak=0` ~2 s, fails over to `VOICE_RECOGNITION`.
   (carstate’s always-on 8ch MIC opens for apps but feeds zeros — do not use.)
3. Language: prefer locale (`ru` → `ru-RU`, `zh` → `zh-CN`, else `en-US`),
   but only if `FirstRes/Res*Siri` exists for that code. Jaecoo firmware checked
   on-device has **only** `ResEnglishSiri` (keywords `hey siri` / `siri`), so a
   Russian UI locale falls back to **`en-US`**.
4. On detect: stop MVW, **join** the wake `AudioRecord` on the main thread,
   settle ~500 ms, then button-style `requestSiri()` (2→3). Speechrecognition
   uplink on Jaecoo uses **MIC** (`VOICE_RECOGNITION` after wake stays silent).
5. Recreate the EnhanceSiri JNI controller on restart (stop alone → MVW msg
   40010). Resume listening when the speechrecognition uplink **stops** (or
   after ~3.5 s if the phone never opens a mic).
6. Lifecycle: start from `CarPlayMediaKeys.attach`, stop on detach.
7. Populate natives locally: `jaecoo/jni/enhanced-siri/copy-from-desay.sh`
   (binaries **not** committed — see that folder’s README).

Logcat: `adb logcat -s JePlay-EnhanceSiri`.

## Wheel VR button (separate)

Not an Android `KeyEvent`. Path: wheel VR →
`com.desaysv.ivi.vds.sms` / VDB `ID_SMS_KEY_EVENT=65537`,
`KEYCODE_VR (6)` + `ACTION_RELEASE (3)` → `DesaySmsKeys` →
`CarPlayMediaKeys.onExternalSiriKey()` → normal `requestSiri()`.
Fan-out means the car’s own assistant also sees the press.

## Pitfalls / open car checks

- **Not yet verified in a drive** in the research chats — only build/release.
- Confirm `models=` is a real path; log `listening language=…`; detection
  `voice activation sent=true`.
- OEM advertises only zh-CN/en-US. UI says «Привет, Siri»; actual keyword may
  still be English «Hey Siri» depending on models — device check required.
- JePlay starts listening on its own (does not wait for iPhone AUXIN_STATE) and
  does not yet answer `PROPERTY_CONFIG_ENHANCE_SIRI_LANGUAGES` in `/info`.
  Unsolicited `siriAction=4` is ignored; wake therefore also fires 2→3.
- Mic conflict with the head-unit voice assistant (Alice / Alisa): an ordinary
  app cannot take the mic; audio focus does not govern recording. Whichever
  opens first may starve the other. Reliable fix: turn off the car wake-word
  while CarPlay runs. Suggested (not built): log dead capture + «mic busy».
- Continuous listen costs CPU; false triggers activate real Siri.
- Do not put `.so` inside KDoc comments (breaks the Java comment parser).
- First car check: `ls` model dirs + `find … libenhancesiri_jni.so libissmvw.so`.

## Source chats

- [Слушающий режим Siri](aecf3650-a08f-4b67-989d-19c6f27d9843)
- [Desay wheel VR / SMS keys](87baae58-a064-433e-baee-808150576ddd)
- [Remote debug release note](5fe6f05b-6b3c-47a4-be30-6e0d596850e0)
