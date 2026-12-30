#!/bin/bash
# The text of a PDF changed as one would: "Edit text", a tap on a line, letters its font has in the
# file and others it hasn't, saved, and there again once it is opened
open_document /src/editors-engine/tests/documents/own-fonts.pdf || return
shot pdf-typing-before
screen | grep -q 'content-desc="Edit"' && tap_desc "Edit" && sleep 1
adb logcat -c
tap_tool "Edit text"
sleep 5
adb logcat -d -s EditorViewer | grep "stays as it was" && fail "the page wasn't made editable"
shot pdf-typing-editable
tap_node "Saldo final"
sleep 3
adb shell input keyevent KEYCODE_MOVE_HOME
adb shell input text "Nuevo%ssaldo%sQWX%s"
sleep 3
shot pdf-typing-typed
close_and_pull
grep -a -q '%%EOF' "$OUT/$NAME" || fail "no PDF"
cmp -s "$OUT/$NAME" /src/editors-engine/tests/documents/own-fonts.pdf && fail "nothing was saved"
adb logcat -c
adb shell am start -n "$PACKAGE/$ACTIVITY" -d "file://$FILES_DIR/$NAME" > /dev/null
wait_drawn
shot pdf-typing-saved
expect "QWX"
expect "Constancia de prueba"

# A contract with an empty space to sign and text over what one sees through: also saved
open_document /src/editors-engine/tests/documents/signature-space.pdf || return
screen | grep -q 'content-desc="Edit"' && tap_desc "Edit" && sleep 1
tap_tool "Edit text"
sleep 5
tap_node "Contrato"
sleep 3
adb shell input text "XYZ"
sleep 3
shot pdf-typing-contract
close_and_pull
adb logcat -c
adb shell am start -n "$PACKAGE/$ACTIVITY" -d "file://$FILES_DIR/$NAME" > /dev/null
wait_drawn
expect "XYZ"
shot pdf-typing-contract-saved
