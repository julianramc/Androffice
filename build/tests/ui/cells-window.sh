# A cell stays as typed when the window changes its size or the screen its colors before it was
# saved, also one that is still being typed
open_document /src/document-templates/sample/sample.xlsx || return
adb shell input keycombination KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
adb shell input text "KeptCell"
adb shell input keyevent ENTER
wait_changed
adb shell input text "HalfCell"
adb shell wm size 1600x2200
sleep 6
shot cells-window-wide
adb shell cmd uimode night yes > /dev/null
sleep 6
shot cells-window-night
screen | grep -F 'content-desc="Undo"' | grep -q 'enabled="true"' || fail "the change was lost"
adb shell cmd uimode night no > /dev/null
adb shell wm size reset
sleep 6
adb shell input keyevent ENTER
sleep 2
close_and_pull
file_contains "KeptCell"
file_contains "HalfCell"
