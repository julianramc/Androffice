# A table inserted, its borders dragged with a finger, and its panel: size, split cells
open_document /src/document-templates/new/en-US/new.docx || return
# The pages as they are printed: the grips are there
tap_desc "File"
sleep 2
[ -n "$(center 'text="Mobile view"')" ] && tap_text "Mobile view" || adb shell input keyevent BACK
sleep 3
adb shell input tap 540 700
sleep 2
tap_tool "Insert"
sleep 2
tap_text "Table"
sleep 5
shot docs-tables-styles
for style in "Table Grid" "Table Grid Light" "Plain Table 1"; do
    [ -n "$(center "content-desc=\"$style\"")" ] && break
done
tap_desc "$style"
sleep 4
wait_changed
adb shell input text "CellText"
sleep 2
shot docs-tables-inserted
# The first column's border, by its grip above the table: a third of the text's width from the left
size=$(adb shell wm size | tail -1 | grep -o '[0-9]*x[0-9]*'); width=${size%x*}
set -- $(center 'id/documentView"')
echo "  view center: $*, width $width"
for y in 420 440 460 480 500; do
    adb shell input swipe $((width * 379 / 1000)) $y $((width * 479 / 1000)) $y 600
    sleep 1
done
shot docs-tables-dragged
tap_tool "Format"
sleep 3
shot docs-tables-panel
tap_text "Size, header row and bands"
sleep 2
shot docs-tables-size
tap_text "Repeat the header row on each page"
sleep 2
adb shell input keyevent BACK
sleep 1
adb shell input keyevent BACK
sleep 1
close_and_pull
file_contains "CellText"
[ "$(count_in_file word/document.xml '<w:tblHeader')" -ge 1 ] || fail "the header row isn't repeated"
[ "$(count_in_file word/document.xml '<w:gridCol')" -ge 3 ] || fail "no table was saved"
unzip -p "$OUT/$NAME" word/document.xml | grep -o '<w:gridCol[^>]*>' | head -4
