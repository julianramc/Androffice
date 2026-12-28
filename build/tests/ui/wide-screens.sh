# A tablet: the app's places at the side, and a panel beside the document as wide as wanted

# The left or top of a node: left 'text="Home"'
left() { screen | grep -oE "$1[^>]*bounds=\"\[[0-9]+,[0-9]+\]" | head -1 | grep -oE '[0-9]+,[0-9]+\]$' | cut -d , -f 1; }
top() { screen | grep -oE "$1[^>]*bounds=\"\[[0-9]+,[0-9]+\]" | head -1 | grep -oE '[0-9]+,[0-9]+\]$' | tr -d ']' | cut -d , -f 2; }
# The panel's button; the first one with this name closes the document
close_panel() { adb shell input tap $(screen | grep -F 'content-desc="Close"' | tail -1 | center_of); }
tablet() {
    adb shell wm size "$1" > /dev/null
    adb shell wm density "$2" > /dev/null
    sleep 6
}

phone_again() {
    adb shell wm size reset > /dev/null
    adb shell wm density reset > /dev/null
    sleep 6
}

adb shell am force-stop $PACKAGE
adb shell pm grant $PACKAGE android.permission.POST_NOTIFICATIONS
tablet 1600x2560 320
adb shell am start -n $PACKAGE/app.editors.manager.ui.activities.main.MainActivity > /dev/null
wait_for 'text="(Settings|Skip)"' 40
[ -n "$(center 'text="Skip"')" ] && tap_text "Skip" && sleep 2
wait_for 'text="Settings"' 20
sleep 3
shot wide-screens-home
[ "$(top 'text="Home"')" -lt "$(top 'text="Settings"')" ] || fail "the app's places aren't at the side"
[ "$(left 'text="Settings"')" -lt 200 ] || fail "the app's places aren't at the start: $(left 'text="Settings"')"
tap_text "On Device"
sleep 3
shot wide-screens-device
tap_text "Settings"
sleep 3
expect 'text="Appearance"'
shot wide-screens-settings

open_document /src/document-templates/sample/sample.docx || { phone_again; return; }
adb shell input tap 600 1300
sleep 2
tap_desc "Format"
wait_for 'content-desc="Width of the panel"' 20
sleep 3
shot wide-screens-panel
# Dragged by the divider, the document is narrower and the panel wider
from=$(center 'content-desc="Width of the panel"')
[ -n "$from" ] || { phone_again; fail "no divider"; return; }
before=${from%% *}
adb shell input swipe $from $((before - 200)) ${from##* } 600
sleep 4
after=$(center 'content-desc="Width of the panel"')
after=${after%% *}
[ -n "$after" ] || { phone_again; fail "the divider is gone"; return; }
shot wide-screens-wider
[ "$after" -lt $((before - 60)) ] || fail "the panel isn't wider: $before, $after"
editor_shown || fail "the editor closed"
# As wide the next time, and a tap gives it its first width
close_panel
sleep 1
screen | grep -q 'content-desc="Width of the panel"' && fail "the divider stays with no panel"
shot wide-screens-closed
tap_desc "Format"
wait_for 'content-desc="Width of the panel"' 20
again=$(center 'content-desc="Width of the panel"')
[ -n "$again" ] || { phone_again; fail "the divider didn't come back"; return; }
[ $((${again%% *} - after)) -lt 5 ] && [ $((after - ${again%% *})) -lt 5 ] || fail "the width wasn't kept: $after, $again"
close_panel

phone_again
adb shell am force-stop $PACKAGE
