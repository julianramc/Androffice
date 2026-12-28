# The vault: a document goes in, is edited there and nothing of it stays outside. Its screens can't be
# captured, so what there is on them is read, not seen
VAULT=$FILES_DIR/vault
OPEN=/data/data/$PACKAGE/cache/vault-open
adb shell am force-stop $PACKAGE
adb shell "rm -rf $VAULT $OPEN $FILES_DIR/covers $FILES_DIR/vault-fingerprint"
adb shell pm grant $PACKAGE android.permission.POST_NOTIFICATIONS
# Among the phone's files, as people's documents are
OUTSIDE=/sdcard/Documents/Contract.docx
adb shell appops set $PACKAGE MANAGE_EXTERNAL_STORAGE allow
adb shell mkdir -p /sdcard/Documents
adb push /src/document-templates/new/en-US/new.docx "$OUTSIDE" > /dev/null 2>&1
# adb is root here, and the phone's own files aren't root's
adb shell "chown media_rw:media_rw /data/media/0/Documents /data/media/0/Documents/Contract.docx; chmod 770 /data/media/0/Documents; chmod 660 /data/media/0/Documents/Contract.docx; ls -la /data/media/0/Documents"
adb logcat -c

vault() { adb shell am start -n $PACKAGE/lib.home.vault.VaultActivity "$@" > /dev/null; }
password() {
    tap_text "$1"
    sleep 1
    adb shell input text "$2"
    sleep 1
}

vault -d "file:///storage/emulated/0/Documents/Contract.docx"
wait_for 'text="Create the vault"' 30
password "New password" "Clave2027"
password "The same again" "Clave2027"
adb shell input keyevent BACK
sleep 1
tap_text "Create the vault"
wait_for 'text="Contract.docx"' 30
expect 'text="The document is still where it was too. Delete it there?"'
U=$(adb shell stat -c %u /data/data/$PACKAGE | tr -d '\r'); P=/storage/emulated/0/Documents
adb shell appops get $PACKAGE MANAGE_EXTERNAL_STORAGE
adb shell "su $U sh -c 'id; ls -la $P; test -r $P/Contract.docx && echo reads; test -w $P/Contract.docx && echo writes; test -w $P && echo writes-folder; echo >> $P/x.txt && echo makes; rm $P/x.txt && echo deletes; cat $P/Contract.docx | wc -c'"
adb logcat -d | grep -i -E "vault|MediaProvider|$PACKAGE" | tail -30 | cut -c1-240
tap_text "Delete"
sleep 3
adb shell ls "$OUTSIDE" 2> /dev/null | grep -q Contract && fail "the document is still outside"
adb shell "ls $VAULT" | grep -q -i contract && fail "its name can be read"

# It's opened, written and comes back sealed
adb logcat -c
tap_text "Contract.docx"
for _ in $(seq 1 60); do adb logcat -d -s EditorViewer | grep -q "render page" && break; sleep 2; done
sleep 3
adb shell dumpsys window windows | grep -q "SECURE" || fail "the document can be captured"
tap_desc "Edit"
sleep 3
adb shell input tap 540 900
sleep 2
adb shell input text "Privateword"
sleep 2
for _ in 1 2 3; do
    adb shell input keyevent BACK
    sleep 2
    [ -n "$(center 'text="Save changes?"')" ] && tap_text "Save" && sleep 4
    editor_shown || break
done
wait_for 'text="Contract.docx"' 20
sleep 2
left=$(adb shell "find $OPEN -type f 2> /dev/null" | tr -d '\r')
[ -z "$left" ] || fail "it stays outside: $left"
[ -z "$(adb shell "ls $FILES_DIR/covers 2> /dev/null" | tr -d '\r')" ] || fail "there is a picture of it"

# Closed, only its password opens it, and what was written is there
tap_desc "Close the vault"
wait_for 'text="Open"' 10
screen | grep -q "Contract" && fail "the closed vault tells what it has"
password "Password" "clave2027"
adb shell input keyevent BACK
tap_text "Open"
wait_for "text=\"That isn't the password\"" 20
adb shell am force-stop $PACKAGE
vault
wait_for 'text="Open"' 20
password "Password" "Clave2027"
adb shell input keyevent BACK
tap_text "Open"
wait_for 'text="Contract.docx"' 30
adb logcat -c
tap_text "Contract.docx"
for _ in $(seq 1 60); do adb logcat -d -s EditorViewer | grep -q "render page" && break; sleep 2; done
sleep 3
NAME=vault-contract.docx
adb exec-out "cat $OPEN/open-*/Contract.docx" > "$OUT/$NAME" 2> /dev/null || fail "it isn't open"
file_has_text word/document.xml "Privateword"

adb shell am force-stop $PACKAGE
adb shell "rm -rf $VAULT $OPEN"
crashed && fail "it crashed"
