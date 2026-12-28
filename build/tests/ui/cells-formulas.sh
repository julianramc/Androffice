# What the cells selected add up to, and formulas with their cells in colour
open_document /src/document-templates/new/en-US/new.xlsx || return
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
for value in 10 20 30; do adb shell input text $value; adb shell input keyevent ENTER; done
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
key KEYCODE_SHIFT_LEFT KEYCODE_DPAD_DOWN
key KEYCODE_SHIFT_LEFT KEYCODE_DPAD_DOWN
wait_for 'content-desc="Sum: 60"' 10
expect 'content-desc="Average: 20"'
expect 'content-desc="Count: 3"'
shot cells-formulas-pill
# Another cell alone has none
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
adb shell input keyevent DPAD_RIGHT
sleep 2
screen | grep -q 'content-desc="Sum: 60"' && fail "the pill stays for one cell"
# Typing a formula: its cells are coloured on the sheet and in the bar, which F4 fixes
adb shell "input text '=SUM(A1:A3)*A2'"
sleep 2
adb shell input keyevent F4
sleep 1
expect 'text="=SUM(A1:A3)*$A$2"'
shot cells-formulas-colours
tap_desc "Show the whole formula"
sleep 1
expect 'content-desc="Show one line"'
shot cells-formulas-expanded
adb shell input keyevent ENTER
sleep 1
close_and_pull
file_contains '$A$2'
