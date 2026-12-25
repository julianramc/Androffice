#!/usr/bin/env bash
# Temporary: an APK over another build's with the same signature keeps the app's data; one with
# another signature is refused
set -u
P=app.androffice.documents
emulator -avd test -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect > /dev/null 2>&1 &
adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; do sleep 2; done
adb root > /dev/null; adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; do sleep 2; done
times() { adb shell dumpsys package $P | tr -d '\r' | grep -E "firstInstallTime|lastUpdateTime|versionCode" | sort -u; }
failed=0
no() { echo "FAILED: $*"; failed=1; }
adb shell getprop ro.build.version.release
echo "-- first build"; adb install build/out/a.apk 2>&1 | grep . | tail -1
id=$(adb shell stat -c %u /data/data/$P | tr -d '\r')
adb shell "mkdir -p /data/data/$P/files/Androffice && echo mis-datos > /data/data/$P/files/Androffice/nota.txt && chown -R $id:$id /data/data/$P/files"
times
sleep 3
echo "-- the other build over it"; adb install -r build/out/b.apk 2>&1 | grep . | tail -1 | tee /tmp/r; grep -q Success /tmp/r || no "not installed"
times
[ "$(adb shell cat /data/data/$P/files/Androffice/nota.txt | tr -d '\r')" = mis-datos ] || no "the data is gone"
echo "-- it opens"; adb logcat -c; adb shell monkey -p $P -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1; sleep 15
adb shell dumpsys activity activities | grep -E "topResumedActivity" | head -1
adb logcat -d | grep -E "FATAL EXCEPTION" && no "it crashed"
echo "-- one with a temporary signature"; adb install -r build/out/sin-firma.apk 2>&1 | grep . | tail -1 | tee /tmp/r; grep -q INSTALL_FAILED_UPDATE_INCOMPATIBLE /tmp/r || no "it was not refused"
[ $failed = 0 ] && echo "ALL OK"
adb emu kill > /dev/null 2>&1
exit $failed
