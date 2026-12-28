# Reading a long document: the bars go and come back, the pill with the page goes to any of them,
# the colours of the pages change at once and selected text has its own actions
OPEN_WITH=$READ_ONLY
open_document /src/document-templates/sample/sample.docx || return
wide=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); w=${wide%x*}; h=${wide#*x}
top_of() { screen | grep -F "resource-id=\"$PACKAGE:$1\"" | grep -o 'bounds="\[[0-9]*,[0-9]*' | head -1 | cut -d , -f 2; }
height_of() { screen | grep -F "$1" | head -1 | grep -o 'bounds="\[[0-9,]*\]\[[0-9,]*\]' | tr -c '0-9\n' ' ' | awk '{print $4 - $2}'; }

before=$(height_of 'id/documentView"')
adb shell input swipe $((w / 2)) $((h * 3 / 4)) $((w / 2)) $((h / 3)) 300
adb shell input swipe $((w / 2)) $((h * 3 / 4)) $((w / 2)) $((h / 2)) 400
shot docs-reading-whole
sleep 1
after=$(height_of 'id/documentView"')
[ "$after" -gt "$before" ] || fail "the bars don't leave their room: $before before, $after after"
# A tap brings them back
adb shell input tap $((w / 2)) $((h / 2))
sleep 2
[ "$(height_of 'id/documentView"')" -eq "$before" ] || fail "the bars don't come back with a tap"
shot docs-reading-bars

# The pill with the page, while it scrolls: dragged down, it goes to the end
adb shell input swipe $((w / 2)) $((h / 2)) $((w / 2)) $((h * 3 / 5)) 200
shot docs-reading-pill

# The colours of the pages, as cards, change them with the panel open
tap_desc "File"
sleep 1
tap_text "Page colours"
sleep 2
expect 'content-desc="Sepia"'
tap_desc "Sepia"
sleep 1
expect 'content-desc="Sepia"'
shot docs-reading-sepia
tap_desc "Pure black (AMOLED)"
sleep 1
shot docs-reading-amoled
tap_desc "Original"
adb shell input keyevent BACK
sleep 1

# Selected text, with what one does with it: highlighting it, from the pill
open_document /src/document-templates/sample/sample.docx || return
# Its text is there for screen readers once one has asked for it
screen > /dev/null
sleep 2
set -- $(center 'text="Text Editors"')
[ $# -eq 2 ] || fail "not on screen: the heading"
adb shell input swipe "$1" "$2" "$1" "$2" 900
sleep 2
expect 'content-desc="Copy"'
shot docs-reading-selection
tap_desc "Highlight: Yellow"
wait_changed
shot docs-reading-highlight
close_and_pull
file_contains '<w:highlight w:val="yellow"'
