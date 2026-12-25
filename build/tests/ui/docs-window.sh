# What is written stays, and can be undone, when the window changes its size or the screen its
# density or colors, before it was saved: Android may start the activity again then

# Changes the screen, waits for the document to be drawn again and checks that the change is there
screen_changes() {
    adb shell "$1" > /dev/null
    sleep 6
    editor_shown || fail "the editor closed after: $1"
    screen | grep -F 'content-desc="Undo"' | grep -q 'enabled="true"' || fail "the change was lost after: $1"
    screen | grep -F 'content-desc="Redo"' | grep -q 'enabled="false"' || fail "something to redo after: $1"
    shot "docs-window-$2"
}

open_document /src/document-templates/sample/sample.docx || return
adb shell input tap 540 1300
sleep 2
adb shell input keycombination KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
adb shell input text "KeptWord"
wait_changed
screen_changes "wm size 1600x2200" wide
screen_changes "wm size 1080x1200" low
screen_changes "wm size reset" back
screen_changes "wm density 320" density
screen_changes "wm density reset" density-back
screen_changes "cmd uimode night yes" night
# What can't be done looks so in the dark too
tap_desc "Undo"
sleep 2
shot docs-window-night-undone
tap_desc "Redo"
sleep 2
shot docs-window-night-redone
screen_changes "cmd uimode night no" day
# Still edited: typing goes on in the same document
adb shell input keycombination KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
adb shell input text "Then"
sleep 2
close_and_pull
file_contains "ThenKeptWord"
