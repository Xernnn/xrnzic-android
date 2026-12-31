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

# The recognition page opens from the search field, and the switch for non-music parts is there. The
# emulator hears nothing, so what a microphone gives is not tried.
tap Search
tap 'Recognise a song'
tap Listen --look
shot recognise
adb shell input keyevent BACK
sleep 2
# A screen as tall as the page: scrolling this one kills the emulator, with or without the switch.
adb shell wm size 320x2300
sleep 5
tap Home
tap corner
tap Playback
tap 'Skip non-music parts'
shot skipping
tap 'Skip lengths'
shot skip-lengths
adb shell wm size reset
sleep 5

# How long a song takes to load, from the app's own SongTiming lines, and what the player shows of an
# episode. YouTube refuses GitHub's machines after the first one, so the two take turns: the song goes
# first in every other run, the episode in the rest.
play() {
  adb shell log -t SongTiming "== $1"
  adb shell am start -p com.xern.xrnzic -a android.intent.action.VIEW -d "https://music.youtube.com/watch?v=$2"
  sleep 30
}
# In an app that has been open for a while, then in a new process, which shows how long getting ready took.
song() {
  play 'open for a while' dQw4w9WgXcQ
  shot song
  tap 'Rick Astley'
  shot player
  adb shell am force-stop com.xern.xrnzic
  play 'new process' kJQP7kiw5Fk
}
# The seconds stand beside play, the first chapter's name opens them all, the speeds open from the time
# row, and after half a minute it goes on from where it was, in a new process too.
episode() {
  play 'an episode' L_Guz73e6fw
  tap 'Lex Fridman'
  shot episode
  tap Introduction
  shot chapters
  adb shell input keyevent BACK
  sleep 2
  tap 1x
  shot speeds
  sleep 15
  adb shell am force-stop com.xern.xrnzic
  play 'the episode again' L_Guz73e6fw
  tap 'Lex Fridman'
  shot goes-on
}
adb shell am force-stop com.xern.xrnzic
adb shell pm clear com.xern.xrnzic
adb shell monkey -p com.xern.xrnzic -c android.intent.category.LAUNCHER 1
sleep 25
if (( ${GITHUB_RUN_NUMBER:-0} % 2 )); then song; episode; else episode; song; fi
adb logcat -d -s SongTiming YouTubeScraper FaradayJsDecoder PoToken > start/timing.txt

adb logcat -d -b crash > start/crash.txt
adb logcat -d > start/log.txt
adb shell pidof com.xern.xrnzic
! grep -q 'Process: com.xern.xrnzic' start/crash.txt
