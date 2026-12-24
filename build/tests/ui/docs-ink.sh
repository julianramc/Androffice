# Writing by hand on a document with a pen: the strokes are saved, a hand that rests on the screen
# while the pen writes draws and scrolls nothing, and a finger draws nothing once a pen was used

# A pen's stroke through points "x y x y ...", in screen pixels
pen_through() {
    adb shell input stylus motionevent DOWN "$1" "$2"
    shift 2
    while [ $# -ge 4 ]; do
        adb shell input stylus motionevent MOVE "$1" "$2"
        shift 2
    done
    adb shell input stylus motionevent MOVE "$1" "$2"
    adb shell input stylus motionevent UP "$1" "$2"
}

open_document /src/document-templates/sample/sample.docx || return
tap_tool "Draw"
# In mobile view the pens show the pages first
sleep 6
expect 'content-desc="Finish writing"'
shot docs-ink-bar
pen_through 200 900 260 820 340 820 420 900 500 980 600 900
sleep 1
shot docs-ink-wet
pen_line 200 1100 700 1100
sleep 3
shot docs-ink-drawn
# The hand comes down while the pen writes and moves: it scrolls nothing, and what was written stays
# (the emulator's Android gives the touch to the hand, so the stroke ends there)
adb shell input stylus motionevent DOWN 200 1200
adb shell input stylus motionevent MOVE 300 1210
adb shell input swipe 700 1700 700 1200 300
adb shell input stylus motionevent MOVE 500 1240
adb shell input stylus motionevent MOVE 700 1200
adb shell input stylus motionevent UP 700 1200
sleep 3
shot docs-ink-palm
# The pen is away: a finger scrolls
adb shell input swipe 500 1500 500 1300 300
sleep 2
shot docs-ink-scrolled
tap_desc "Finish writing"
sleep 3
expect 'id/editorToolbar"'
shot docs-ink-done
close_and_pull
expect_strokes 3
