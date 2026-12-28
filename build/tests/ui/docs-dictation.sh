# Dictating. The emulator has nothing to hear and may not understand speech by itself: then it's told,
# and nothing else is asked for
adb shell pm revoke $PACKAGE android.permission.RECORD_AUDIO 2> /dev/null
open_document /src/document-templates/new/en-US/new.docx || return
command_named "voice" "Dictate"
sleep 2
shot docs-dictation-first
if screen | grep -q "turn speech into text without the Internet"; then
    echo "  this phone has no recognizer"
    tap_text "OK"
    sleep 1
else
    # The question about the microphone, and the bar below the document
    tap_node 'text="While using the app"'
    wait_for 'content-desc="Stop dictating"' 20
    sleep 3
    shot docs-dictation-bar
    expect 'content-desc="Language: '
    tap_desc "Stop dictating"
    sleep 1
    screen | grep -q 'content-desc="Stop dictating"' && fail "the bar stays"
fi
editor_shown || fail "the editor closed"
app_crashed && { fail "the app crashed"; crash_trace; }
close_and_pull

# The app's shortcut for a dictated note: a new document that asks for the same at once
adb shell appops set $PACKAGE MANAGE_EXTERNAL_STORAGE allow
adb shell pm grant $PACKAGE android.permission.POST_NOTIFICATIONS
adb shell am force-stop $PACKAGE
adb shell am start -n $PACKAGE/app.editors.manager.ui.activities.main.MainActivity --es create_type docx --ez KEY_DICTATE true > /dev/null
wait_for '(turn speech into text without the Internet|content-desc="Stop dictating"|text="While using the app")' 90
shot docs-dictation-note
adb shell am force-stop $PACKAGE
