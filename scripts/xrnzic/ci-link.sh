#!/usr/bin/env bash
# Links the app on the emulator with a stand-in for the laptop (ci-link.mjs) through Limusic's own
# sync server, running here. Nothing of it needs YouTube, so unlike ci-start.sh's tour it has to work.
set -euxo pipefail
rm -rf link && mkdir link
tools="$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -n 1)"
[ -f throwaway.jks ] || keytool -genkeypair -keystore throwaway.jks -storepass throwaway -alias t -keyalg RSA -dname CN=t
"$tools/apksigner" sign --ks throwaway.jks --ks-pass pass:throwaway --out link.apk androidApp-x86_64-release-unsigned.apk
adb install link.apk
adb logcat -G 8M
# Smaller, so that Settings needs no scrolling to reach Devices.
adb shell wm density 100
here="$(dirname "$0")"
# An emulator that has died leaves adb waiting for good.
adb() { timeout 150 adb "$@"; }
tap() { python3 "$here/ci-tap.py" "$@" 2>> link/missed.txt || true; sleep 2; }
shot() { adb exec-out screencap -p > "link/$1.png"; }
adb shell monkey -p com.xern.xrnzic -c android.intent.category.LAUNCHER 1
sleep 20

./limusic-sync > link/sync-server.txt 2>&1 &
server=$!
trap 'kill $server || true; adb logcat -d > link/log.txt || true' EXIT
# The invite names this server, so it has to be pasted: written into a field of the app and cut.
tap Library
tap 'New playlist'
tap 'Playlist link'
# Only now, for a code lasts two minutes.
node "$here/ci-link.mjs" link > link/peer.txt 2>&1 &
laptop=$!
sleep 2
adb shell input text "'$(cat link/link-code)@ws://10.0.2.2:8080/ws'"
sleep 1
adb shell input keycombination 113 29
adb shell input keycombination 113 52
adb shell input keyevent BACK
sleep 1
adb shell input keyevent BACK
# Android's own card about what was copied lies over the tabs for six seconds.
sleep 8
tap Home
tap corner
tap Devices
tap 'Type the code it shows' --below
adb shell input keycombination 113 50
sleep 1
shot 1-code
tap Link
sleep 3
shot 2-share
tap Share
sleep 12
shot 3-linked
# Back in Settings. Home comes last: the emulator dies now and then as it draws the mixes there.
adb shell input keyevent BACK
sleep 1
tap 'Hide playlists'
shot 4-hiding
tap 'Automatic playlists'
wait $laptop || { cat link/peer.txt; exit 1; }
cat link/link.txt
adb shell input keyevent BACK
adb shell input keyevent BACK
sleep 1
tap Home
tap 'The Kettles & Ví Dụ' --look
shot 5-home || true
