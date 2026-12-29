# A spreadsheet on a phone in Spanish: functions by their Spanish names, decimal commas and the day first
adb shell cmd locale set-app-locales $PACKAGE --user current --locales es-CO
open_document /src/document-templates/new/en-US/new.xlsx || { adb shell cmd locale set-app-locales $PACKAGE --user current --locales ""; return; }
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
for value in "1,5" "28/12/2026" "=SUMA(A1;2,25)" "=SI(A1>1;VERDADERO;FALSO)" "=AVERAGE(A1;2)"; do
    adb shell "input text '$value'"
    adb shell input keyevent ENTER
done
sleep 2
adb shell input keyevent DPAD_UP
sleep 1
expect 'text="=PROMEDIO(A1;2)"'
shot cells-spanish
adb shell "input text '=BUSCARV('"
sleep 2
shot cells-spanish-help
adb shell input keyevent ESCAPE
adb shell input keyevent ESCAPE
sleep 1
# Leaving asks in Spanish
adb shell input keyevent BACK
sleep 3
# The first one may only have closed the keyboard
screen | grep -q -F 'text="Guardar"' || { adb shell input keyevent BACK; sleep 3; }
tap_text "Guardar"
sleep 4
adb shell cmd locale set-app-locales $PACKAGE --user current --locales ""
close_and_pull
sheet=$(unzip -p "$OUT/$NAME" xl/worksheets/sheet1.xml)
echo "$sheet" | grep -q "<v>1.5</v>" || fail "the decimal comma wasn't understood"
echo "$sheet" | grep -q "<v>46384</v>" || fail "the date wasn't understood"
echo "$sheet" | grep -q "SUM(A1,2.25)" || fail "the function isn't saved as every program knows it"
echo "$sheet" | grep -q "AVERAGE(A1,2)" || fail "a function by its English name isn't saved"
