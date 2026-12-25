# Temporary: a stroke, and out at once: it is asked to save and the stroke is saved. Writing starts
# by itself, without the pencil
open_document /src/document-templates/sample/sample.pptx || return
pen_line 300 700 800 760
adb shell input keyevent BACK
adb shell input keyevent BACK
sleep 4
shot zz-leaving
close_and_pull
expect_strokes 1
