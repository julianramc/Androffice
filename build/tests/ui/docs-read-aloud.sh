# Reading aloud with the device's voice: from the menu and the keys, its buttons, the marks on the
# page, and with another app in front
open_document /src/document-templates/sample/sample.docx || return
adb logcat -c
tap_desc "File"
sleep 2
tap_text "Read aloud"
reading() { adb logcat -d -s ReadAloud | grep -c "says"; }
wait_said() {
    for _ in $(seq 1 30); do [ "$(reading)" -ge "$1" ] && return 0; sleep 1; done
    fail "only $(reading) sentences were read, not $1"
    adb logcat -d -s ReadAloud | tail -5
}
wait_said 2
expect 'content-desc="Pause"'
shot docs-read-aloud
# The marks follow the words
sleep 1
shot docs-read-aloud-word
tap_desc "Pause"
sleep 2
expect 'content-desc="Go on reading"'
said=$(reading)
sleep 3
[ "$(reading)" -eq "$said" ] || fail "it goes on while it is paused"
tap_desc "Next sentence"
sleep 1
shot docs-read-aloud-next
tap_desc "Go on reading"
wait_said $((said + 1))
tap_desc "Reading speed: 1×"
sleep 1
tap_text "1.25×"
sleep 1
expect 'content-desc="Reading speed: 1.25×"'
# With another app in front it goes on, with its buttons in the notifications
said=$(reading)
adb shell input keyevent HOME
wait_said $((said + 2))
adb shell dumpsys activity services "$PACKAGE" | grep -q "isForeground=true" || fail "no service keeps it going"
adb shell dumpsys media_session | grep -q "$PACKAGE" || fail "no media session"
adb shell cmd statusbar expand-notifications
sleep 3
shot docs-read-aloud-notification
# Its title brings the document back
tap_text "sample.docx"
sleep 4
editor_shown || { fail "the notification doesn't open the document"; adb shell cmd statusbar collapse; }
adb shell input keyevent HOME
sleep 1
adb shell input keyevent KEYCODE_MEDIA_PAUSE
sleep 2
said=$(reading)
sleep 4
[ "$(reading)" -eq "$said" ] || fail "the headphones' button doesn't pause it"
adb shell input keyevent KEYCODE_MEDIA_PLAY
wait_said $((said + 1))
adb shell input keyevent APP_SWITCH
sleep 2
adb shell input tap 540 1000
sleep 3
expect 'text="sample.docx"'
tap_desc "Stop reading"
sleep 2
screen | grep -q -F 'content-desc="Stop reading"' && fail "the buttons stay"
adb shell dumpsys activity services "$PACKAGE" | grep -q "ReadAloudService" && fail "the service stays"
# The keys: on and off
key KEYCODE_CTRL_LEFT KEYCODE_ALT_LEFT KEYCODE_SPACE
said=$(reading)
wait_said $((said + 1))
key KEYCODE_CTRL_LEFT KEYCODE_ALT_LEFT KEYCODE_SPACE
sleep 1
screen | grep -q -F 'content-desc="Stop reading"' && fail "the keys don't stop it"
true
