# Temporary: what the emulator has for the tests of reading aloud and of the clipboard
adb shell pm list packages | grep -i -E "chrome|webview|browser|tts|gm$|docs|messag|contacts|keep" | tr '\n' ' '; echo
adb shell settings get secure tts_default_synth
adb shell cmd package query-services -a android.intent.action.TTS_SERVICE 2>&1 | grep -E "name=|packageName=" | sort -u | head
adb shell ls -R /product/app /system/app /product/priv-app 2>/dev/null | grep -i -E "tts|speech|chrome|webview|browser" | head -20
adb shell pm path com.google.android.tts
adb shell am start -a android.intent.action.VIEW -d "https://example.com" 2>&1 | tail -2
sleep 8
adb shell dumpsys activity activities | grep topResumedActivity
shot probe-browser
