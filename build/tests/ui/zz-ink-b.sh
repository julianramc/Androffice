# Temporary: writing by hand on a sheet, again and again, telling what each step did
for turn in 1 2 3 4 5; do
    FAILED_BEFORE=$FAILED; FAILED=0
    echo "  turn $turn: load $(adb shell cat /proc/loadavg | cut -d' ' -f1)"
    open_document /src/document-templates/sample/sample.xlsx || continue
    tap_tool "Draw"
    sleep 3
    expect 'content-desc="Finish writing"'
    [ "$turn" = 1 ] || sleep $((turn % 2))
    pen_line 300 800 800 900
    pen_line 300 1100 800 1200
    wait_changed
    sleep 3
    adb exec-out screencap -p > /tmp/drawn.png
    tap_desc "Eraser"
    pen_line 550 1000 550 1300
    sleep 3
    adb exec-out screencap -p > /tmp/erased.png
    echo "    eraser: $(screen | grep -F 'content-desc="Eraser"' | grep -o 'checked="[a-z]*"\|selected="[a-z]*"\|bounds="[^"]*"' | tr '\n' ' ')"
    adb shell input swipe 500 1500 700 1200 300
    sleep 2
    adb exec-out screencap -p > /tmp/scrolled.png
    tap_desc "Finish writing"
    sleep 2
    close_and_pull
    expect_strokes 1
    if [ "$FAILED" = 1 ]; then
        for s in drawn erased scrolled; do cp /tmp/$s.png "$OUT/zz-ink-$turn-$s.png"; done
    fi
    [ "$FAILED_BEFORE" = 1 ] && FAILED=1
done
