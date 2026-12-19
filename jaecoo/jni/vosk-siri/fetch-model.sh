#!/usr/bin/env bash
# Download vosk-model-small-ru-0.22 for offline/dev use.
# The APK does not ship this model; at runtime it lands in app filesDir/vosk-siri/.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
NAME="vosk-model-small-ru-0.22"
# Prefer jeplay.ru mirror (alphacephei often stalls from RU / car networks).
URL="${VOSK_MODEL_URL:-https://jeplay.ru/download/libs/${NAME}.zip}"
DEST="${1:-$ROOT/$NAME}"
ZIP="$ROOT/${NAME}.zip"

if [[ -d "$DEST/am" && -d "$DEST/graph" && -d "$DEST/conf" ]]; then
  echo "already present: $DEST"
  exit 0
fi

echo "fetching $URL"
curl -fL --retry 3 -o "$ZIP" "$URL"
rm -rf "$DEST"
mkdir -p "$(dirname "$DEST")"
unzip -q "$ZIP" -d "$(dirname "$DEST")"
rm -f "$ZIP"
# Zip root is vosk-model-small-ru-0.22/; allow renaming if DEST differs.
if [[ ! -d "$DEST" && -d "$ROOT/$NAME" && "$DEST" != "$ROOT/$NAME" ]]; then
  mv "$ROOT/$NAME" "$DEST"
fi
echo "ready: $DEST"
