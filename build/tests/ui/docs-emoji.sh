# Emojis in what is pasted and in a document's name, and a PDF's link with letters written the old way:
# none of them may close the app
cp /src/build/tests/ui/files/emoji.docx "/tmp/party🎉.docx"
open_document "/tmp/party🎉.docx" || { app_crashed && crash_trace; return; }
adb shell input tap 540 900
sleep 2
key KEYCODE_CTRL_LEFT KEYCODE_A
key KEYCODE_CTRL_LEFT KEYCODE_C
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_END
key KEYCODE_CTRL_LEFT KEYCODE_V
sleep 2
shot docs-emoji
app_crashed && { fail "the app closed with an emoji"; crash_trace; return; }
close_and_pull
[ "$(unzip -p "$OUT/$NAME" word/document.xml | grep -o "🎉" | wc -l)" -ge 2 ] || fail "the emoji wasn't pasted"

open_document /src/build/tests/ui/files/link.pdf || { app_crashed && crash_trace; return; }
sleep 3
app_crashed && { fail "the app closed with a link"; crash_trace; return; }
adb shell input keyevent BACK
