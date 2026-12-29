#!/bin/bash
# "Edit text" on a PDF's page that takes the engine too long: the app says what it does, offers a
# way out, and opens the document again in a new process, as it was
WORDS=${WORDS:-150000}
PDF="$OUT/many-words.pdf"
# So many words over each other on a page: finding its lines takes minutes
awk -v n="$WORDS" 'BEGIN {
    srand(4)
    text = "BT /F1 7 Tf\n"
    for (i = 0; i < n; i++) {
        line = line sprintf("1 0 0 1 %.1f %.1f Tm (words) Tj\n", 30 + rand() * 540, 30 + rand() * 720)
        if (i % 500 == 499 || i == n - 1) { text = text line; line = "" }
    }
    text = text "ET\n"
    object[1] = "<</Type/Catalog/Pages 2 0 R>>"
    object[2] = "<</Type/Pages/Kids[3 0 R]/Count 1>>"
    object[3] = "<</Type/Page/Parent 2 0 R/MediaBox[0 0 612 792]/Resources<</Font<</F1 5 0 R>>>>/Contents 4 0 R>>"
    object[4] = "<</Length " length(text) ">>stream\n" text "endstream"
    object[5] = "<</Type/Font/Subtype/Type1/BaseFont/Helvetica/Encoding/WinAnsiEncoding>>"
    file = "%PDF-1.5\n"
    for (i = 1; i <= 5; i++) { at[i] = length(file); file = file i " 0 obj\n" object[i] "\nendobj\n" }
    xref = length(file)
    file = file "xref\n0 6\n0000000000 65535 f \n"
    for (i = 1; i <= 5; i++) file = file sprintf("%010d 00000 n \n", at[i])
    printf "%s", file "trailer\n<</Size 6/Root 1 0 R>>\nstartxref\n" xref "\n%%EOF\n"
}' > "$PDF"

open_document "$PDF" || return
FIRST=$(adb shell pidof $PACKAGE | tr -d '\r')
screen | grep -q 'content-desc="Edit"' && tap_desc "Edit" && sleep 1
tap_tool "Edit text"
sleep 2
expect 'text="Preparing the text of the page…"'
shot pdf-wait-preparing
# Going on waiting asks again; the engine is at it still
for _ in $(seq 1 30); do [ -n "$(center 'text="Open again"')" ] && break; sleep 2; done
shot pdf-wait-asks
expect 'text="This is taking long"'
tap_text "Open again"

for _ in $(seq 1 60); do
    NOW=$(adb shell pidof $PACKAGE | tr -d '\r')
    [ -n "$NOW" ] && [ "$NOW" != "$FIRST" ] && adb logcat -d --pid="$NOW" -s EditorViewer | grep -q "render page" && break
    sleep 2
done
[ -n "$NOW" ] && [ "$NOW" != "$FIRST" ] || fail "it wasn't opened in a new process"
sleep 3
shot pdf-wait-again
expect 'content-desc="Close"'
adb exec-out "cat $FILES_DIR/$NAME" > "$OUT/now.pdf"
cmp -s "$OUT/now.pdf" "$PDF" || fail "the file changed"
# What happened is kept to be sent, which the app asks at its next start: not in the tests that come after
adb shell "ls $FILES_DIR/crash-reports 2> /dev/null" | grep -q "problem-" || fail "there is no report of it"
adb shell am force-stop $PACKAGE
adb shell "rm -rf $FILES_DIR/crash-reports"
