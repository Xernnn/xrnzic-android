#!/usr/bin/env bash
# Starts the APK on the emulator that is running and fails if it dies within half a minute. Signed
# with a key made here and thrown away: this copy goes nowhere.
set -euxo pipefail
mkdir -p start
tools="$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -n 1)"
keytool -genkeypair -keystore throwaway.jks -storepass throwaway -alias t -keyalg RSA -dname CN=t
"$tools/apksigner" sign --ks throwaway.jks --ks-pass pass:throwaway --out start.apk androidApp-x86_64-release-unsigned.apk
adb install start.apk
adb logcat -c
adb shell monkey -p com.xern.xrnzic -c android.intent.category.LAUNCHER 1
sleep 30
adb exec-out screencap -p > start/first.png
adb logcat -d -b crash > start/crash.txt
adb logcat -d > start/log.txt
adb shell uiautomator dump /sdcard/ui.xml && adb pull /sdcard/ui.xml start/ui.xml || true
adb shell pidof com.xern.xrnzic
! grep -q 'Process: com.xern.xrnzic' start/crash.txt
