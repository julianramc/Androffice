# A physical keyboard on cells: Excel's keys
open_document /src/document-templates/sample/sample.xlsx || return
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
# A cell far from the others
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_END
adb shell input keyevent DPAD_DOWN
adb shell input keyevent DPAD_DOWN
adb shell input text "DownKey"
adb shell input keyevent ENTER
wait_changed
# Filled down into the cell below
key KEYCODE_CTRL_LEFT KEYCODE_D
shot cells-keyboard-filled
adb shell input keyevent MENU
sleep 2
shot cells-keyboard-menu
expect 'text="Sort and filter"'
adb shell input keyevent BACK
sleep 1
# Typed over a cell, an arrow enters it and goes on; Escape drops what is typed; Shift+Enter goes up
adb shell input text "FirstOver"
adb shell input keyevent DPAD_RIGHT
adb shell input text "SecondOver"
adb shell input keyevent TAB
adb shell input text "Dropped"
adb shell input keyevent ESCAPE
adb shell input text "Third"
key KEYCODE_SHIFT_LEFT KEYCODE_ENTER
sleep 2
shot cells-keyboard-moves
close_and_pull
file_contains "DownKey"
file_contains "FirstOver"
file_contains "SecondOver"
file_contains "Third"
unzip -p "$OUT/$NAME" '*.xml' | grep -q -F "Dropped" && fail "Escape entered the text"
