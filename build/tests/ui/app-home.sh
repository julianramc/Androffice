# The first screen: a folder pinned with Android's picker, whose documents are opened and saved in
# their place, and the documents to go on with, with their first page and where they were left
FOLDER=AndrofficeTest
adb shell appops set $PACKAGE MANAGE_EXTERNAL_STORAGE allow
adb shell pm grant $PACKAGE android.permission.POST_NOTIFICATIONS
adb shell am force-stop $PACKAGE
adb shell "rm -rf $FILES_DIR/covers /sdcard/Documents/$FOLDER; rm -f /data/data/$PACKAGE/shared_prefs/pinned_folders.xml"
cp /src/document-templates/sample/sample.docx "$OUT/Long report.docx"
cp /src/document-templates/sample/sample.xlsx "$OUT/Sales.xlsx"
push_shared "$OUT/Long report.docx" Documents/$FOLDER
push_shared "$OUT/Sales.xlsx" Documents/$FOLDER/Accounts
SHARED="/sdcard/Documents/$FOLDER/Long report.docx"

launch() {
    adb shell monkey -p $PACKAGE -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1
    sleep 8
    [ -n "$(center 'text="Skip"')" ] && tap_text "Skip" && sleep 2
}
wait_drawn() { for _ in $(seq 1 60); do adb logcat -d -s EditorViewer | grep -q "render page" && break; sleep 2; done; sleep 2; }

adb logcat -c
launch
expect 'text="Pin a folder"'
shot home-new
tap_text "Pin a folder"
sleep 4
# Android's picker opens where it was left, or the first time in the phone's own storage: to the folder from there
wait_for "text=\"($FOLDER|Documents)\"|content-desc=\"Show roots\"" 20
[ -n "$(center "text=\"$FOLDER\"")" ] || {
    shot home-roots
    [ -n "$(center 'text="Documents"')" ] || {
        tap_desc "Show roots"
        sleep 3
        adb shell input tap $(screen | grep -E 'text="(sdk_|Android SDK|AOSP|Pixel)[^"]*"' | tail -1 | center_of)
        sleep 3
    }
    tap_text "Documents"
    sleep 3
}
tap_text "$FOLDER"
sleep 3
shot home-picker
tap_node "$(screen | grep -o -i 'text="use this folder"' | head -1)"
sleep 2
tap_node "$(screen | grep -o -i 'text="allow"' | head -1)"
sleep 4
expect "text=\"$FOLDER\""
shot home-pinned

# Its folders and documents; one is opened and read on
tap_text "$FOLDER"
sleep 4
expect 'text="Accounts"'
expect 'text="Long report.docx"'
shot home-folder
tap_text "Long report.docx"
wait_drawn
for _ in 1 2 3; do adb shell input swipe 540 1700 540 500 250; sleep 1; done
sleep 2
page=$(screen | grep -o 'content-desc="Page [0-9]* of [0-9]*' | head -1 | tr -dc '0-9 ' | awk '{print $1}')
[ "${page:-1}" -gt 1 ] || fail "the document wasn't read on (page $page)"
shot home-reading
adb shell input keyevent BACK
sleep 4
# The folder shows its cover
sleep 2
shot home-folder-cover
adb shell input keyevent BACK
sleep 3
expect 'text="Continue working"'
expect 'text="Long report"'
# A phone reads documents without pages: how much was read
wait_for 'text="[0-9]+% read"' 10
shot home-continue
[ "$(adb shell "ls $FILES_DIR/covers" | tr -d '\r' | grep -c webp)" = 1 ] || fail "there is no cover"

# What is in the folder is renamed, made and deleted where it is. The document goes on with its new name
tap_text "$FOLDER"
sleep 4
hold() { adb shell input swipe $(center "text=\"$1\"") $(center "text=\"$1\"") 1200; sleep 2; }
hold "Long report.docx"
shot home-folder-menu
tap_text "Rename"
sleep 2
key KEYCODE_CTRL_LEFT KEYCODE_A
type_text "Final%sreport"
sleep 1
tap_last "Rename"
wait_for 'text="Final report.docx"' 20
adb shell "ls '/sdcard/Documents/$FOLDER'" | grep -q "Final report.docx" || fail "the file has its old name"
tap_desc "New folder"
sleep 2
type_text "Bills"
sleep 1
tap_last "New folder"
wait_for 'text="Bills"' 20
hold "Bills"
tap_text "Delete"
sleep 1
shot home-folder-delete
tap_text "Delete"
sleep 4
adb shell "ls '/sdcard/Documents/$FOLDER'" | grep -q "Bills" && fail "the folder wasn't deleted"
SHARED="/sdcard/Documents/$FOLDER/Final report.docx"
# As a list, and with a color
tap_desc "Show as a list"
sleep 2
expect 'text="Final report.docx"'
hold "Final report.docx"
tap_desc "Green"
sleep 2
expect 'content-desc="Green"'
shot home-folder-list
tap_desc "Show as covers"
sleep 1
adb shell input keyevent BACK
sleep 3
wait_for 'text="[0-9]+% read"' 10
# The color is on the first screen too, where it is changed and only its documents are shown
expect 'content-desc="Green"'
hold "Final report"
shot home-document-menu
tap_desc "Red"
sleep 2
tap_desc "Red"
sleep 2
shot home-label
expect 'text="Final report"'
expect 'content-desc="All colors"'
screen | grep -q 'content-desc="Green"' && fail "the document has two colors"
tap_desc "All colors"
sleep 1

# From there it goes on at the page it was left at, and is saved in its place
adb logcat -c
tap_text "Final report"
wait_drawn
sleep 2
shot home-again
again=$(screen | grep -o 'content-desc="Page [0-9]* of [0-9]*' | head -1 | tr -dc '0-9 ' | awk '{print $1}')
[ "$again" = "$page" ] || fail "it was left at page $page and goes on at page ${again:-(none)}"
tap_desc "Edit"
sleep 3
adb shell input tap 540 900
sleep 2
adb shell input text "Pinned"
sleep 2
for _ in 1 2 3; do
    adb shell input keyevent BACK
    sleep 2
    [ -n "$(center 'text="Save changes?"')" ] && tap_text "Save" && sleep 4
    editor_shown || break
done
NAME="saved.docx"
adb pull "$SHARED" "$OUT/$NAME" > /dev/null 2>&1
file_has_text word/document.xml "Pinned"

# A new document in the folder, which the colors moved under the bar at the bottom
adb shell input swipe 540 1500 540 900 400
sleep 2
tap_text "$FOLDER"
sleep 3
tap_desc "New document here"
sleep 1
tap_text "Spreadsheet"
sleep 12
editor_shown || fail "the new document isn't open"
shot home-new-document
adb shell input keyevent BACK
sleep 3
adb shell ls "/sdcard/Documents/$FOLDER/" | tr -d '\r' | grep -q "Spreadsheet.xlsx" || fail "the new document isn't in the folder"

# Unpinned, the folder stays
tap_desc "Unpin"
sleep 1
adb shell input keyevent BACK
sleep 3
screen | grep -q "text=\"$FOLDER\"" && fail "the folder is still pinned"
adb shell ls "/sdcard/Documents/$FOLDER/" | grep -q "Final report" || fail "the folder's documents are gone"
adb shell rm -rf "/sdcard/Documents/$FOLDER"
