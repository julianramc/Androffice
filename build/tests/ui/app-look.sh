# How the app looks: a colour and graphite behind are chosen by pictures, and the first screen and an
# editor have them
LOOK=$FILES_DIR/appearance
adb shell am force-stop $PACKAGE
adb shell rm -f "$LOOK"
adb shell pm grant $PACKAGE android.permission.POST_NOTIFICATIONS

# The colour of a point of the screen, RRGGBB
pixel() {
    adb exec-out screencap > "$OUT/screen.raw"
    width=$(od -An -tu4 -N4 "$OUT/screen.raw" | tr -d ' ')
    od -An -tx1 -j $((16 + ($2 * width + $1) * 4)) -N3 "$OUT/screen.raw" | tr -d ' \n'
    rm -f "$OUT/screen.raw"
}
expect_pixel() {
    for _ in 1 2 3 4 5; do color=$(pixel "$1" "$2"); [ "$color" = "$3" ] && return; sleep 1; done
    fail "$4: the colour at $1,$2 is $color, not $3"
}

adb shell am start -n $PACKAGE/lib.home.ui.AppearanceActivity > /dev/null
wait_for 'text="As the phone"' 30
expect 'content-desc="Your phone'
shot look-first
tap_desc "Violet"
sleep 3
tap_text "Graphite"
sleep 3
tap_text "Dark"
sleep 4
shot look-dark
adb shell cat "$LOOK" | tr -d '\r' | tr '\n' ' ' | grep -q "mode=DARK accent=VIOLET dark=GRAPHITE" || fail "it isn't kept: $(adb shell cat "$LOOK")"
expect_pixel 20 1900 1a1b1e "the settings"

# The first screen: behind, and its bar
adb shell monkey -p $PACKAGE -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1
sleep 8
[ -n "$(center 'text="Skip"')" ] && tap_text "Skip" && sleep 2
shot look-home
expect_pixel 8 1000 1a1b1e "the first screen"

# An editor, whose window is of another process
open_document /src/document-templates/sample/sample.xlsx || return
shot look-cells
expect_pixel 540 150 27292d "the editor's bar"

# In light, with the phone's own colours
adb shell am force-stop $PACKAGE
adb shell am start -n $PACKAGE/lib.home.ui.AppearanceActivity > /dev/null
wait_for 'text="As the phone"' 30
tap_text "Light"
sleep 4
tap_node 'content-desc="Your phone'
sleep 4
shot look-light
adb shell cat "$LOOK" | tr -d '\r' | tr '\n' ' ' | grep -q "mode=LIGHT accent=SYSTEM" || fail "it isn't kept: $(adb shell cat "$LOOK")"

# As it was
adb shell am force-stop $PACKAGE
adb shell rm -f "$LOOK"
crashed && fail "it crashed"
