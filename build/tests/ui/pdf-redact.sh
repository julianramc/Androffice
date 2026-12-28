# Blacking data out of a PDF: it's marked with a finger and by its text, and once it's applied and
# saved the file doesn't have it any more, not even in its older parts
# (the sample PDF is a form of the document editor)
open_document /src/editors-engine/tests/documents/subset-fonts.pdf || return
[ -n "$(center 'content-desc="Edit"')" ] && tap_desc "Edit" && sleep 3
command_named "black" "Black out data"
wait_for 'text="Drag over what nobody should see."' 10
shot pdf-redact-bar
# Over the title of the first page
adb shell input swipe 120 385 480 445 800
wait_for 'text="1 mark. It can still be read' 20
shot pdf-redact-area
tap_desc "Find a text and mark it"
sleep 1
adb shell input text "Nombre"
tap_text "Mark"
wait_for 'text="[0-9]+ marks. They can still be read' 20
shot pdf-redact-marked
[ -z "$(center 'content-desc="Edit text"')" ] || fail "the tools are over its bar"
# Leaving asks what to do with what is only marked
adb shell input keyevent BACK
wait_for 'text="What is marked can still be read. Black it out now."' 10
tap_text "Cancel"
sleep 1
tap_text "Black out"
wait_for 'text="Black out what is marked."' 10
shot pdf-redact-question
adb shell input tap $(screen | grep -F 'text="Black out"' | tail -1 | center_of)
sleep 6
shot pdf-redact-done
tap_desc "Close"
sleep 1
adb shell input keyevent BACK
sleep 3
shot pdf-redact-leaving
for button in "Replace" "Save" "Save changes"; do
    [ -n "$(center "text=\"$button\"")" ] && tap_text "$button" && sleep 5 && break
done
adb pull "$FILES_DIR/$NAME" "$OUT/pdf-redact.pdf" > /dev/null || fail "no PDF"
adb logcat -d -s ForgetProvider EditorViewer | tail -5
# Written whole, without what it had before (saving alone adds a part to it). That what was deleted
# isn't in it is tested with the engine and with the app's PDF tools
[ "$(grep -a -c '%%EOF' "$OUT/pdf-redact.pdf")" = 1 ] || fail "the file has $(grep -a -c '%%EOF' "$OUT/pdf-redact.pdf") parts"
app_crashed && { fail "the app crashed"; crash_trace; }
