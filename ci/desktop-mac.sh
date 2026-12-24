#!/usr/bin/env bash
# Opens the built .dmg, copies the program to Applications, starts it and takes pictures of its screens.
# Usage: ci/desktop-mac.sh <file.dmg> <folder for pictures>
set -euo pipefail
shots=$2
mkdir -p "$shots"

place=$(mktemp -d)
hdiutil attach "$1" -mountpoint "$place" -nobrowse -readonly
app=$(find "$place" -maxdepth 1 -name '*.app' | head -1)
ls -la "$place"
cp -R "$app" /Applications/
hdiutil detach "$place"
app="/Applications/$(basename "$app")"
codesign --verify --deep --strict "$app"
codesign -dv "$app" 2>&1 | grep -E 'Identifier|Signature'
program="$app/Contents/MacOS/$(defaults read "$app/Contents/Info" CFBundleExecutable)"
file "$program"

for tab in welcome today people calendar more; do
  data=$(mktemp -d)
  settings=(--env SOCIALLINK_DATA_DIR="$data")
  [ "$tab" = welcome ] || settings+=(--env SOCIALLINK_SAMPLE=1 --env SOCIALLINK_TAB="$tab")
  # "open" starts it the way a double-click does.
  open -n "${settings[@]}" --stdout "$PWD/$shots/$tab.log" --stderr "$PWD/$shots/$tab.log" "$app"
  sleep "${START_SECONDS:-15}"
  screencapture -x "$shots/$tab.png"
  if ! started=$(pgrep -f "$program"); then echo "The program closed by itself on: $tab"; cat "$shots/$tab.log"; exit 1; fi
  kill $started
  sleep 2
  # Without a graphics card the drawing library says so once, then draws with the processor instead.
  if grep -v 'skiko.RenderException' "$shots/$tab.log" | grep -E 'Exception|Error:'; then echo "The program reported a fault on: $tab"; cat "$shots/$tab.log"; exit 1; fi
done
