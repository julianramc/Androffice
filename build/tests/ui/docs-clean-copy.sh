# A copy of a reviewed document to share: without who wrote it, the comments nor the tracked changes.
# The document itself stays as it was. And one of a PDF, in the app's own tool
SHARED=/data/data/$PACKAGE/cache
adb shell "rm -rf $SHARED/editor-share $SHARED/pdf-share"

share_clean() {
    tap_desc "File"
    sleep 2
    for _ in 1 2 3; do
        [ -n "$(center 'text="Share a clean copy"')" ] && break
        adb shell input swipe 800 1600 800 700 400
        sleep 1
    done
    tap_text "Share a clean copy"
    wait_for 'text="Your document stays as it is' 30
}
# Android's list of apps to give it to, and back to the document
expect_apps() {
    apps=
    for _ in $(seq 1 15); do
        adb shell dumpsys activity activities | grep -E "topResumedActivity|mResumedActivity" | grep -q -i "chooser\|resolver" && apps=1 && break
        sleep 1
    done
    [ -n "$apps" ] || fail "no apps to share it with"
    adb shell input keyevent BACK
    sleep 2
}

open_document /src/build/tests/ui/files/reviewed.docx || return
share_clean
expect 'text="Author, company, dates and editing time (Ana Ruiz)"'
expect 'text="Comments (1)"'
expect 'text="Tracked changes, as accepted (2)"'
shot docs-clean-copy
tap_text "Share"
expect_apps
adb pull "$SHARED/editor-share/reviewed.docx" "$OUT/clean.docx" > /dev/null 2>&1 || fail "nothing was shared"
clean() { unzip -p "$OUT/clean.docx" "$1" 2> /dev/null; }
clean '*.xml' | grep -q -a "Ana Ruiz" && fail "it tells who wrote it"
clean '*.xml' | grep -q -a "Ask for a discount" && fail "the comment is still there"
clean word/document.xml | grep -q -E "<w:(ins|del|commentRangeStart) " && fail "the changes are still tracked"
clean word/document.xml | grep -q "Secret text" && fail "what was deleted is still there"
clean word/document.xml | sed 's/<[^>]*>//g' | grep -q "Signed by both. Agreed text." || fail "what was added is gone"
adb shell am force-stop $PACKAGE
# The shared copy can be opened
open_document "$OUT/clean.docx" || return
shot docs-clean-copy-opened

open_document /src/build/tests/ui/files/reviewed.pdf || return
share_clean
shot docs-clean-copy-pdf
tap_text "Share"
expect_apps
adb pull "$SHARED/pdf-share/reviewed.pdf" "$OUT/clean.pdf" > /dev/null 2>&1 || fail "no PDF was shared"
[ "$(head -c 5 "$OUT/clean.pdf" 2> /dev/null)" = "%PDF-" ] || fail "what was shared isn't a PDF"
grep -q -a "Ana Ruiz\|Ask for" "$OUT/clean.pdf" && fail "the PDF still tells who wrote it, or what"
adb shell am force-stop $PACKAGE
