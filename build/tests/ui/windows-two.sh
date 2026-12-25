# Two documents at the same time, each in its window: both are edited and saved, and opening the
# second one takes nothing from the first
open_document /src/document-templates/sample/sample.docx || return
adb shell input tap 540 1300
sleep 2
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
adb shell input text "FirstWindow"
wait_changed
# The menu asks for the other document
tap_desc "File"
sleep 2
shot windows-two-menu
tap_text "Open another one beside"
sleep 6
shot windows-two-picker
screen | grep -q 'package="com[a-z.]*documentsui"' || fail "no file is asked for"
adb shell input keyevent BACK
sleep 3
adb push /src/document-templates/sample/sample.xlsx /data/local/tmp/beside.xlsx > /dev/null 2>&1
adb shell "cp /data/local/tmp/beside.xlsx $FILES_DIR/ && chown $APP_UID:$APP_UID $FILES_DIR/beside.xlsx && restorecon $FILES_DIR/beside.xlsx" > /dev/null 2>&1
# A new task, as the menu's "Open another one beside" starts it
adb shell am start -f 0x18000000 -n "$PACKAGE/lib.editors.gcells.ui.activities.CellsSecondActivity" -d "file://$FILES_DIR/beside.xlsx" > /dev/null
for _ in $(seq 1 40); do
    [ -n "$(center 'text="beside.xlsx"')" ] && [ -n "$(center 'text="Sales report"')" ] && break
    sleep 2
done
sleep 3
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
adb shell input text "SecondWindow"
adb shell input keyevent ENTER
wait_changed
shot windows-two-second
adb shell ps -A | grep -q "$PACKAGE:second" || fail "the second window isn't in a process of its own"
adb shell ls "/data/data/$PACKAGE/files/editor-windows" | tr '\n' ' '
# Back to the first one: it goes on, with its undo
adb shell input keyevent APP_SWITCH
sleep 1
adb shell input keyevent APP_SWITCH
sleep 4
shot windows-two-first
expect 'text="sample.docx"'
screen | grep -F 'content-desc="Undo"' | grep -q 'enabled="true"' || fail "the first document lost its change"
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
adb shell input text "Still"
sleep 2
close_and_pull
file_contains "StillFirstWindow"
NAME=beside.xlsx
adb shell input keyevent APP_SWITCH
sleep 2
adb shell input tap 540 900
sleep 3
shot windows-two-again
editor_shown || fail "the second window closed with the first one"
close_and_pull
file_contains "SecondWindow"
