#!/bin/bash
# The text of a PDF made editable: it reads as before; leaving the app keeps the changes without
# touching the file, they come back, and the file changes only when they are saved. Discarding a
# document's changes leaves its file as it was too
SOURCE=/src/editors-engine/tests/documents/subset-fonts.pdf
open_document $SOURCE || return

original() { adb exec-out "cat $FILES_DIR/$NAME" > "$OUT/now.pdf"; cmp -s "$OUT/now.pdf" "$1"; }
drafts() { adb shell "ls $FILES_DIR/editor-drafts 2>/dev/null" | tr -d '\r' | grep -c -v '\.new$'; }

shot pdf-text-before
screen | grep -q 'content-desc="Edit"' && tap_desc "Edit" && sleep 1
tap_tool "Edit text"
sleep 3
shot pdf-text-editable
expect 'content-desc="Undo"'
# The name of the file has room beside the buttons
screen | grep -F 'id/editorTitle"' | grep -o 'bounds="[^"]*"' | tr -c '0-9\n' ' ' | awk '{ exit !($3 - $1 >= 240) }' || fail "the file's name has no room"

# Another app: the file stays as it was, its changes are kept beside it
adb shell input keyevent HOME
for _ in $(seq 1 15); do [ "$(drafts)" = 1 ] && break; sleep 1; done
[ "$(drafts)" = 1 ] || fail "the changes weren't kept"
original $SOURCE || fail "leaving the app changed the file"

# The app was ended meanwhile
adb shell am force-stop $PACKAGE
adb shell am start -n "$PACKAGE/$ACTIVITY" -d "file://$FILES_DIR/$NAME" > /dev/null
sleep 5
expect 'text="Unsaved changes"'
shot pdf-text-draft
adb logcat -c
tap_text "Recover changes"
wait_drawn
shot pdf-text-recovered
close_and_pull
[ "$(drafts)" = 0 ] || fail "the draft stayed after saving"
cmp -s "$OUT/$NAME" $SOURCE && fail "the changes weren't saved"
adb logcat -c
adb shell am start -n "$PACKAGE/$ACTIVITY" -d "file://$FILES_DIR/$NAME" > /dev/null
wait_drawn
screen | grep -q 'text="Unsaved changes"' && fail "asked for changes that are saved"
shot pdf-text-saved

# A document's changes discarded
open_document /src/document-templates/sample/sample.docx || return
adb shell input tap 500 900
sleep 1
adb shell input text "Discarded"
sleep 2
adb shell input keyevent BACK
sleep 1
[ -n "$(center 'text="Save changes?"')" ] || adb shell input keyevent BACK
sleep 1
tap_text "Discard"
sleep 4
editor_shown && fail "the editor didn't close"
original /src/document-templates/sample/sample.docx || fail "discarding saved the changes"
