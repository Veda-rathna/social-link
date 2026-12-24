#!/usr/bin/env bash
# Opens the built .dmg, copies the program to Applications, starts it and takes pictures of its screens.
# Usage: ci/desktop-mac.sh <file.dmg> <folder for pictures>
set -euo pipefail
shots=$2
mkdir -p "$shots"

place=$(mktemp -d)
hdiutil attach "$1" -mountpoint "$place" -nobrowse -readonly
app=$(find "$place" -maxdepth 1 -name '*.app' | head -1)
[ -L "$place/Applications" ] || echo "Note: the disk picture has no Applications shortcut"
cp -R "$app" /Applications/
hdiutil detach "$place"
app="/Applications/$(basename "$app")"
codesign --verify --deep --strict "$app"
codesign -dv "$app" 2>&1 | grep -E 'Identifier|Signature'
program="$app/Contents/MacOS/$(defaults read "$app/Contents/Info" CFBundleExecutable)"
file "$program"

for tab in welcome today people calendar more; do
  data=$(mktemp -d)
  settings=(SOCIALLINK_DATA_DIR="$data")
  [ "$tab" = welcome ] || settings+=(SOCIALLINK_SAMPLE=1 SOCIALLINK_TAB="$tab")
  env "${settings[@]}" "$program" >"$shots/$tab.log" 2>&1 & started=$!
  sleep "${START_SECONDS:-15}"
  screencapture -x "$shots/$tab.png"
  if ! kill -0 "$started" 2>/dev/null; then echo "The program closed by itself on: $tab"; cat "$shots/$tab.log"; exit 1; fi
  kill "$started"; wait "$started" 2>/dev/null || true
  # Without a graphics card the drawing library says so once, then draws with the processor instead.
  if grep -v 'skiko.RenderException' "$shots/$tab.log" | grep -E 'Exception|Error:'; then echo "The program reported a fault on: $tab"; cat "$shots/$tab.log"; exit 1; fi
done
