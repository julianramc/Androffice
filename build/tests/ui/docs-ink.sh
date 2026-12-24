# Writing by hand on a document with a pen: the strokes are saved, a hand resting on the screen
# while the pen writes draws and scrolls nothing, fingers don't draw once a pen was used
SAMPLES=document-templates/sample

# A stroke of a pen through points "x y x y ...", in screen pixels
pen() {
    adb shell input stylus motionevent DOWN "$1" "$2"
    shift 2
    while [ $# -ge 4 ]; do
        adb shell input stylus motionevent MOVE "$1" "$2"
        shift 2
    done
    adb shell input stylus motionevent MOVE "$1" "$2"
    adb shell input stylus motionevent UP "$1" "$2"
}

ink_count() {
    unzip -p "$OUT/$NAME" word/document.xml | grep -o "<a:custGeom>" | wc -l
}

open_document $SAMPLES/sample.docx
unzip -p $SAMPLES/sample.docx word/document.xml | grep -o "<a:custGeom>" | wc -l > "$OUT/ink-before"
# Editing starts by itself; the pencil of the toolbar opens the pens
tap_tool "Draw"
sleep 6
expect 'content-desc="Finish writing"'
shot docs-ink-bar
pen 200 900 260 820 340 820 420 900 500 980 600 900
sleep 1
shot docs-ink-wet
pen 200 1100 700 1100
sleep 3
shot docs-ink-drawn
# The hand rests on the screen and moves while the pen writes
adb shell input stylus motionevent DOWN 200 1200
adb shell input stylus motionevent MOVE 300 1210
adb shell input touchscreen swipe 700 1700 700 1200 300
adb shell input stylus motionevent MOVE 500 1240
adb shell input stylus motionevent MOVE 700 1200
adb shell input stylus motionevent UP 700 1200
sleep 3
shot docs-ink-palm
sleep 1
# With a pen seen, a finger scrolls
adb shell input swipe 500 1500 500 1300 300
sleep 2
shot docs-ink-scrolled
tap_desc "Finish writing"
sleep 3
expect 'id/editorToolbar"'
shot docs-ink-done
close_and_pull
[ "$(ink_count)" -eq $(($(cat "$OUT/ink-before") + 3)) ] || fail "$(ink_count) freeform shapes, $(cat "$OUT/ink-before") before"
adb logcat -d | grep -iE "sdkjs:|CrashLog" | tail -5
