# What spreadsheets do with their data on a phone: help for formulas, functions, formats by value,
# lists for cells and a pivot table
open_document /src/document-templates/new/en-US/new.xlsx || return
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
row() { for value in "$@"; do adb shell input text "$value"; adb shell input keyevent TAB; done; }
next_row() { for _ in 1 2 3; do adb shell input keyevent DPAD_LEFT; done; adb shell input keyevent DPAD_DOWN; }
row City Month Sales; next_row
row Cali Jan 30; next_row
row Bello Jan 10; next_row
row Cali Feb 25; next_row
row Bello Feb 40
sleep 2

# A formula: what its function takes, and the function's panel
adb shell input keyevent DPAD_DOWN
adb shell input keyevent DPAD_LEFT
adb shell "input text '=SUMIF('"
sleep 2
screen | grep -q 'text="SUMIF(' || fail "no help for the function"
shot cells-tools-help
adb shell input keyevent ESCAPE
adb shell input keyevent ESCAPE
sleep 1
tap_tool "Sum and more"
sleep 1
tap_text "Functions"
sleep 3
expect 'text="Search functions or what they do"'
shot cells-tools-functions
tap_text "Search functions or what they do"
adb shell "input text 'remainder'"
sleep 2
shot cells-tools-functions-found
tap_node "$(screen | grep -o 'text="MOD([^"]*"' | head -1)"
sleep 2
adb shell "input text '17,5'"
sleep 1
shot cells-tools-formula
adb shell input keyevent ENTER
sleep 2

# The numbers of sales: those above 20 in a color, and bars
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
adb shell input keyevent DPAD_RIGHT DPAD_RIGHT DPAD_DOWN
for _ in 1 2 3; do key KEYCODE_SHIFT_LEFT KEYCODE_DPAD_DOWN; done
sleep 1
tap_tool "Sort and filter"
sleep 1
shot cells-tools-menu
tap_text "Format by value"
sleep 3
shot cells-tools-rules
tap_desc "Highlight cells"
sleep 2
tap_text "Greater than"
sleep 2
tap_desc "Value"
adb shell input text 20
sleep 1
shot cells-tools-rule
tap_text "Add"
sleep 3
shot cells-tools-rules-one
screen | grep -q 'text="Greater than 20' || fail "the rule isn't in the list"
tap_desc "Close"
sleep 1

# A list for the cells of a column
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
adb shell input keyevent DPAD_RIGHT DPAD_RIGHT DPAD_RIGHT DPAD_DOWN
sleep 1
tap_tool "Sort and filter"
sleep 1
tap_text "List or limits for cells"
sleep 3
tap_text "List"
sleep 1
tap_desc "Values, one on each line"
adb shell "input text 'Paid,Pending'"
sleep 1
shot cells-tools-limits
tap_text "Apply"
sleep 2
shot cells-tools-arrow

# A pivot table of the table
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
sleep 1
tap_tool "Sort and filter"
sleep 1
tap_text "Pivot table"
sleep 3
shot cells-tools-pivot
tap_text "Create it on a new sheet"
sleep 4
shot cells-tools-pivot-made
expect 'text="Pivot 1"'
close_and_pull
listing=$(unzip -l "$OUT/$NAME")
echo "$listing" | grep -q "pivotTables/pivotTable1.xml" || fail "no pivot table was saved"
sheet=$(unzip -p "$OUT/$NAME" 'xl/worksheets/sheet*.xml')
# Core writes them the way Excel 2010 and later do (x14), which older ones pass over
echo "$sheet" | grep -q -E "<(x14:)?conditionalFormatting" || fail "no format by value was saved"
echo "$sheet" | grep -q -E "<(x14:)?dataValidation " || fail "no list was saved"
echo "$sheet" | grep -q "MOD(17,5)" || fail "the function wasn't saved"
