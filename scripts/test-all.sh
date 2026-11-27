#!/usr/bin/env bash
# Full regression: lint, unit tests, build, and UI tests if a device/emulator is connected.
# Run before merging dev -> main.
set -euo pipefail
cd "$(dirname "$0")/.."

(cd backend && npm ci --silent && npm run lint && npm test)

./gradlew lint testDebugUnitTest assembleDebug --console=plain

if adb get-state >/dev/null 2>&1; then
  ./gradlew connectedAndroidTest --console=plain
  # connectedAndroidTest uninstalls the app when it finishes; put the debug build back on the device.
  ./gradlew installDebug --console=plain
else
  echo "WARNING: no device/emulator connected - skipped connectedAndroidTest. Required before dev -> main." >&2
  exit 2
fi
echo "All tests passed."
