# Vosk Siri phrase model (Jaecoo)

On-device «привет сири» / hey siri uses
[`vosk-model-small-ru-0.22`](https://alphacephei.com/vosk/models)
(Apache-2.0, ~45 MB). The model is **not** committed and **not** bundled in the
APK.

## Runtime

JePlay downloads the zip into the app’s `filesDir/vosk-siri/` the first time
Hey Siri listen is enabled. Settings description shows `vosk=ready|downloading|missing`.

## Offline / dev fetch

```bash
./DiPlay/jaecoo/jni/vosk-siri/fetch-model.sh
```

Copies into this folder for inspection; the car still needs the in-app download
(or a push into the app files dir) for the spotter to start.
