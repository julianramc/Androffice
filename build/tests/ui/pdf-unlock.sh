# A certificate with a password comes from another app, and goes on without it: alone, or with an invoice
SHARED=/data/data/$PACKAGE/cache/pdf-share
adb shell am force-stop $PACKAGE
adb shell "rm -rf $SHARED"
fill_downloads /src/build/tests/ui/files/locked.pdf /src/build/tests/ui/files/limited.pdf /src/build/tests/ui/files/invoice.pdf
adb logcat -c

# How many files were given to another app, and one of them
shared_count() { adb shell "ls $SHARED 2> /dev/null" | grep -c .; }
get_shared() { adb pull "$SHARED/$1" "$OUT/pdf-unlock-$2.pdf" > /dev/null 2>&1 || fail "$1 wasn't shared"; }
pages() { grep -a -o -E '/Type ?/Page\b' "$OUT/pdf-unlock-$1.pdf" | wc -l; }
is_open() { [ "$(grep -a -c '/Encrypt' "$OUT/pdf-unlock-$1.pdf")" -eq 0 ] || fail "$1 still has a password"; }
# Android's list of apps to give it to is in front
apps_shown() {
    for _ in $(seq 1 10); do
        adb shell dumpsys activity activities | grep -E "topResumedActivity|mResumedActivity" | grep -q -i "chooser\|resolver" && sleep 2 && return
        sleep 1
    done
    return 1
}
expect_apps() { apps_shown || fail "no apps to share it with"; }

# From the Files app, as from a mail or a chat: holds down the first file, taps the others, Share > the tool
share_to() {
    tool=$1
    adb shell input keyevent HOME
    # Android doesn't always bring it to the front the second time
    for _ in 1 2 3 4; do
        adb shell am start -a android.intent.action.VIEW_DOWNLOADS > /dev/null
        sleep 4
        [ -n "$(center "text=\"$2\"")" ] && break
    done
    wait_for "text=\"$2\"" 30
    adb shell input swipe $(center "text=\"$2\"") $(center "text=\"$2\"") 1200
    sleep 3
    shift 2
    chosen=1
    for file in "$@"; do
        chosen=$((chosen + 1))
        for _ in 1 2 3; do
            tap_text "$file"
            sleep 1
            [ -n "$(center "text=\"$chosen selected\"")" ] && break
        done
    done
    shot pdf-unlock-chosen
    for _ in 1 2 3; do tap_desc "Share"; apps_shown && break; done
    shot pdf-unlock-apps
    # The first ones may not have it: then the whole list, where an app's own are behind its name
    for more in list app; do
        [ -n "$(center "text=\"$tool")" ] && break
        case $more in
            list) adb shell input swipe 540 1900 540 500 400 ;;
            app) adb shell input tap $(screen | grep -F 'text="Androffice"' | tail -1 | center_of) ;;
        esac
        sleep 3
        shot "pdf-unlock-$more"
        screen | grep -o 'text="[^"]*"' | sort -u | tr '\n' ' '
    done
    tap_node "text=\"$tool"
}
share_to "Remove password" locked.pdf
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
shot pdf-unlock-chooser
get_shared locked.pdf alone
is_open alone
[ "$(pages alone)" -eq 2 ] || fail "it has $(pages alone) pages"
adb shell input keyevent BACK
sleep 2

# With the invoice, in one PDF
tap_text "Put it together with others"
wait_for 'text="2 pages"' 20
tap_text "Add PDFs or photos"
pick_file invoice.pdf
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

# Both files from the other app at once
share_to "Join PDFs" locked.pdf invoice.pdf
wait_for 'text="Enter the password"' 40
tap_text "Password"
adb shell input text "abc"
tap_text "Open"
wait_for 'text="2 pages"' 20
expect 'text="invoice.pdf"'
expect 'text="1 page"'
shot pdf-unlock-both
adb shell am force-stop $PACKAGE

# One whose author doesn't let it be with others goes beside them, open too
adb shell am start -n $PACKAGE/lib.pdftools.ui.PdfToolsActivity > /dev/null
for file in invoice limited; do
    wait_for 'text="Add PDFs or photos"' 30
    tap_text "Add PDFs or photos"
    pick_file "$file.pdf"
    sleep 3
done
wait_for 'text="Password"' 20
tap_text "Password"
adb shell input text "abc"
tap_text "Open"
wait_for 'text="limited.pdf: Its author doesn' 20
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
adb shell rm -f "$FILES_DIR/locked.pdf"
fill_downloads
