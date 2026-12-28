# The app's documents in Android's file picker, for any other app: only once it's turned on
adb shell am force-stop $PACKAGE
adb shell appops set $PACKAGE MANAGE_EXTERNAL_STORAGE deny
adb shell pm grant $PACKAGE android.permission.POST_NOTIFICATIONS
adb shell "mkdir -p '$FILES_DIR/Androffice'"
adb push /src/document-templates/sample/sample.docx "/data/local/tmp/Shared plan.docx" > /dev/null 2>&1
APP_UID=$(adb shell stat -c %u "/data/data/$PACKAGE" | tr -d '\r')
adb shell "cp '/data/local/tmp/Shared plan.docx' $FILES_DIR/Androffice/ && chown -R $APP_UID:$APP_UID $FILES_DIR/Androffice && restorecon -R $FILES_DIR"

launch() {
    adb shell monkey -p $PACKAGE -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1
    sleep 8
    [ -n "$(center 'text="Skip"')" ] && tap_text "Skip" && sleep 2
}
picker_roots() {
    # (quoted for the phone's shell too: its own files match the type)
    adb shell "am start -a android.intent.action.OPEN_DOCUMENT -c android.intent.category.OPENABLE -t '*/*'" > /dev/null
    wait_for 'content-desc="Show roots"' 20
    tap_desc "Show roots"
    sleep 3
    shot "provider-roots-$1"
}

picker_roots off
screen | grep -q 'text="Androffice"' && fail "it's in the picker before it is turned on"
adb shell input keyevent BACK
adb shell input keyevent BACK
launch
tap_text "Settings"
wait_for 'text="My documents in other apps"' 20
tap_text "My documents in other apps"
sleep 2
shot provider-settings
picker_roots on
# (the recent files behind the list of places tell it too)
tap_last "Androffice"
sleep 4
shot provider-picker
expect 'text="Shared plan.docx"'

# As it was
adb shell input keyevent BACK
adb shell input keyevent BACK
adb shell pm default-state $PACKAGE/lib.home.provider.AndrofficeDocuments > /dev/null
adb shell "rm -rf '$FILES_DIR/Androffice'"
adb shell appops set $PACKAGE MANAGE_EXTERNAL_STORAGE default
crashed && fail "it crashed"
