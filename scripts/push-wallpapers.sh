#!/usr/bin/env bash
# Copy your own background images to the TV. Put JPG/PNG/WebP/HEIC files in wallpapers/
# (ignored by Git), run this, then pick one under Home Settings → Background.
#
#   bash scripts/push-wallpapers.sh          add or replace the images in wallpapers/
#   bash scripts/push-wallpapers.sh --clear  remove every image from the TV first
#
# Images are resized to 1920x1080 before copying, which is all the TV interface draws.
set -euo pipefail
cd "$(dirname "$0")/.."

TV="${TV:-$(cat .local-signing/tv-address 2>/dev/null || true)}"
[[ -n "$TV" ]] || { echo "No TV address. Put <ip>:5555 in .local-signing/tv-address." >&2; exit 1; }
ADB="${ADB:-adb}"
command -v "$ADB" >/dev/null || ADB="${LOCALAPPDATA:-}/Android/Sdk/platform-tools/adb.exe"
command -v ffmpeg >/dev/null || { echo "ffmpeg is needed to resize images." >&2; exit 1; }

PACKAGE="${PACKAGE:-nyc.arash.homescreen.studio}"
REMOTE="/sdcard/Pictures/HomeScreen"
"$ADB" connect "$TV" >/dev/null
"$ADB" -s "$TV" get-state >/dev/null || { echo "Cannot reach the TV at $TV." >&2; exit 1; }
"$ADB" -s "$TV" shell "mkdir -p '$REMOTE'"
# Home reads this folder only with the storage permission; granting it here avoids a prompt on the TV.
"$ADB" -s "$TV" shell pm grant "$PACKAGE" android.permission.READ_EXTERNAL_STORAGE
[[ "${1:-}" == "--clear" ]] && "$ADB" -s "$TV" shell "rm -f '$REMOTE'/*"

TEMP="$(mktemp -d)"
trap 'rm -rf "$TEMP"' EXIT
shopt -s nullglob nocaseglob
COUNT=0
for IMAGE in wallpapers/*.{jpg,jpeg,png,webp,heic,heif,tif,tiff}; do
  NAME="$(basename "${IMAGE%.*}")"
  # Fill the screen and crop the overflow, so no image is letterboxed or stretched.
  ffmpeg -nostdin -loglevel error -y -i "$IMAGE" -frames:v 1 \
    -vf "scale=1920:1080:force_original_aspect_ratio=increase,crop=1920:1080" -q:v 2 "$TEMP/$NAME.jpg"
  LOCAL="$TEMP/$NAME.jpg"
  # Git Bash on Windows: hand adb a Windows path, and stop it rewriting the TV path.
  command -v cygpath >/dev/null && LOCAL="$(cygpath -w "$LOCAL")"
  MSYS_NO_PATHCONV=1 "$ADB" -s "$TV" push "$LOCAL" "$REMOTE/$NAME.jpg" >/dev/null
  echo "Copied $NAME"
  COUNT=$((COUNT + 1))
done
[[ $COUNT -gt 0 ]] || { echo "No images in wallpapers/. Add some and run again."; exit 0; }
echo "$COUNT image(s) on the TV. Choose one under Home Settings → Background."
