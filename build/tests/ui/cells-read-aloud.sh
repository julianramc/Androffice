# Reading aloud: the rows of a sheet, the slides of a presentation, and the text of a PDF
reading() { adb logcat -d -s ReadAloud | grep -c "says"; }
wait_said() {
    for _ in $(seq 1 30); do [ "$(reading)" -ge "$1" ] && return 0; sleep 1; done
    fail "only $(reading) sentences were read, not $1"
    adb logcat -d -s ReadAloud | tail -5
}
open_document /src/document-templates/sample/sample.xlsx || return
adb logcat -c
key KEYCODE_CTRL_LEFT KEYCODE_ALT_LEFT KEYCODE_SPACE
wait_said 2
shot cells-read-aloud
tap_desc "Next sentence"
sleep 1
tap_desc "Next sentence"
sleep 1
shot cells-read-aloud-next
tap_desc "Voice"
sleep 2
expect 'text="More voices"'
shot cells-read-aloud-voices
adb shell input keyevent BACK
sleep 1
tap_desc "Stop reading"
sleep 1
open_document /src/document-templates/sample/sample.pptx || return
adb logcat -c
key KEYCODE_CTRL_LEFT KEYCODE_ALT_LEFT KEYCODE_SPACE
wait_said 2
shot slides-read-aloud
tap_desc "Stop reading"
sleep 1
open_document /src/document-templates/sample/sample.pdf || return
adb logcat -c
key KEYCODE_CTRL_LEFT KEYCODE_ALT_LEFT KEYCODE_SPACE
wait_said 1
sleep 1
shot pdf-read-aloud
true
