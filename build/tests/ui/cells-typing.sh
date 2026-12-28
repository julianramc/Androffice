# A value typed on the sheet goes into the active cell and is saved, also the one still being typed
open_document /src/document-templates/sample/sample.xlsx || return
expect 'content-desc="Format"'
adb shell input keycombination KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
adb shell input text "UiTestCell"
adb shell input keyevent ENTER
sleep 2
shot cells-typing
# Not entered yet: saving puts it into its cell first
adb shell input text "SavedCell"
key KEYCODE_CTRL_LEFT KEYCODE_S
sleep 3
adb pull "$FILES_DIR/$NAME" "$OUT/$NAME" > /dev/null 2>&1
file_contains "SavedCell"
shot cells-typing-saved
adb shell input keyevent ENTER
# And leaving
adb shell input text "LeftCell"
sleep 1
shot cells-typing-left
close_and_pull
file_contains "UiTestCell"
file_contains "SavedCell"
file_contains "LeftCell"
