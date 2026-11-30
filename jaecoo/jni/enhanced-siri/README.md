# Desay Enhanced Siri natives (Jaecoo)

JePlay loads these libraries for continuous «Hey Siri» / «Привет, Siri».
They are **not** committed to git (large OEM binaries) and **not** packaged
into the APK. Stage them for the site instead:

```bash
./DiPlay/jaecoo/jni/enhanced-siri/copy-from-desay.sh
./DiPlay/jaecoo/site/download/libs/stage-libs.sh
# FTP jaecoo/site/download/libs/{manifest.json,*.zip} → jeplay.ru/download/libs/
```

The app downloads the `desay-siri` pack via `SiriNativeLibStore` into
`filesDir/siri-native-libs/desay-siri/<ver>/`.

## Populate locally (for staging)

```bash
./DiPlay/jaecoo/jni/enhanced-siri/copy-from-desay.sh
```

Or copy manually into `arm64-v8a/`:

| File | Role |
|------|------|
| `libenhancesiri_jni.so` | JNI entry (required) |
| `libissmvw.so` | iFlytek MVW wake-word |
| `libwake_word_evaluate.so` | wake-word evaluate |
| `libSpWord.so` | keyword models helper |
| `libissauth.so` | iFlytek auth |
| `libiFlyNLI.so` | required by `issmvw` / JNI |
| `libwebsockets.so` | required by `issmvw` |
| `libw_ivpr.so` | required by `issmvw` |
| `libw_ivw.so` / `libw_ivw_proton.so` | IVW (proton optional at runtime) |

Source in this workspace: `DesaySVCarPlay/resources/lib/arm64-v8a/`.

## On-device models

Wake-word resources stay on the head unit (not in the APK):

- `/product/etc/Res/MVWRes/FirstRes`
- `/data_extra/carplay/Res/MVWRes/FirstRes`

Without that directory Desay fallback stays inert (`models=missing`).

## Runtime fallback

After the download pack, JePlay still tries absolute paths under
`/product/lib64`, `/system/lib64`, and leftover Desay CarPlay install dirs.
