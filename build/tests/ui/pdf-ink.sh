# Writing by hand on a PDF with a pen: the strokes are saved as ink annotations, which other
# readers show, a finger draws nothing
# (the sample is a form made for filling in, where nothing can be drawn)
open_document /src/document-templates/new/en-US/new.pdf || return
tap_tool "Draw"
sleep 3
expect 'content-desc="Finish writing"'
pen_line 300 800 800 900
pen_line 300 1100 800 1050
wait_changed
sleep 3
shot pdf-ink-drawn
adb shell input swipe 500 1500 700 1200 300
sleep 2
tap_desc "Finish writing"
sleep 2
expect 'id/editorToolbar"'
close_and_pull
strokes=$(grep -a -o "/Subtype */Ink" "$OUT/$NAME" | wc -l)
[ "$strokes" -eq 2 ] || fail "$strokes ink annotations saved, not 2"
