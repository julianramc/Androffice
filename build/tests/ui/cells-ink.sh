# Writing by hand on a sheet with a pen: the strokes are saved on it, the eraser takes one away and
# a finger draws nothing
open_document /src/document-templates/sample/sample.xlsx || return
tap_tool "Draw"
sleep 3
expect 'content-desc="Finish writing"'
pen_line 300 800 800 900
pen_line 300 1100 800 1200
wait_changed
sleep 3
shot cells-ink-drawn
tap_desc "Eraser"
pen_line 550 1000 550 1300
sleep 3
shot cells-ink-erased
adb shell input swipe 500 1500 700 1200 300
sleep 2
shot cells-ink-scrolled
tap_desc "Finish writing"
sleep 2
expect 'id/editorToolbar"'
close_and_pull
expect_strokes 1
