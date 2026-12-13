#!/usr/bin/env bash
# Personal build: pull the author's latest code, merge it under your changes, build, and
# install over the launcher on your TV. Settings on the TV are kept.
#
#   bash scripts/update-tv.sh            merge upstream, build, install
#   bash scripts/update-tv.sh --no-pull  just rebuild and install what is here
#
# The TV address is read from .local-signing/tv-address (ignored by Git), or TV=<ip:5555>.
set -euo pipefail
cd "$(dirname "$0")/.."

PULL=1
[[ "${1:-}" == "--no-pull" ]] && PULL=0

TV="${TV:-$(cat .local-signing/tv-address 2>/dev/null || true)}"
[[ -n "$TV" ]] || { echo "No TV address. Put <ip>:5555 in .local-signing/tv-address." >&2; exit 1; }
[[ -f personal-keystore.properties ]] || { echo "Missing personal-keystore.properties: without your signing key the TV will refuse the update." >&2; exit 1; }

ADB="${ADB:-adb}"
command -v "$ADB" >/dev/null || ADB="${LOCALAPPDATA:-}/Android/Sdk/platform-tools/adb.exe"
[[ -x "$ADB" ]] || command -v "$ADB" >/dev/null || { echo "adb not found." >&2; exit 1; }

if ! command -v java >/dev/null && [[ -z "${JAVA_HOME:-}" ]]; then
  JDK="$(ls -d "$HOME"/.gradle/jdks/*17*/ 2>/dev/null | head -1 || true)"
  [[ -n "$JDK" ]] || { echo "Java 17 not found. Install a JDK 17 or set JAVA_HOME." >&2; exit 1; }
  export JAVA_HOME="${JDK%/}"
  command -v cygpath >/dev/null && JAVA_HOME="$(cygpath -w "$JAVA_HOME")"
fi

if [[ $PULL == 1 ]]; then
  [[ -z "$(git status --porcelain)" ]] || { echo "You have unsaved changes. Commit them first, or use --no-pull." >&2; exit 1; }
  git fetch --quiet upstream
  NEW="$(git rev-list --count HEAD..upstream/main)"
  if [[ "$NEW" == 0 ]]; then
    echo "Already up to date with the author. Rebuilding and installing anyway."
  else
    echo "Merging $NEW new upstream commit(s):"
    git log --oneline HEAD..upstream/main
    if ! git merge --no-edit upstream/main; then
      echo >&2
      echo "The author changed the same lines you did:" >&2
      git diff --name-only --diff-filter=U >&2
      git merge --abort
      echo "Nothing was changed or installed. Resolve the merge by hand (or ask Claude), then run with --no-pull." >&2
      exit 1
    fi
  fi
fi

GRADLE=./gradlew
[[ "${OS:-}" == "Windows_NT" ]] && GRADLE=./gradlew.bat
# Upstream releases are signed with the author's key, so their in-app updater cannot serve this build.
"$GRADLE" :app:testReleaseUnitTest :app:assembleRelease -PautoUpdate=false --console=plain -q

"$ADB" connect "$TV" >/dev/null
"$ADB" -s "$TV" get-state >/dev/null || { echo "Cannot reach the TV at $TV. Is it on, with ADB debugging enabled?" >&2; exit 1; }
"$ADB" -s "$TV" install -r app/build/outputs/apk/release/app-release.apk
# Lets Home read your own background images in Pictures/HomeScreen without a prompt on the TV.
"$ADB" -s "$TV" shell pm grant "${PACKAGE:-nyc.arash.homescreen.studio}" android.permission.READ_EXTERNAL_STORAGE
# Fire OS otherwise runs a fresh install partly interpreted, which makes scrolling stutter.
# Compiling it ahead of time takes about a minute and roughly halves the time per frame.
echo "Optimizing for this TV (about a minute)…"
"$ADB" -s "$TV" shell cmd package compile -m speed -f "${PACKAGE:-nyc.arash.homescreen.studio}" >/dev/null
"$ADB" -s "$TV" shell am force-stop "${PACKAGE:-nyc.arash.homescreen.studio}"
"$ADB" -s "$TV" shell input keyevent 3
echo "Installed $(git describe --always --dirty) on $TV."
