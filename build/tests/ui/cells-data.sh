# A column summed and filtered with the keyboard, and its filter's list
open_document /src/document-templates/new/en-US/new.xlsx || return
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
for value in Load 5 7 12; do
    adb shell input text "$value"
    adb shell input keyevent ENTER
done
wait_changed
key KEYCODE_ALT_LEFT KEYCODE_EQUALS
sleep 2
shot cells-data-sum
adb shell input keyevent DPAD_UP
key KEYCODE_CTRL_LEFT KEYCODE_SHIFT_LEFT KEYCODE_L
sleep 2
shot cells-data-filter
close_and_pull
unzip -p "$OUT/$NAME" 'xl/worksheets/sheet1.xml' | grep -o '<f[^/]*</f>' | grep -q "SUM(A2:A4)" || fail "no sum was saved"
unzip -p "$OUT/$NAME" 'xl/worksheets/sheet1.xml' | grep -q "<autoFilter" || fail "no filter was saved"
