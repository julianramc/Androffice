# The floating toolbar, which has the tools of what is selected; a function found by its name; and
# the document renamed at its title
OPEN_WITH=$READ_ONLY
open_document /src/document-templates/sample/sample.docx || return
expect 'content-desc="Find"'
expect 'content-desc="Page colours"'
shot docs-toolbar-reading

open_document /src/document-templates/new/en-US/new.docx || return
expect 'content-desc="Bold"'
screen | grep -q 'content-desc="Insert row below"' && fail "the table's tools show without a table"
shot docs-toolbar-text

# A table is inserted with the finder of functions: by another name for it, with a mistake
tap_desc "File"
sleep 1
tap_text "Search for a function"
sleep 4
adb shell input text "tabel"
sleep 1
expect 'text="Table"'
shot docs-commands
for _ in 1 2 3; do
    adb shell input keyevent BACK
    sleep 2
    [ -n "$(center 'text="Search for a function"')" ] || break
done
key KEYCODE_ALT_LEFT KEYCODE_Q
sleep 4
adb shell input text "grid"
sleep 1
expect 'text="Table"'
adb shell input keyevent ENTER
sleep 3
shot docs-toolbar-table-picker
tap_desc "Table Grid"
sleep 4
expect 'content-desc="Insert row below"'
shot docs-toolbar-table
tap_tool "Insert row below"
sleep 1
adb shell input text "Third"
wait_changed

# Its title gives it another name, and it's saved there
adb shell rm -f "$FILES_DIR/Report.docx"
tap_text "new.docx"
sleep 1
shot docs-rename
adb shell input text "Report"
adb shell input keyevent ENTER
sleep 2
expect 'text="Report.docx"'
shot docs-renamed
NAME=Report.docx
close_and_pull
file_contains 'Third'
[ "$(adb shell "ls $FILES_DIR/new.docx" 2> /dev/null)" = "" ] || fail "the old name is still there"
