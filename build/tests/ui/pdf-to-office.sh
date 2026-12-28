# A PDF and a photo of a sheet as a Word document and an Excel workbook, with their titles and tables
adb shell am force-stop $PACKAGE
fill_downloads /src/build/tests/ui/files/table.pdf /src/build/tests/ui/files/table.jpg
adb logcat -c

# In the folder shown, with the name offered; leaves the file in $OUT: save_as <name>
save_as() {
    sleep 4
    shot "pdf-to-office-saving-$1"
    [ -n "$(center 'text="SAVE"')" ] && tap_text "SAVE" || tap_text "Save"
    wait_for 'text="It was saved."' 90
    adb pull "/sdcard/Download/$1" "$OUT/pdf-to-office-$1" > /dev/null || fail "$1 wasn't saved"
}
# has <file> <part> <pattern> <what fails>
has() { unzip -p "$OUT/pdf-to-office-$1" "$2" | grep -q -E "$3" || fail "$4: $(unzip -p "$OUT/pdf-to-office-$1" "$2" | head -c 1500)"; }

convert() {
    adb shell am start -n $PACKAGE/lib.convert.ui.ConvertActivity > /dev/null
    wait_for 'text="Choose a file"' 30
    tap_text "Choose a file"
    pick_file table.pdf
    wait_for 'text="Text (.TXT.)"' 30
    tap_node "text=\"$1"
    sleep 1
    shot "pdf-to-office-$2"
    tap_text "Convert"
    wait_for "text=\"table.$2 is ready." 90
    tap_text "Save"
    save_as "table.$2"
}
convert "Word (DOCX)" docx
has table.docx word/document.xml 'Heading1"/></w:pPr><w:r><w:t[^>]*>Orders of the shop<' "the title isn't one"
has table.docx word/document.xml 'two lines that go together and a table with prices\.<' "the paragraph is cut"
has table.docx word/document.xml '<w:tbl>.*Desk lamp<.*1,250\.75<.*</w:tbl>' "there is no table"
tap_text "Open"
sleep 10
shot pdf-to-office-word-opened
editor_shown || fail "the Word document wasn't opened"
adb shell am force-stop $PACKAGE

convert "Excel (XLSX), its tables" xlsx
has table.xlsx xl/worksheets/sheet1.xml '<v>1250\.75</v>' "the prices aren't numbers"
has table.xlsx xl/worksheets/sheet1.xml '<v>0\.19</v>' "the taxes aren't percentages"
has table.xlsx xl/sharedStrings.xml 'Paper clips' "the names aren't there"
tap_text "Open"
sleep 10
shot pdf-to-office-excel-opened
editor_shown || fail "the workbook wasn't opened"
adb shell am force-stop $PACKAGE

# The picker shows photos without their names; there is only one
pick_photo() {
    wait_for 'documentsui:id/(thumbnail|icon_thumb)"' 20
    set -- $(screen | grep -E 'documentsui:id/(thumbnail|icon_thumb)"' | head -1 | center_of)
    adb shell input tap "${1:-207}" "${2:-410}"
}
# A photo of the same sheet
scan() {
    adb shell am start -n $PACKAGE/lib.ocr.scan.ui.ScanActivity > /dev/null
    wait_for 'text="From the gallery"' 30
    tap_text "From the gallery"
    pick_photo
    wait_for 'text="(Done|Page 1)"' 60
    [ -n "$(center 'text="Whole photo"')" ] && { tap_text "Whole photo"; sleep 1; tap_text "Done"; }
    wait_for 'text="Page 1"' 60
    tap_text "$1"
    sleep 1
    shot "pdf-to-office-scan-$2"
    tap_text "Save"
    save_as "Scan.$2"
    shot "pdf-to-office-scanned-$2"
}
scan "Word" docx
has Scan.docx word/document.xml 'Orders of the shop' "the photo's title wasn't read"
has Scan.docx word/document.xml '<w:tbl>.*Notebooks.*</w:tbl>' "the photo's table wasn't found"
adb shell am force-stop $PACKAGE
scan "Excel" xlsx
has Scan.xlsx xl/worksheets/sheet1.xml '<v>12\.00</v>' "the photo's prices aren't numbers"
has Scan.xlsx xl/sharedStrings.xml 'Notebooks' "the photo's names aren't there"
tap_text "Open"
sleep 10
shot pdf-to-office-scan-opened
adb shell am force-stop $PACKAGE

# The text of the photo, with its table in Excel
adb shell am start -n $PACKAGE/lib.ocr.ui.OcrActivity > /dev/null
wait_for 'text="Choose photos or PDFs"' 30
tap_text "Choose photos or PDFs"
pick_file table.jpg
wait_for 'text="Save tables in Excel"' 60
shot pdf-to-office-text
app_crashed && fail "the app crashed: $(crash_trace)"
adb shell am force-stop $PACKAGE
fill_downloads
