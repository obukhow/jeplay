---
name: jeplay-release
description: >-
  Build, publish, tag a JePlay release, and optionally install the APK on a
  connected DesaySV/Chery head unit over ADB. Use when the user asks to release,
  deploy, publish, ship, bump versionName/versionCode, upload to jeplay.ru,
  create a v0.2.21.N tag, or install JePlay via adb / LocalInstall.
---

# JePlay release

Work from the DiPlay repo root (`…/carplay-app/DiPlay`). Follow [deploy.md](../../../jaecoo/deploy.md) in order: bump, signed assemble, checksums, FTP, then commit, annotated tag, and push. When the user also asks to install on the car, run the ADB LocalInstall step after the APK exists (can run before or after FTP).

## Rules

- Source `/Users/roomine/projects/carplay-app/.local/diplay-release/env.sh`. Never print or commit `JEPLAY_FTP_PASS`, keystore passwords, `env.sh`, or `*.jks`.
- Do not `git add` `*.apk`. Publish APKs only over FTP.
- Read the current `versionName` / `versionCode` from `mobile/build.gradle.kts`. The numbers in `deploy.md` are examples. Increment the JePlay patch (the fourth version digit and the last two digits of `versionCode`) by 1. Keep the first three version digits and the upstream part of `versionCode` unless this release tracks a new DiPlay upstream.
- Write that same version string to both `jaecoo/site/version.txt` files and the README examples.
- Find `aapt` under `$ANDROID_HOME/build-tools/*/aapt` (newest). `aapt dump badging` must show `name='ru.jeplay.app'` and the new version before upload.
- After FTP, `https://jeplay.ru/version.txt` must equal the new version and the live APK `Content-Length` must equal the local file. Do not tag if either check fails.
- Commit subject: `v0.2.21.N - <why this release exists>`.
- `origin/HEAD` is `master`. Fast-forward `master` to the release commit and push `master` plus the annotated tag. Do not force-push.
- If `jaecoo/site` HTML, `assets/`, `debug/`, or `en/` changed, upload those paths to the same FTP root.
- Never commit YaSwitcher / yaswitcher / yanswitcher names into tracked files.

## ADB install (DesaySV / Chery)

Chery blocks plain `adb install` / `pm install`. Always use PackageInstaller.Session via `localinstall.apk`. The helper uses `MODE_FULL_INSTALL`, so the shell script uninstalls the existing package first:

```bash
# Device must show in: adb devices -l  (model:DesaySV)
./jaecoo/install-via-session.sh
# or: ./jaecoo/install-via-session.sh path/to/JePlay-<ver>-release.apk
```

Expect `LOCALINSTALL_STATUS=0`, `versionName` matching the release, and `pm path ru.jeplay.app`. Windows: uninstall then `jaecoo/install-via-session.cmd`. Do not use `adb install -r`.
