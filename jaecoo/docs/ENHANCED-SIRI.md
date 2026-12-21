# Continuous «Hey Siri» / «Привет, Siri»

Status: **implemented (experimental)** — on-device **Vosk** phrase spotter for
«привет сири» / hey siri when the model is ready; OEM **Desay Enhanced Siri**
fallback until download finishes. Same mic-release → settle → button Siri
(2→3) handoff; uplink on **OEM MIC**; Siri TTS on **media**; resume wake when
uplink ends.

UI: Settings → **Hey Siri listen (experimental)**. **On by default.** Needs
`RECORD_AUDIO`. Description shows `natives=…`, `vosk=…`, Desay `models=…`.

**Native packs** (`libvosk.so`, Desay `.so`) are **not** in the APK. On first
launch with the setting on, a preloader downloads versioned zips from
`https://jeplay.ru/download/libs/` into `filesDir/siri-native-libs/`
(`SiriNativeLibStore` + `manifest.json`). Stage with
`jaecoo/site/download/libs/stage-libs.sh`.

Code: `JaecooSiriWake`, `SiriNativeLibStore`, `SiriPhraseSpotter` /
`SiriPhraseModelStore` (Vosk), `DesayEnhancedSiri` / `DesayEnhancedSiriNative`,
`JaecooSiriNativePreloader`.

## Why Vosk (+ Desay until ready)

Stock DiPlay only has button Siri (`siriAction` 2 down / 3 up). Desay CarPlay
ships **Enhanced Siri** (iFlytek MVW), but on-device FirstRes checked so far
only has **ResEnglishSiri** (`hey siri` / `siri`) — no ResRussianSiri for
«привет сири».

JePlay therefore prefers a free Apache-2.0 **Vosk** grammar spotter
(`vosk-model-small-ru-0.22`, ~45 MB, download-on-enable). Until that model is
on disk, the OEM Desay engine keeps listening so the toggle is not dead.

## Vosk path

1. Setting on → `SiriPhraseModelStore` downloads
   `https://jeplay.ru/download/libs/vosk-model-small-ru-0.22.zip` into
   `filesDir/vosk-siri/` (not in the APK). Offline/dev:
   `jaecoo/jni/vosk-siri/fetch-model.sh`.
2. When ready: `AudioRecord` **MIC mono @ 16 kHz PCM16** →
   `Recognizer(model, 16000, grammar)` with
   `["привет сири","hey siri","сири","[unk]"]`.
3. On phrase hit: join capture, settle ~500 ms, `requestSiri()` (2→3).
4. Pause/resume around speechrecognition start/stop (same as Desay path).

Logcat: `adb logcat -s JePlay-SiriPhrase`.

## OEM Desay fallback

Used only while `vosk=missing|downloading` (or if Vosk fails to open).

| Piece | Detail |
|-------|--------|
| JNI entry | `libenhancesiri_jni.so` → `Java_com_desaysv_enhancesiri_EnhanceSiriController_*` |
| Mode | `KEYWORD = 1` |
| Models on HU | `/product|/data_extra|/system/etc/Res/MVWRes/FirstRes` |
| Languages on checked firmware | **ResEnglishSiri** only → wake language **en-US** |

Populate natives: `jaecoo/jni/enhanced-siri/copy-from-desay.sh` (binaries not
committed). Logcat: `adb logcat -s JePlay-EnhanceSiri`.

## Shared handoff

1. One mic owner: Vosk if model ready, else Desay.
2. On detect: stop capture, **join** wake `AudioRecord`, settle ~500 ms, then
   button-style `requestSiri()` (2→3). `siriAction=4` needs AUXIN and was
   ignored without it.
3. Speechrecognition uplink on Jaecoo uses **MIC**.
4. Resume listening when the uplink **stops** (or ~3.5 s if the phone never
   opens a mic).
5. Lifecycle: `JaecooSiriWake.start` from `CarPlayMediaKeys.attach`, stop on
   detach; speechrecognition hooks via `AndroidMediaSink`.

## Wheel VR button (separate)

Not an Android `KeyEvent`. Path: wheel VR →
`com.desaysv.ivi.vds.sms` / VDB `ID_SMS_KEY_EVENT=65537`,
`KEYCODE_VR (6)` + `ACTION_RELEASE (3)` → `DesaySmsKeys` →
`CarPlayMediaKeys.onExternalSiriKey()` → normal `requestSiri()`.

## Pitfalls

- Mic conflict with Alice / cabin VR: whichever opens first may starve the
  other. Turn off the car wake-word while CarPlay runs if needed.
- Continuous listen costs CPU; false triggers activate real Siri.
- Do not put `.so` inside KDoc comments (breaks the Java comment parser).
- Large model must stay out of git (`jaecoo/jni/vosk-siri/.gitignore`).
- After unzip, `SiriNativeLibStore` must check extracted `.so` files
  (`packFilesPresent`). `isPackReady` also requires `installed.json`, which is
  written only after that check — using `isPackReady` immediately after unzip
  always fails with `pack vosk@0.3.75 incomplete after unzip` even when
  `libvosk.so` is already on disk.

## Source chats

- [Слушающий режим Siri](aecf3650-a08f-4b67-989d-19c6f27d9843)
- [Desay wheel VR / SMS keys](87baae58-a064-433e-baee-808150576ddd)
