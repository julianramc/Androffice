# Diagnosis (trial only): which key is lost when formulas are typed fast in Spanish
adb shell cmd locale set-app-locales $PACKAGE --user current --locales es-CO
open_document /src/document-templates/new/en-US/new.xlsx || return
state_of() { echo "  $1: $(screen | grep -o -E '(text|content-desc)="[^"]+"' | grep -E '^text="(=|[A-Z][0-9]+"|[^"]*[;(])|, ' | head -6 | tr '\n' ' ')"; }
for round in 1 2 3 4 5 6 7 8 9 10; do
    [ $round -eq 6 ] && adb shell 'for i in 1 2 3; do (timeout 200 sh -c "while :; do :; done") > /dev/null 2>&1 & done' > /dev/null 2>&1 &
    key KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
    for value in "1,5" "=SUMA(A1;2,25)"; do
        adb shell "input text '$value'"
        adb shell input keyevent ENTER
    done
    adb shell "input text '=SI(A1>1;VERDADERO;FALSO)'"
    adb shell input keyevent ENTER
    state_of "$round after SI"
    shot "diag-$round"
    adb shell "input text '=AVERAGE(A1;2)'"
    adb shell input keyevent ENTER
    state_of "$round after AVERAGE"
    adb shell input keyevent ESCAPE
    adb shell input keyevent ESCAPE
    sleep 1
done
adb shell cmd locale set-app-locales $PACKAGE --user current --locales ""
