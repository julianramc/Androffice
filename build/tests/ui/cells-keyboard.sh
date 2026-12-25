# A physical keyboard on cells: Excel's keys
key() { adb shell input keycombination "$@"; sleep 1; }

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
expect 'text="Format cells"'
adb shell input keyevent BACK
sleep 1
close_and_pull
file_contains "DownKey"
