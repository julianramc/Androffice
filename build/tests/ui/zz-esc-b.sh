# Temporary: what takes the Escape key while a cell is typed into (b)
open_document /src/document-templates/sample/sample.xlsx || return
bar() { echo "  $1: $(screen | grep -F 'id/cellText"' | grep -o ' text="[^"]*"\| focused="[^"]*"' | tr '\n' ' ') ime=$(adb shell dumpsys input_method | grep -o 'mInputShown=[a-z]*' | head -1)"; }

adb shell input text "Dropped"
sleep 4
bar typed
adb shell input keyevent ESCAPE
bar escape1
adb shell input keyevent ESCAPE
bar escape2
adb shell input keyevent 111
adb shell input text "Third"
bar third
shot zz-esc-b
adb logcat -d | grep -iE "InputMethod|LatinIme|Inputmanager|WindowManager.*key" | tail -15 | cut -c1-200
