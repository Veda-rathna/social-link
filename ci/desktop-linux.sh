#!/usr/bin/env bash
# Installs the built .deb like a person would, starts the program and takes pictures of its screens.
# Usage: ci/desktop-linux.sh <file.deb> <folder for pictures>
set -euo pipefail
deb=$(realpath "$1")
shots=$2
mkdir -p "$shots"

# Every Linux desktop has these folders. A server without a desktop, like the one GitHub lends, may not.
sudo mkdir -p /usr/share/desktop-directories /usr/share/applications
sudo apt-get install -y "$deb"
package=$(dpkg-deb -f "$deb" Package)
program=$(dpkg -L "$package" | grep -E '^/opt/[^/]+/bin/[^/]+$' | head -1)
echo "Installed $package, program: $program"
menu=$(sudo grep -rlF "$program" /usr/share /usr/local/share --include='*.desktop' | head -1 || true)
[ -n "$menu" ] || { echo "The package has no menu entry"; exit 1; }
grep -E '^(Name|Exec|Icon|Categories)=' "$menu"

export DISPLAY=:77
Xvfb :77 -screen 0 1440x900x24 & screen=$!
trap 'kill $screen 2>/dev/null || true' EXIT
sleep 2

for tab in welcome today people calendar more; do
  data=$(mktemp -d)
  settings=(SOCIALLINK_DATA_DIR="$data")
  [ "$tab" = welcome ] || settings+=(SOCIALLINK_SAMPLE=1 SOCIALLINK_TAB="$tab")
  env "${settings[@]}" "$program" >"$shots/$tab.log" 2>&1 & app=$!
  sleep "${START_SECONDS:-15}"
  import -window root "$shots/$tab.png"
  if ! kill -0 "$app" 2>/dev/null; then echo "The program closed by itself on: $tab"; cat "$shots/$tab.log"; exit 1; fi
  kill "$app"; wait "$app" 2>/dev/null || true
  if [ "$(convert "$shots/$tab.png" -format %k info:)" -lt 20 ]; then echo "The screen is empty on: $tab"; cat "$shots/$tab.log"; exit 1; fi
  # Without a graphics card the drawing library says so once, then draws with the processor instead.
  if grep -v 'skiko.RenderException' "$shots/$tab.log" | grep -E 'Exception|Error:'; then echo "The program reported a fault on: $tab"; cat "$shots/$tab.log"; exit 1; fi
done
sudo apt-get remove -y "$package"
[ ! -e "$program" ] || { echo "Removing the package left the program behind"; exit 1; }
