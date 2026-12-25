# Temporary: the eraser tapped and the pen right after, again and again
WRONG=0
open_document /src/document-templates/sample/sample.xlsx || return
tap_tool "Draw"
sleep 3
eraser=$(center 'content-desc="Eraser"'); pen=$(center 'content-desc="Pen"')
echo "  eraser at $eraser, pen at $pen"
adb logcat -c
# Dark points where the eraser goes, of 10: a line was drawn if they all are
dark_points() {
    adb exec-out screencap > /tmp/turn.raw
    width=$(od -An -tu4 -N4 /tmp/turn.raw | tr -d ' ')
    dark=0
    for y in 1015 1043 1071 1099 1127 1155 1183 1211 1239 1267; do
        set -- $(od -An -tu1 -j $((16 + (y * width + 550) * 4)) -N 3 /tmp/turn.raw)
        [ $(($1 + $2 + $3)) -lt 120 ] && dark=$((dark + 1))
    done
    echo $dark
}
for turn in $(seq 1 30); do
    # The pen writes a line; the eraser, tapped with a finger, takes it away at once
    adb shell "input tap $pen; input stylus swipe 300 1100 800 1200 250; sleep 0.5; input tap $eraser; input stylus swipe 550 1000 550 1300 250"
    sleep 2
    dark=$(dark_points)
    [ "$dark" -ge 8 ] && { WRONG=$((WRONG + 1)); shot "zz-turn-$turn"; }
    echo "  turn $turn: $dark dark; tapped before the pen: $(adb logcat -d -s EditorViewer | grep -c "tapped just before")"
done
shot zz-last
echo "  $WRONG of 30 drew"
[ "$WRONG" = 0 ] || fail "the eraser drew"
