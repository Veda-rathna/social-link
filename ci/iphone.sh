#!/usr/bin/env bash
# simulator: builds the iPhone app with its keychain and app group rights, starts it in the simulator and takes pictures of its screens.
# file: builds it for real iPhones, which takes longest. No Apple account has signed that file:
# it has to be signed before a phone accepts it. It carries the rights each part needs, because signing tools take them from there.
# Usage: ci/iphone.sh simulator|file <output folder>
set -euo pipefail
what=$1 out=$2
mkdir -p "$out"
out=$(cd "$out" && pwd)
project=iosApp/iosApp.xcodeproj
bundle=io.github.vedarathna.sociallink
file=SocialLink-unsigned
# LAB=true builds the test version that works together with Lifora: a second app beside the normal one, with its own Google project.
edition=()
if [ "${LAB:-}" = true ]; then
  bundle=$bundle.test file=SocialLinkTest-unsigned
  edition=(APP_ID="$bundle" APP_NAME="Social Link Test" APP_SCHEME=sociallink-test APP_ICON=AppIconTest)
  GOOGLE_IOS_CLIENT_ID=${GOOGLE_TEST_IOS_CLIENT_ID:-}
fi
build=$(mktemp -d)

# How Google knows the app, see docs/IPHONE.md. Without it the values of Local.xcconfig count, or Google sign-in is off.
google=() # written out below as ${google[@]+...}, like the list above, because the Mac's old bash stops at an empty list
if [ -n "${GOOGLE_IOS_CLIENT_ID:-}" ]; then
  name=${GOOGLE_IOS_CLIENT_ID%.apps.googleusercontent.com}
  [ "$name" != "$GOOGLE_IOS_CLIENT_ID" ] || { echo "GOOGLE_IOS_CLIENT_ID has to end in .apps.googleusercontent.com"; exit 1; }
  google=(GOOGLE_CLIENT_ID="$GOOGLE_IOS_CLIENT_ID" GOOGLE_REVERSED_CLIENT_ID="com.googleusercontent.apps.$name")
fi

xcodebuild -version
if [ "$what" = file ]; then
  xcodebuild -project "$project" -scheme iosApp -configuration Release -sdk iphoneos \
    -destination generic/platform=iOS -derivedDataPath "$build" \
    CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO CODE_SIGN_IDENTITY= ${edition[@]+"${edition[@]}"} ${google[@]+"${google[@]}"} build >"$out/iphone-build.log" 2>&1 || {
      grep -E 'error:|FAILED' "$out/iphone-build.log" | sort -u | head -80
      exit 1
    }
  mkdir -p "$build/Payload"
  cp -R "$(find "$build/Build/Products/Release-iphoneos" -maxdepth 1 -name '*.app' | head -1)" "$build/Payload/"
  app=$(echo "$build"/Payload/*.app)
  # Xcode would fill in the app's name here, but it does not sign this build.
  rights() { sed "s/\$(APP_ID)/$bundle/" "iosApp/$1.entitlements" >"$build/$(basename "$1").entitlements"; echo "$build/$(basename "$1").entitlements"; }
  # "-" signs for no account. The parts inside come first, because the app's signature covers them.
  for part in SocialLinkWidget SocialLinkShare; do
    codesign --force --sign - --entitlements "$(rights "$part/$part")" --generate-entitlement-der "$app/PlugIns/$part.appex"
  done
  codesign --force --sign - --entitlements "$(rights iosApp/iosApp)" --generate-entitlement-der "$app"
  codesign --verify --deep --strict "$app"
  for part in "$app" "$app"/PlugIns/*.appex; do
    codesign --display --entitlements - --xml "$part" 2>/dev/null | grep -q "group.$bundle<" || { echo "No app group in $part"; exit 1; }
  done
  (cd "$build" && zip -qry "$out/$file.ipa" Payload)
  exit 0
fi

mkdir -p "$out/pictures"
phone=$(xcrun simctl list devices available -j | python3 -c '
import json, sys
phones = [d for os, ds in sorted(json.load(sys.stdin)["devices"].items()) if "iOS" in os for d in ds if d["name"] == "iPhone 17"]
print(phones[-1]["udid"])')
step() { echo "$(date +%T) $*"; }
step "Start of the build"
xcodebuild -project "$project" -scheme iosApp -configuration Debug -sdk iphonesimulator \
  -destination "id=$phone" -derivedDataPath "$build" \
  -resultBundlePath "$out/pictures/simulator.xcresult" \
  CODE_SIGN_IDENTITY=- CODE_SIGNING_REQUIRED=NO ${edition[@]+"${edition[@]}"} ${google[@]+"${google[@]}"} build >"$out/pictures/simulator-build.log" 2>&1 || {
    grep -E 'error:|FAILED' "$out/pictures/simulator-build.log" | sort -u | head -80
    exit 1
  }
step "The app is built"
# GitHub's Macs have little memory. The simulator and the build at the same time make each other several times slower.
./gradlew --stop >/dev/null
xcrun simctl boot "$phone"
xcrun simctl bootstatus "$phone"
step "The simulator is ready"
app=$(find "$build/Build/Products/Debug-iphonesimulator" -maxdepth 1 -name '*.app' | head -1)
xcrun simctl status_bar "$phone" override --time 9:41 --batteryState charged --batteryLevel 100

# The widget's file comes after the sample people are saved, so it also tells that the app is past its start.
widget_ready() {
  local group
  group=$(xcrun simctl get_app_container "$phone" "$bundle" "group.$bundle") || return 1
  python3 -c 'import json, sys; d = json.load(open(sys.argv[1])); assert len(d["days"]) == 14 and d["days"][0]["lines"]' "$group/widget.json" 2>/dev/null
}

slow=
for look in light dark; do
  xcrun simctl ui "$phone" appearance "$look"
  for tab in welcome today people calendar more person/demo_arun add/person add/reminder; do
    xcrun simctl uninstall "$phone" "$bundle" 2>/dev/null || true
    xcrun simctl install "$phone" "$app"
    if [ "$tab" = welcome ]; then
      started=$(xcrun simctl launch "$phone" "$bundle")
    else
      started=$(SIMCTL_CHILD_SOCIALLINK_SAMPLE=1 SIMCTL_CHILD_SOCIALLINK_TAB=$tab xcrun simctl launch "$phone" "$bundle")
      # The Mac is sometimes so slow that the app needs more than 8 seconds to start.
      tries=0
      until widget_ready || [ $((tries += 1)) -ge 60 ]; do sleep 1; done
      [ "$tries" -lt 60 ] || slow="$tab ($look)"
    fi
    sleep 8
    xcrun simctl io "$phone" screenshot "$out/pictures/${tab//\//-}-$look.png"
    # A simulator app is an ordinary Mac process, so its number tells whether it is still running.
    if ! kill -0 "${started##* }" 2>/dev/null; then
      echo "The app closed by itself on: $tab ($look)"
      sleep 5
      find ~/Library/Logs/DiagnosticReports -name '*.ips' -mmin -2 -exec cp {} "$out/pictures/" \;
      exit 1
    fi
  done
done

# What the pictures do not show: the Keychain works (the app writes "installed" only after using it), and the widget gets its data.
data=$(xcrun simctl get_app_container "$phone" "$bundle" data)
test -f "$data/Library/Application Support/SocialLink/installed" || { echo "The Keychain did not work"; exit 1; }
[ -z "$slow" ] || { echo "The widget did not get its data within a minute on: $slow"; exit 1; }
