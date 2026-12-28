# The app's own screens, from its icon: a new document, the clouds and the settings
app_shown() { sleep 2; expect "$1"; shot "app-$2"; }

# What Android asks about: the files of the phone and the notifications
adb shell appops set $PACKAGE MANAGE_EXTERNAL_STORAGE allow
adb shell pm grant $PACKAGE android.permission.POST_NOTIFICATIONS
adb shell am force-stop $PACKAGE
adb logcat -c
adb shell monkey -p $PACKAGE -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1
sleep 10
# What it tells the first time
[ -n "$(center 'text="Skip"')" ] && tap_text "Skip"
app_shown 'text="Pin a folder"' home

# A new document, which is in the list and on the first screen once saved
tap_text "On Device"
sleep 3
tap_node 'id/app_floating_action_button"'
app_shown 'text="Text document"' add
tap_text "Text document"
app_shown 'text="Create"' name
# The first time the keyboard may still be on its way
for _ in 1 2 3; do
    adb shell input keycombination CTRL_LEFT A
    adb shell input text "Diary"
    sleep 2
    [ -n "$(center 'text="Diary"')" ] && break
done
adb logcat -c
tap_text "Create"
for _ in $(seq 1 40); do adb logcat -d -s EditorViewer | grep -q "render page" && break; sleep 2; done
sleep 3
expect 'text="Diary'
adb shell input tap 540 700
sleep 2
adb shell input text "Dear"
wait_changed
shot app-document
for _ in 1 2 3; do
    adb shell input keyevent BACK
    sleep 2
    [ -n "$(center 'text="Save changes?"')" ] && tap_text "Save" && sleep 3
    editor_shown || break
done
app_shown 'text="Diary' saved
saved=$(adb shell "find /sdcard/ -name 'Diary*.docx'" | tr -d '\r' | head -1)
NAME=diary.docx
adb pull "$saved" "$OUT/$NAME" > /dev/null 2>&1 || fail "the new document isn't in the phone's files"
file_has_text word/document.xml "Dear"
tap_text "Home"
app_shown 'text="Continue working"' home-document
expect 'text="Diary'

tap_text "Clouds"
app_shown 'text="Connect another cloud"' clouds
tap_text "Connect another cloud"
app_shown 'Nextcloud' cloud-list
adb shell input keyevent BACK
sleep 2

tap_text "Settings"
app_shown 'text="Passcode lock"' settings
for page in "Fonts" "Spelling dictionaries" "Appearance" "About"; do
    tap_text "$page"
    sleep 2
    shot "app-$(echo "$page" | tr ' ' '-')"
    screen | grep -q -F 'text="Passcode lock"' && fail "$page didn't open"
    adb shell input keyevent BACK
    sleep 2
    expect 'text="Passcode lock"'
done
adb shell rm -f "'$saved'"
