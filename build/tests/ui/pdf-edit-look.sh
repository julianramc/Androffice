#!/bin/bash
# "Edit text" on pages that sdkjs would draw differently afterwards: one turned in the file stays
# where it was, and one with a mask looks as it did, its text over a picture of the rest
edit_text() {
    screen | grep -q 'content-desc="Edit"' && tap_desc "Edit" && sleep 1
    adb logcat -c
    tap_tool "Edit text"
    sleep 6
}
open_document /src/editors-engine/tests/documents/turned.pdf || return
shot pdf-look-turned-before
edit_text
adb logcat -d -s EditorViewer | grep -q "stays as it was" && fail "the turned page wasn't made editable"
[ -n "$(center 'content-desc="Undo"')" ] || fail "nothing to undo"
shot pdf-look-turned-after
adb shell input keyevent HOME
sleep 2

open_document /src/build/tests/ui/files/masks.pdf || return
shot pdf-look-masks-before
edit_text
adb logcat -d -s EditorViewer | grep "stays as it was" && fail "the page with a mask wasn't made editable"
[ -n "$(center 'content-desc="Undo"')" ] || fail "nothing to undo"
shot pdf-look-masks-after
