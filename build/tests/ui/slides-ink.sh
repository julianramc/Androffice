# Writing by hand on a slide with a pen: the strokes are saved on it, a finger draws nothing
open_document /src/document-templates/sample/sample.pptx || return
tap_tool "Draw"
sleep 3
expect 'content-desc="Finish writing"'
pen_line 300 700 800 760
pen_line 300 850 800 800
wait_changed
sleep 3
shot slides-ink-drawn
adb shell input swipe 500 800 700 700 300
sleep 2
tap_desc "Finish writing"
sleep 2
expect 'id/editorToolbar"'
close_and_pull
expect_strokes 2
