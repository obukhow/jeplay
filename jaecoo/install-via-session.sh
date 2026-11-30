#!/usr/bin/env bash
# Bypass Chery "Restriction prevents installing" via PackageInstaller.Session.
# Usage: ./jaecoo/install-via-session.sh [path/to/JePlay-*.apk]
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
APK="${1:-}"
if [[ -z "$APK" ]]; then
  VER="$(tr -d '[:space:]' < "$ROOT/jaecoo/site/version.txt")"
  APK="$ROOT/mobile/build/outputs/apk/release/JePlay-${VER}-release.apk"
  if [[ ! -f "$APK" ]]; then
    APK="$ROOT/jaecoo/site/download/JePlay-${VER}.apk"
  fi
fi
HELPER="$ROOT/jaecoo/site/assets/localinstall.apk"

if [[ ! -f "$APK" ]]; then
  echo "APK not found: $APK" >&2
  exit 1
fi
if [[ ! -f "$HELPER" ]]; then
  echo "Helper not found: $HELPER" >&2
  exit 1
fi

adb get-state >/dev/null

# LocalInstall uses MODE_FULL_INSTALL → fails with ALREADY_EXISTS if present.
if adb shell pm path ru.jeplay.app >/dev/null 2>&1; then
  echo "Uninstalling existing ru.jeplay.app (LocalInstall cannot update in place) ..."
  adb shell pm uninstall --user 0 ru.jeplay.app 2>/dev/null || true
  adb shell pm uninstall ru.jeplay.app 2>/dev/null || true
  if adb shell pm path ru.jeplay.app >/dev/null 2>&1; then
    echo "Uninstall failed — remove JePlay in Settings → Apps, then re-run." >&2
    exit 1
  fi
fi

echo "Pushing $(basename "$APK") ..."
adb push "$APK" /data/local/tmp/jeplay-install-target.apk
adb shell chmod 644 /data/local/tmp/jeplay-install-target.apk

echo "Pushing helper ..."
adb push "$HELPER" /data/local/tmp/jeplay-localinstall.apk
adb shell chmod 644 /data/local/tmp/jeplay-localinstall.apk

echo "Installing via PackageInstaller.Session ..."
adb shell CLASSPATH=/data/local/tmp/jeplay-localinstall.apk \
  /system/bin/app_process /system/bin LocalInstall \
  /data/local/tmp/jeplay-install-target.apk 120

echo "Granting permissions ..."
PKG=ru.jeplay.app
for p in \
  android.permission.ACCESS_FINE_LOCATION \
  android.permission.ACCESS_COARSE_LOCATION \
  android.permission.RECORD_AUDIO \
  android.permission.BLUETOOTH_CONNECT \
  android.permission.NEARBY_WIFI_DEVICES \
  android.permission.POST_NOTIFICATIONS
do
  adb shell pm grant "$PKG" "$p" 2>/dev/null || true
done
adb shell appops set "$PKG" SYSTEM_ALERT_WINDOW allow || true
adb shell appops set "$PKG" GET_USAGE_STATS allow || true
adb shell appops set "$PKG" WRITE_SETTINGS allow || true
adb shell appops set "$PKG" ACTIVATE_VPN allow || true

adb shell rm -f /data/local/tmp/jeplay-install-target.apk /data/local/tmp/jeplay-localinstall.apk
adb shell pm path "$PKG"
adb shell dumpsys package "$PKG" | awk '/versionName=/{print; exit}'
echo "Done. Look for LOCALINSTALL_STATUS=0 above."
