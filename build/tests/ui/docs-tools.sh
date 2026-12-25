# Links, equations, copied formats and styles in a document
open_document /src/document-templates/new/en-US/new.docx || return
adb shell input tap 540 700
sleep 2
adb shell input text "Boldness"
key KEYCODE_SHIFT_LEFT KEYCODE_MOVE_HOME
key KEYCODE_CTRL_LEFT KEYCODE_B
# Its format for the next line
key KEYCODE_CTRL_LEFT KEYCODE_SHIFT_LEFT KEYCODE_C
adb shell input keyevent MOVE_END
adb shell input keyevent ENTER
key KEYCODE_CTRL_LEFT KEYCODE_B
adb shell input text "Painted"
key KEYCODE_SHIFT_LEFT KEYCODE_MOVE_HOME
key KEYCODE_CTRL_LEFT KEYCODE_ALT_LEFT KEYCODE_V
adb shell input keyevent MOVE_END
adb shell input keyevent ENTER
# An equation as it is typed
key KEYCODE_ALT_LEFT KEYCODE_EQUALS
sleep 2
adb shell "input text 'x=(a+b)/2'"
sleep 1
shot docs-tools-equation
tap_text "Insert"
sleep 3
adb shell input keyevent ENTER
# A link
key KEYCODE_CTRL_LEFT KEYCODE_K
sleep 2
adb shell input text "example.org"
sleep 1
shot docs-tools-link
tap_text "OK"
sleep 3
shot docs-tools-page
# The style of the text, for the whole document
tap_tool "Format"
sleep 3
shot docs-tools-panel
close_and_pull
unzip -p "$OUT/$NAME" word/document.xml | grep -q "<m:f>" || fail "no fraction was saved"
unzip -p "$OUT/$NAME" word/document.xml | grep -q "<w:hyperlink" || fail "no link was saved"
file_has_text word/document.xml "Painted"
[ "$(count_in_file word/document.xml '<w:b/>|<w:b w:val="(1|true)"/>')" -ge 2 ] || fail "the format wasn't given to the second line"
