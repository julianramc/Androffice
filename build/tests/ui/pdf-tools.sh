# Making a PDF of a photo, a PDF and one with a password: their order, turns, pages and quality
adb shell am force-stop $PACKAGE
adb shell "rm -f /sdcard/Download/*.pdf /sdcard/Download/photo.jpg"
adb push /src/build/tests/ui/files/photo.jpg /src/build/tests/ui/files/locked.pdf /src/document-templates/sample/sample.pdf /sdcard/Download/ > /dev/null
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
# How far down the first node with the attribute is
top() { center "$1" | cut -d ' ' -f 2; }
# Taps the button in the part of the list that belongs to a file
tap_of() {
    from=$(top "text=\"$1\"")
    button=$2
    set -- $(screen | grep -F "text=\"$button\"" | grep -o 'bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' | tr -d 'bounds="[' | tr ']' ' ' |
        awk -F'[ ,]' -v from="$from" '($2+$4)/2 > from {print int(($1+$3)/2), int(($2+$4)/2); exit}')
    [ $# -eq 2 ] && adb shell input tap "$1" "$2" || fail "not on screen: $button of a file"
    sleep 1
}

add photo.jpg
expect 'text="Photo, on a page of its own"'
add locked.pdf
wait_for 'text="Enter the password"' 10
adb shell input keyevent BACK
sleep 1
expect 'text="It has a password"'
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
wait_for 'text="2 pages"' 20
screen | grep -q 'text="It has a password"' && fail "it's still locked"

# The PDF goes first, and the photo turns
tap_of locked.pdf "Move up"
[ "$(top 'text="locked.pdf"')" -lt "$(top 'text="photo.jpg"')" ] || fail "the order didn't change"
tap_of locked.pdf "See pages"
sleep 1
expect 'content-desc="Page 1, included"'
tap_desc "Page 1, included"
sleep 1
expect 'content-desc="Page 1, left out"'
tap_of locked.pdf "Hide pages"
expect 'text="2"'
tap_of photo.jpg "Turn"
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
    sleep 1
    shot "pdf-tools-quality"
    tap_text "$1"
    sleep 1
}
# How many times a pattern is in a PDF that was made
count() { grep -a -o -E "$2" "$OUT/pdf-tools-$1.pdf" | wc -l; }

create balanced
[ "$(count balanced '/Type ?/Page\b')" -eq 2 ] || fail "it has $(count balanced '/Type ?/Page\b') pages"
[ "$(count balanced '/Width 2338')" -eq 1 ] || fail "the photo isn't of the quality chosen: $(grep -a -o '/Width [0-9]*' "$OUT/pdf-tools-balanced.pdf")"
[ "$(count balanced '/Encrypt')" -eq 0 ] || fail "it needs a password"
quality "Light"
create light
[ "$(count light '/Width 1637')" -eq 1 ] || fail "the photo isn't light"
quality "Original"
create original
[ "$(count original '/Width 4000')" -eq 1 ] || fail "the photo isn't the original"
[ "$(count original 'Exif|Camera of a test')" -eq 0 ] || fail "the photo tells where it was taken"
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
adb shell "rm -f /sdcard/Download/*.pdf /sdcard/Download/photo.jpg"
