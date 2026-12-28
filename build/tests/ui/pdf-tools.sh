# Making a PDF of a photo, a PDF and one with a password: their order, turns, pages and quality
adb shell am force-stop $PACKAGE
fill_downloads /src/build/tests/ui/files/photo.jpg /src/build/tests/ui/files/locked.pdf /src/document-templates/sample/sample.pdf
adb logcat -c
adb shell am start -n $PACKAGE/lib.pdftools.ui.PdfToolsActivity > /dev/null
wait_for 'text="Add PDFs or photos"' 30

# Adds a file of the Downloads folder
add() {
    tap_text "Add PDFs or photos"
    pick_file "$1"
    # The list again, or the password's dialog over it
    wait_for 'text="(Add PDFs or photos|Enter the password)"' 60
}
add photo.jpg
expect 'text="Photo, on a page of its own"'
add locked.pdf
wait_for 'text="Enter the password"' 10
adb shell input keyevent BACK
sleep 1
expect 'text="locked.pdf: It has a password"'
tap_text "Enter the password"
sleep 1
tap_text "Password"
adb shell input text "zzz"
tap_text "Open"
wait_for 'text="That password isn' 20
shot pdf-tools-password
adb shell input keyevent KEYCODE_DEL KEYCODE_DEL KEYCODE_DEL
adb shell input text "abc"
tap_text "Open"
wait_for 'content-desc="Page 2 of locked.pdf"' 20
screen | grep -q 'It has a password"' && fail "it's still locked"

# Every page is on the table: the photo and the two of the PDF
expect 'content-desc="Page 1 of photo.jpg"'
expect 'content-desc="Page 2 of locked.pdf"'
# Presses the page and takes it to the place of another one, a little beyond its middle
drag_page() {
    set -- $(center "content-desc=\"$1") $(center "content-desc=\"$2")
    [ $# -eq 4 ] || { fail "not on screen: a page to drag"; return; }
    adb shell "input motionevent DOWN $1 $2; sleep 1; for i in 1 2 3 4 5 6; do input motionevent MOVE \$(($1 + ($3 - $1) * i / 6)) \$(($2 + ($4 - $2) * i / 6)); done; sleep 1; input motionevent UP $3 $4"
    sleep 2
}
across() { center "content-desc=\"$1" | cut -d ' ' -f 1; }
drag_page "Page 1 of photo.jpg" "Page 2 of locked.pdf"
shot pdf-tools-dragged
[ "$(across "Page 1 of locked.pdf")" -lt "$(across "Page 1 of photo.jpg")" ] || fail "the photo wasn't moved after the PDF's pages"
tap_text "Undo"
[ "$(across "Page 1 of photo.jpg")" -lt "$(across "Page 1 of locked.pdf")" ] || fail "undoing doesn't bring the photo back"
drag_page "Page 1 of photo.jpg" "Page 2 of locked.pdf"

# The first page goes, the photo turns, and there's a blank page at the end
tap_desc "Page 1 of locked.pdf"
wait_for 'text="1 page chosen"' 10
shot pdf-tools-chosen
tap_text "Take out"
sleep 1
screen | grep -q 'content-desc="Page 1 of locked.pdf"' && fail "the page is still there"
tap_desc "Page 1 of photo.jpg"
tap_text "Turn"
tap_text "Blank page"
sleep 1
expect 'content-desc="Blank page"'
shot pdf-tools-list

# Saves it in the Downloads folder, and takes it from there
create() {
    tap_text "Create PDF"
    sleep 4
    shot "pdf-tools-saving-$1"
    [ -n "$(center 'text="SAVE"')" ] && tap_text "SAVE" || tap_text "Save"
    wait_for 'text="The PDF was saved: ' 60
    adb pull "$(adb shell "ls -t /sdcard/Download/New*.pdf | head -1" | tr -d '\r')" "$OUT/pdf-tools-$1.pdf" > /dev/null || fail "no PDF was saved"
    shot "pdf-tools-saved-$1"
}
quality() {
    tap_node "text=\"Quality: "
    # What it takes with each is tried while the menu is open
    wait_for 'text="[0-9.,]+.[kMG]?B(, [0-9]+% less)?"' 60
    screen | grep -q "Working out its size" && sleep 10
    shot "pdf-tools-quality-$1"
    tap_text "$1"
    sleep 1
}
# How many times a pattern is in a PDF that was made
count() { grep -a -o -E "$2" "$OUT/pdf-tools-$1.pdf" | wc -l; }

create balanced
[ "$(count balanced '/Type ?/Page\b')" -eq 3 ] || fail "it has $(count balanced '/Type ?/Page\b') pages"
[ "$(count balanced '/Width 2338')" -eq 1 ] || fail "the photo isn't of the quality chosen: $(grep -a -o '/Width [0-9]*' "$OUT/pdf-tools-balanced.pdf")"
[ "$(count balanced '/Encrypt')" -eq 0 ] || fail "it needs a password"
quality "Light"
create light
[ "$(count light '/Width 1637')" -eq 1 ] || fail "the photo isn't light"
quality "Original"
create original
[ "$(count original '/Width 4000')" -eq 1 ] || fail "the photo isn't the original"
[ "$(count original 'Exif|Camera of a test')" -eq 0 ] || fail "the photo tells where it was taken"
# With a password, which it needs to open
tap_text "Add a password"
sleep 1
tap_text "Password"
adb shell input text "s3cret"
tap_text "The password again"
adb shell input text "s3cret"
shot pdf-tools-protect
tap_text "Use it"
sleep 1
expect 'text="With a password"'
create protected
[ "$(count protected '/Encrypt')" -ge 1 ] || fail "it has no password"
[ "$(count protected '/AESV3')" -ge 1 ] || fail "it isn't AES-256: $(grep -a -o '/CFM[ /A-Za-z0-9]*' "$OUT/pdf-tools-protected.pdf")"
tap_text "With a password"
sleep 1
tap_text "Remove password"
create open
[ "$(count open '/Encrypt')" -eq 0 ] || fail "it still has a password"
# Split in two at the photo, which is still chosen: each has its band
tap_text "Split here"
sleep 1
expect 'text="Create 2 PDFs"'
expect 'content-desc="Page 1 of photo.jpg. PDF 2"'
shot pdf-tools-split
tap_text "Undo"
ls -l "$OUT"/pdf-tools-*.pdf
tap_text "Open"
sleep 8
shot pdf-tools-opened
editor_shown || fail "the PDF wasn't opened"
adb shell "ls /data/data/$PACKAGE/cache/pdf-tools 2> /dev/null" | grep -q . && fail "copies of the files stay"
adb shell am force-stop $PACKAGE

# One without pictures is the same with any quality
adb shell am start -n $PACKAGE/lib.pdftools.ui.PdfToolsActivity > /dev/null
wait_for 'text="Add PDFs or photos"' 30
add sample.pdf
wait_for 'text="[0-9]+ pages?"' 20
shot pdf-tools-sample
quality "Original"
create sample-original
quality "Light"
create sample-light
[ "$(stat -c %s "$OUT/pdf-tools-sample-light.pdf")" -le "$(stat -c %s "$OUT/pdf-tools-sample-original.pdf")" ] || fail "the light one is larger"
tap_text "Open"
sleep 8
shot pdf-tools-sample-light
adb shell am force-stop $PACKAGE
fill_downloads
