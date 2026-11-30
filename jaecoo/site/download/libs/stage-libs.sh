#!/usr/bin/env bash
# Build jeplay.ru/download/libs/ packs from local vosk AAR + enhanced-siri .so files.
# Run from anywhere; writes next to this script.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
REPO="$(cd "$ROOT/../../../../.." && pwd)"
ENHANCED="$REPO/DiPlay/jaecoo/jni/enhanced-siri/arm64-v8a"
VOSK_VER=0.3.75
DESAY_VER=1

VOSK_SO="$(find "${GRADLE_USER_HOME:-$HOME/.gradle}/caches" -path "*vosk-android-${VOSK_VER}*" -path '*/arm64-v8a/libvosk.so' 2>/dev/null | head -1 || true)"
if [[ -z "$VOSK_SO" || ! -f "$VOSK_SO" ]]; then
  echo "libvosk.so (arm64) not found in Gradle caches for vosk-android-${VOSK_VER}" >&2
  exit 1
fi
if [[ ! -f "$ENHANCED/libenhancesiri_jni.so" ]]; then
  echo "missing $ENHANCED — run jaecoo/jni/enhanced-siri/copy-from-desay.sh first" >&2
  exit 1
fi

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

VOSK_ZIP="$ROOT/vosk-${VOSK_VER}-arm64-v8a.zip"
DESAY_ZIP="$ROOT/desay-siri-${DESAY_VER}-arm64-v8a.zip"

(
  cd "$TMP"
  mkdir vosk && cp "$VOSK_SO" vosk/libvosk.so
  (cd vosk && zip -9 -X "$VOSK_ZIP" libvosk.so)
)

(
  cd "$TMP"
  mkdir desay
  cp "$ENHANCED"/lib*.so desay/
  (cd desay && zip -9 -X "$DESAY_ZIP" lib*.so)
)

sha() { shasum -a 256 "$1" | awk '{print $1}'; }

VOSK_SHA="$(sha "$VOSK_ZIP")"
DESAY_SHA="$(sha "$DESAY_ZIP")"

cat > "$ROOT/manifest.json" <<EOF
{
  "abi": "arm64-v8a",
  "packs": [
    {
      "id": "vosk",
      "version": "${VOSK_VER}",
      "file": "vosk-${VOSK_VER}-arm64-v8a.zip",
      "sha256": "${VOSK_SHA}"
    },
    {
      "id": "desay-siri",
      "version": "${DESAY_VER}",
      "file": "desay-siri-${DESAY_VER}-arm64-v8a.zip",
      "sha256": "${DESAY_SHA}"
    }
  ]
}
EOF

cat > "$ROOT/README.md" <<'EOF'
# Hey Siri native packs

JePlay downloads these when «Hey Siri listen» is on (default). Staging:

```bash
./DiPlay/jaecoo/site/download/libs/stage-libs.sh
```

Then FTP `manifest.json` and the two zip files to `jeplay.ru/download/libs/`.

Required pack versions are embedded in `SiriNativeLibStore.REQUIRED`.
EOF

ls -lh "$VOSK_ZIP" "$DESAY_ZIP"
echo "Wrote $ROOT/manifest.json"
cat "$ROOT/manifest.json"
