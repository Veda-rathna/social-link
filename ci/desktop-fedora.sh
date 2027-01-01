#!/usr/bin/env bash
# Installs the built .rpm in a Fedora container, starts the program and takes one picture.
# Usage: ci/desktop-fedora.sh <file.rpm> <folder for pictures>
set -euo pipefail
rpm=$(realpath "$1")
mkdir -p "$2"
shots=$(realpath "$2")

docker run --rm -v "$rpm:/app.rpm:ro" -v "$shots:/shots" fedora:latest bash -euc '
  mkdir -p /usr/share/desktop-directories /usr/share/applications
  dnf install -y -q /app.rpm xorg-x11-server-Xvfb ImageMagick >/dev/null
  package=$(rpm -qp --qf "%{NAME}" /app.rpm)
  program=$(rpm -ql "$package" | grep -E "^/opt/[^/]+/bin/[^/]+$" | head -1)
  export DISPLAY=:77 SOCIALLINK_DATA_DIR=/tmp/data SOCIALLINK_SAMPLE=1 SOCIALLINK_TAB=today
  Xvfb :77 -screen 0 1440x900x24 >/dev/null 2>&1 &
  sleep 3
  "$program" >/shots/fedora.log 2>&1 &
  app=$!
  sleep 15
  import -window root /shots/fedora.png
  if ! kill -0 "$app"; then echo "The program closed by itself on Fedora"; cat /shots/fedora.log; exit 1; fi
  kill "$app"
  dnf remove -y -q "$package" >/dev/null
  if [ -e "$program" ]; then echo "Removing the package left the program behind"; exit 1; fi
'
