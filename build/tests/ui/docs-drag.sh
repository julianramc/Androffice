# Text dragged to another place of its document, and to the document in the other half of the screen
NEW=/src/document-templates/new/en-US/new.docx

# The left of the text of a paragraph, a little inside, and its middle: at 'text="Moved'
word() {
    set -- $(screen | grep -F "$1" | head -1 | grep -o 'bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' | tr -d 'bounds="[' | tr ']' ' ' | tr ',' ' ')
    [ $# -eq 4 ] && echo "$(($1 + 60)) $((($2 + $4) / 2))"
}

open_document "$NEW" || return
adb shell input tap 540 700
sleep 2
adb shell input text "Moved%sword"
adb shell input keyevent ENTER ENTER ENTER ENTER
adb shell input text "Last"
sleep 2
# The first word is selected
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
key KEYCODE_CTRL_LEFT KEYCODE_SHIFT_LEFT KEYCODE_DPAD_RIGHT
adb shell input keyevent BACK
sleep 2
shot docs-drag-selected
# (the first time that the screen is asked for, the text of the pages is only being looked up)
wait_for 'text="Moved word"' 20
from=$(word 'text="Moved word"')
to=$(word 'text="Last"')
echo "  from $from to $to"
[ -n "$from" ] && [ -n "$to" ] || { fail "the paragraphs aren't on the screen"; screen | grep -E 'text="[^"]' | cut -c1-300 | sed 's/^/  /'; return; }
# Held over the other paragraph, the cursor there shows where it would go
adb shell "input motionevent DOWN $from; sleep 1; for i in 1 2 3 4 5; do input motionevent MOVE \$((${from% *} + (900 - ${from% *}) * i / 5)) \$((${from#* } + (${to#* } - ${from#* }) * i / 5)); done; sleep 2"
shot docs-drag-held
adb shell input motionevent UP 900 "${to#* }"
sleep 2
shot docs-drag-moved
expect 'text="LastMoved'
wait_changed
tap_desc "Undo"
sleep 2
expect 'text="Moved word"'
expect 'text="Last"'
tap_desc "Redo"
sleep 2
close_and_pull
unzip -p "$OUT/$NAME" word/document.xml | sed 's/<[^>]*>//g' | grep -q "wordLastMoved" || fail "the word wasn't moved: $(unzip -p "$OUT/$NAME" word/document.xml | sed 's/<[^>]*>//g')"

# Two documents in a split screen: what is dragged from one is copied to the other
cp "$NEW" /tmp/beside.docx
fill_downloads /tmp/beside.docx
open_document "$NEW" || return
adb shell input tap 540 700
sleep 2
adb shell input text "Taken"
sleep 1
adb shell input keyevent BACK
sleep 1
tap_desc "File"
sleep 2
tap_text "Open another one beside"
sleep 3
pick_file beside.docx
sleep 15
shot docs-drag-split
adb shell input tap 540 1800
sleep 3
shot docs-drag-beside
# To the first one again, in the upper half
adb shell input tap 700 500
sleep 2
key KEYCODE_CTRL_LEFT KEYCODE_A
adb shell input keyevent BACK
sleep 2
shot docs-drag-first
wait_for 'text="Taken"' 20
from=$(word 'text="Taken"')
echo "  from $from"
[ -n "$from" ] || { fail "the first document isn't on the screen"; return; }
adb shell "input motionevent DOWN $from; sleep 1; for i in 1 2 3 4 5 6; do input motionevent MOVE 500 \$((${from#* } + (1800 - ${from#* }) * i / 6)); done; sleep 2"
shot docs-drag-over
adb shell input motionevent UP 500 1800
sleep 3
adb shell input tap 540 2000
sleep 3
shot docs-drag-dropped
expect 'text="Taken"'
fill_downloads
