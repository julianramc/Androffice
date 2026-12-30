#!/bin/bash
# "Edit text" always tells what came of it: what can be tapped is outlined, of a signed document that
# its signature won't hold, and of a page that stays as it was why, with what one can do instead
DOCUMENTS=/src/editors-engine/tests/documents
edit_text() {
    screen | grep -q 'content-desc="Edit"' && tap_desc "Edit" && sleep 1
    adb logcat -c
    tap_tool "Edit text"
    sleep 5
}

# Signed, with its signature and a stamp seen on the page
open_document $DOCUMENTS/signature-stamp.pdf || return
shot pdf-reasons-signed-before
edit_text
adb logcat -d -s EditorViewer | grep -q "stays as it was" && fail "the signed page wasn't made editable"
expect 'text="This PDF is signed"'
shot pdf-reasons-signed-told
tap_text "Got it"
sleep 1
expect 'content-desc="Undo"'
expect 'content-desc="Edit text"'
shot pdf-reasons-signed-after

# Scanned: nothing to change
open_document $DOCUMENTS/scanned.pdf || return
edit_text
adb logcat -d -s EditorViewer | grep -q "page 1 stays as it was: PICTURE" || fail "the scanned page was made editable"
expect 'text="This page is as it was"'
expect 'text="Read its text (OCR)"'
shot pdf-reasons-picture
tap_text "Write on top"
sleep 3
adb shell input text "Nota"
wait_changed
shot pdf-reasons-picture-written

# One that would look different: only if one wants
open_document /src/build/tests/ui/files/outlined.pdf || return
edit_text
expect 'text="Edit anyway"'
shot pdf-reasons-changed
adb logcat -c
tap_text "Edit anyway"
sleep 5
adb logcat -d -s EditorViewer | grep -q "stays as it was" && fail "it wasn't edited anyway"
wait_changed
shot pdf-reasons-changed-edited
adb shell input keyevent HOME
sleep 2
