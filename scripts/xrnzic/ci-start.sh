#!/usr/bin/env bash
# Starts the APK on the emulator that is running and fails if it dies within half a minute. Signed
# with a key made here and thrown away: this copy goes nowhere. Then it brings in a public playlist
# and photographs For you, a mix and the settings. YouTube may turn GitHub's machines away, so a step
# of that tour that finds nothing is written down and fails nothing; a crash always does.
set -euxo pipefail
mkdir -p start
tools="$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -n 1)"
keytool -genkeypair -keystore throwaway.jks -storepass throwaway -alias t -keyalg RSA -dname CN=t
"$tools/apksigner" sign --ks throwaway.jks --ks-pass pass:throwaway --out start.apk androidApp-x86_64-release-unsigned.apk
adb install start.apk
adb logcat -G 8M
adb logcat -c
adb shell monkey -p com.xern.xrnzic -c android.intent.category.LAUNCHER 1
sleep 30
adb exec-out screencap -p > start/first.png
adb shell uiautomator dump /sdcard/ui.xml && adb pull /sdcard/ui.xml start/ui.xml || true
adb shell pidof com.xern.xrnzic

here="$(dirname "$0")"
playlist='https://music.youtube.com/playlist?list=PLwWmrxzJrCovLCddPDam6D7BtgNMbHOyO'
tap() { python3 "$here/ci-tap.py" "$@" 2>> start/missed.txt || true; sleep 3; }
shot() { adb exec-out screencap -p > "start/$1.png"; }

tap Library
tap 'New playlist'
tap 'Playlist link'
adb shell input text "'$playlist'"
shot link
tap Add
sleep 15
shot copied
adb shell input keyevent BACK
sleep 2
tap Home
tap Discover --look
sleep 5
shot for-you
tap Discover
shot discover
tap 'Save as playlist'
sleep 3
shot saved
adb shell input keyevent BACK
sleep 2
adb shell input keyevent BACK
sleep 2
# Back to Home, wherever the last steps ended.
adb shell monkey -p com.xern.xrnzic -c android.intent.category.LAUNCHER 1
sleep 3
tap Home
tap corner
shot settings
tap 'For you'
shot learns-from
adb shell input keyevent BACK
sleep 2
tap 'Hide playlists'
tap 'Automatic playlists'
tap 'List of playlists'
shot hiding
adb shell input keyevent BACK
sleep 2
adb shell input keyevent BACK
sleep 2
tap Library
shot library-hidden
tap Playlists
shot playlists-page

# Linked with a stand-in for the laptop through Limusic's own sync server, running here (nothing of
# this needs YouTube, so it has to work). The invite names that server, so it is pasted: written into
# a field of the app and cut from it.
./limusic-sync > start/sync-server.txt 2>&1 &
sleep 1
node "$here/ci-link.mjs" start > start/link-peer.txt 2>&1 &
laptop=$!
sleep 2
tap 'New playlist'
tap 'Playlist link'
adb shell input text "'$(cat start/link-code)@ws://10.0.2.2:8080/ws'"
sleep 1
adb shell input keycombination 113 29
shot link-written
adb shell input keycombination 113 52
sleep 1
shot link-cut
adb shell input keyevent BACK
sleep 1
adb shell input keyevent BACK
sleep 2
adb shell monkey -p com.xern.xrnzic -c android.intent.category.LAUNCHER 1
sleep 3
# Smaller, so that Devices is on the screen: a swipe there takes the whole emulator down.
adb shell wm density 100
sleep 3
tap Home
tap corner
shot link-settings
tap Devices
tap 'Type the code it shows' --below
adb shell input keycombination 113 50
sleep 2
shot link-code
tap Link
sleep 5
shot link-share
tap Share
sleep 15
shot linked
adb shell input keyevent BACK
sleep 2
adb shell input keyevent BACK
sleep 2
adb shell monkey -p com.xern.xrnzic -c android.intent.category.LAUNCHER 1
sleep 3
tap Home
tap 'The Kettles & Ví Dụ' --look
sleep 3
shot link-home
tap corner
tap 'Hide playlists'
shot link-hiding
tap 'Automatic playlists'
linked=0
wait $laptop || linked=1

# How long a song takes to load, from the app's own SongTiming lines: in an app that has been open
# for a while, then in a new process. YouTube refuses GitHub's machines after a song or two, so the
# first one counts and the second shows how long getting ready took.
play() {
  adb shell log -t SongTiming "== $1"
  adb shell am start -p com.xern.xrnzic -a android.intent.action.VIEW -d "https://music.youtube.com/watch?v=$2"
  sleep 30
}
adb shell am force-stop com.xern.xrnzic
adb shell pm clear com.xern.xrnzic
adb shell monkey -p com.xern.xrnzic -c android.intent.category.LAUNCHER 1
sleep 25
play 'open for a while' dQw4w9WgXcQ
shot song
adb shell am force-stop com.xern.xrnzic
play 'new process' kJQP7kiw5Fk
adb logcat -d -s SongTiming YouTubeScraper FaradayJsDecoder PoToken > start/timing.txt

adb logcat -d -b crash > start/crash.txt
adb logcat -d > start/log.txt
adb shell pidof com.xern.xrnzic
! grep -q 'Process: com.xern.xrnzic' start/crash.txt
cat start/link-peer.txt
[ "$linked" = 0 ]
