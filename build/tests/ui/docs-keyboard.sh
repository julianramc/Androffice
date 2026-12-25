# A physical keyboard on documents: the desktop editors' shortcuts, pasting only the text, and the
# menu of the menu key

key() { adb shell input keycombination "$@"; sleep 1; }

open_document /src/document-templates/sample/sample.docx || return
adb shell input tap 540 1300
sleep 2
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
adb shell input text "KeyHeading"
adb shell input keyevent ENTER
wait_changed
adb shell input keyevent DPAD_UP
# Heading 2
key KEYCODE_CTRL_LEFT KEYCODE_ALT_LEFT KEYCODE_2
shot docs-keyboard-heading
# The heading's word copied, and only its text pasted into the line below
adb shell input keyevent MOVE_HOME
key KEYCODE_SHIFT_LEFT KEYCODE_MOVE_END
key KEYCODE_CTRL_LEFT KEYCODE_C
adb shell input keyevent DPAD_DOWN
key KEYCODE_CTRL_LEFT KEYCODE_SHIFT_LEFT KEYCODE_V
adb shell input text "Pasted"
sleep 2
shot docs-keyboard-pasted
adb shell input keyevent MENU
sleep 2
shot docs-keyboard-menu
expect 'text="Paste without format"'
expect 'text="Font and paragraph"'
adb shell input keyevent BACK
sleep 1
# Zoom stays on the document
key KEYCODE_CTRL_LEFT KEYCODE_EQUALS
key KEYCODE_CTRL_LEFT KEYCODE_EQUALS
shot docs-keyboard-zoom
key KEYCODE_CTRL_LEFT KEYCODE_0
close_and_pull
file_contains "KeyHeadingPasted"
unzip -p "$OUT/$NAME" word/document.xml | tr '>' '\n' | grep -q 'w:pStyle w:val="Heading2"\|w:pStyle w:val="[0-9]*"' || fail "no heading was saved"
