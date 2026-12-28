# The final version over the trial one that he has: same key, and his files and settings stay
data() { adb shell "cd /data/data/$PACKAGE && find files shared_prefs databases -type f 2>/dev/null | sort | xargs md5sum" | tr -d '\r'; }
installed() { adb shell dumpsys package $PACKAGE | grep -E "firstInstallTime|lastUpdateTime|versionName|versionCode|pkgFlags|signatures=" | sort -u; }
new=$(find /src/build/nuevo -name "*x86_64*release*.apk" | head -1)
[ -f "$new" ] || { fail "no final version to install"; return; }
adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p $PACKAGE > /dev/null
sleep 12; shot upgrade-before-1
screen | grep -o 'text="[^"]*"' | sort -u | tr '\n' ' '; echo
for button in "Skip" "SKIP" "Next" "Got it" "Agree"; do [ -n "$(center "text=\"$button\"")" ] && tap_text "$button" && sleep 3; done
shot upgrade-before-2
open_document /src/document-templates/sample/sample.docx || return
adb shell am force-stop $PACKAGE; sleep 2
installed; data > "$OUT/before.txt"; wc -l < "$OUT/before.txt"
echo "installing $(basename "$new")"
adb install -r "$new" 2>&1 | tail -2
installed; data > "$OUT/after.txt"
grep -v "profile" "$OUT/before.txt" | while read -r line; do grep -q -F "$line" "$OUT/after.txt" || echo "changed: $line"; done | tee "$OUT/changed.txt"
[ -s "$OUT/changed.txt" ] && fail "the update changed the app's data"
adb shell dumpsys package $PACKAGE | grep pkgFlags | grep -q DEBUGGABLE && fail "it is still the trial version"
adb logcat -c
adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p $PACKAGE > /dev/null
sleep 12; shot upgrade-after-1
screen | grep -o 'text="[^"]*"' | sort -u | tr '\n' ' '; echo
crashed && fail "the app crashed after the update"
open_document /src/document-templates/sample/sample.docx && shot upgrade-after-2
