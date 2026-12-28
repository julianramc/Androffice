# A certificate with a password comes from another app, and goes on without it: alone, or with an invoice
SHARED=/data/data/$PACKAGE/cache/pdf-share
adb shell am force-stop $PACKAGE
adb shell "rm -rf $SHARED /sdcard/Download/*.pdf"
for file in locked limited invoice; do adb push "/src/build/tests/ui/files/$file.pdf" /sdcard/Download/ > /dev/null; done
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/locked.pdf > /dev/null
adb logcat -c

# How many files were given to another app, and one of them
shared_count() { adb shell "ls $SHARED 2> /dev/null" | grep -c .; }
get_shared() { adb pull "$SHARED/$1" "$OUT/pdf-unlock-$2.pdf" > /dev/null 2>&1 || fail "$1 wasn't shared"; }
pages() { grep -a -o -E '/Type ?/Page\b' "$OUT/pdf-unlock-$1.pdf" | wc -l; }
is_open() { [ "$(grep -a -c '/Encrypt' "$OUT/pdf-unlock-$1.pdf")" -eq 0 ] || fail "$1 still has a password"; }
# Android's list of apps to give it to is in front
expect_apps() {
    for _ in 1 2 3 4 5; do
        adb shell dumpsys activity activities | grep -E "topResumedActivity|mResumedActivity" | grep -q -i "chooser\|resolver" && return
        sleep 1
    done
    fail "no apps to share it with"
}

# From the Files app, as from a mail or a chat: Share > the tool
adb shell am start -a android.intent.action.VIEW_DOWNLOADS > /dev/null
wait_for 'text="locked.pdf"' 30
adb shell input swipe $(center 'text="locked.pdf"') $(center 'text="locked.pdf"') 1200
sleep 2
tap_desc "Share"
sleep 4
shot pdf-unlock-apps
# The app's tools may be behind its name
if [ -z "$(center 'text="Remove a PDF')" ]; then
    adb shell input swipe 540 1900 540 700 400
    sleep 2
    [ -z "$(center 'text="Remove a PDF')" ] && tap_text "Androffice" && sleep 2
fi
shot pdf-unlock-tools
tap_node 'text="Remove a PDF'
wait_for 'text="Write the PDF' 40
expect 'text="locked.pdf"'
adb shell input text "zzz"
adb shell input keyevent ENTER
wait_for 'text="That password isn' 20
adb shell input keyevent KEYCODE_DEL KEYCODE_DEL KEYCODE_DEL
adb shell input text "abc"
shot pdf-unlock-password
adb shell input keyevent ENTER
wait_for 'text="Done: the copy has no password."' 20
shot pdf-unlock-done
tap_text "Share"
expect_apps
get_shared locked.pdf alone
is_open alone
[ "$(pages alone)" -eq 2 ] || fail "it has $(pages alone) pages"
adb shell input keyevent BACK
sleep 2

# With the invoice, in one PDF
tap_text "Put it together with others"
wait_for 'text="2 pages"' 20
tap_text "Add PDFs or photos"
wait_for 'text="invoice.pdf"' 20
tap_text "invoice.pdf"
wait_for 'text="1 page"' 20
shot pdf-unlock-together
tap_text "Create and share"
sleep 3
expect_apps
[ "$(shared_count)" -eq 1 ] || fail "$(shared_count) files were shared"
get_shared locked.pdf together
is_open together
[ "$(pages together)" -eq 3 ] || fail "it has $(pages together) pages"
adb shell am force-stop $PACKAGE

# One whose author doesn't let it be with others goes beside them, open too
adb shell am start -n $PACKAGE/lib.pdftools.ui.PdfToolsActivity > /dev/null
for file in invoice limited; do
    wait_for 'text="Add PDFs or photos"' 30
    tap_text "Add PDFs or photos"
    wait_for "text=\"$file.pdf\"" 20
    tap_text "$file.pdf"
    sleep 3
done
wait_for 'text="Password"' 20
tap_text "Password"
adb shell input text "abc"
tap_text "Open"
wait_for 'text="Its author doesn' 20
shot pdf-unlock-limited
tap_text "Create and share"
sleep 3
expect_apps
[ "$(shared_count)" -eq 2 ] || fail "$(shared_count) files were shared"
get_shared limited.pdf limited
get_shared invoice.pdf invoice
is_open invoice
adb shell am force-stop $PACKAGE

# From the PDF that is open: the password isn't asked for again
APP_UID=$(adb shell stat -c %u "/data/data/$PACKAGE" | tr -d '\r')
adb push /src/build/tests/ui/files/locked.pdf /data/local/tmp/ > /dev/null
adb shell "mkdir -p $FILES_DIR && cp /data/local/tmp/locked.pdf $FILES_DIR/ && chown -R $APP_UID:$APP_UID $FILES_DIR && restorecon -R $FILES_DIR"
adb shell am start -n "$PACKAGE/lib.editors.gbase.ui.activities.PdfActivity" -d "file://$FILES_DIR/locked.pdf" > /dev/null
wait_for 'text="Password required"' 60
adb shell input text "abc"
tap_text "Open"
wait_for 'content-desc="Page 1 of' 60
tap_desc "Share"
sleep 1
shot pdf-unlock-viewer
tap_text "Share it without the password"
wait_for 'text="Done: the copy has no password."' 20
expect 'text="locked.pdf"'
shot pdf-unlock-from-viewer
crashed && fail "it crashed"
adb shell am force-stop $PACKAGE
adb shell "rm -f /sdcard/Download/*.pdf $FILES_DIR/locked.pdf"
