#!/usr/bin/env bash
# Copy OEM Enhanced Siri .so files into the JePlay jniLibs folder.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../../../.." && pwd)"
SRC="$ROOT/DesaySVCarPlay/resources/lib/arm64-v8a"
DST="$(cd "$(dirname "$0")" && pwd)/arm64-v8a"
mkdir -p "$DST"
# Order documented in DesayEnhancedSiriNative — keep the full dep closure here.
LIBS=(
  libwebsockets.so
  libissauth.so
  libSpWord.so
  libiFlyNLI.so
  libwake_word_evaluate.so
  libw_ivpr.so
  libw_ivw.so
  libw_ivw_proton.so
  libissmvw.so
  libenhancesiri_jni.so
)
for lib in "${LIBS[@]}"; do
  if [[ -f "$SRC/$lib" ]]; then
    cp -f "$SRC/$lib" "$DST/$lib"
    echo "copied $lib ($(wc -c <"$DST/$lib") bytes)"
  else
    echo "missing $SRC/$lib" >&2
    exit 1
  fi
done
echo "Done → $DST"
