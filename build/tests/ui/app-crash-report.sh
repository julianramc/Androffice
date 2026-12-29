# A crash in native code: the next start tells about it in the phone's language and offers a report that
# says where it was; sharing it doesn't lose it, and it is deleted from the settings
reports() { adb shell "ls $FILES_DIR/crash-reports 2> /dev/null" | tr -d '\r' | grep txt; }
launch() {
    adb shell am force-stop $PACKAGE
    adb shell monkey -p $PACKAGE -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1
    sleep 8
    # What it tells the first time
    for skip in Skip Saltar; do [ -n "$(center "text=\"$skip\"")" ] && tap_text "$skip" && sleep 2; done
}
# With another language than the last time, the app asks first which one to go on with: the answer given
answer_language() {
    answer=$(screen | grep -o -E "text=\"($1)[^\"]*\"" | head -1)
    [ -z "$answer" ] || { tap_node "$answer"; sleep 4; }
}
adb shell appops set $PACKAGE MANAGE_EXTERNAL_STORAGE allow
adb shell pm grant $PACKAGE android.permission.POST_NOTIFICATIONS
adb shell "rm -rf $FILES_DIR/crash-reports"
open_document /src/document-templates/new/en-US/new.docx || return
adb shell "kill -SEGV \$(pidof $PACKAGE)"
sleep 6
# The crash that the end of the test would tell about
adb logcat -c

adb shell cmd locale set-app-locales $PACKAGE --user current --locales es-CO
launch
answer_language "Continue using|Continuar utilizando"
expect 'text="La app se cerró de repente"'
shot app-crash-report
adb shell cmd locale set-app-locales $PACKAGE --user current --locales ""
launch
answer_language "Good|Bien"
expect 'text="The app stopped unexpectedly"'
report=$(adb shell "cat $FILES_DIR/crash-reports/crash-*.txt" | tr -d '\r')
echo "$report" | head -12 | cut -c1-160 | sed 's/^/  | /'
echo "$report" | grep -q "^Crash in native code at .* in $PACKAGE" || fail "the report doesn't tell what it is"
echo "$report" | grep -q "^SIGSEGV" || fail "the report doesn't tell the signal"
echo "$report" | grep -q "^#00 " || fail "the report doesn't tell where it was"
echo "$report" | grep -q "^The engine's last steps:" || fail "the report doesn't tell what the engine did"

tap_text "Send report"
sleep 4
shot app-crash-report-share
adb shell input keyevent BACK
sleep 1
reports | grep -q "shared" || fail "the report was lost by sharing it"
launch
screen | grep -q 'text="The app stopped unexpectedly"' && fail "a shared report is offered again"

tap_text "Settings"
sleep 2
for _ in 1 2 3; do
    [ -n "$(center 'text="Help &amp; Feedback"')" ] && break
    adb shell input swipe 540 1500 540 700 300
    sleep 1
done
tap_node 'text="Help &amp; Feedback"'
sleep 2
tap_text "Problem reports"
sleep 2
shot app-crash-report-settings
tap_text "Delete"
sleep 2
[ -z "$(reports)" ] || fail "the report is still there"
screen | grep -q 'text="Problem reports"' && fail "the settings still have reports"
app_crashed && { fail "the app crashed"; crash_trace; }
