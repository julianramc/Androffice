# Documents made from the app's templates, and from one of the person's own
adb shell appops set $PACKAGE MANAGE_EXTERNAL_STORAGE allow
adb shell pm grant $PACKAGE android.permission.POST_NOTIFICATIONS
adb shell am force-stop $PACKAGE
adb shell "rm -rf /sdcard/Androffice/Monthly* /sdcard/Androffice/Electrical* /sdcard/Androffice/Project* /sdcard/Androffice/Budget* /data/data/$PACKAGE/files/own_templates"

launch() {
    adb shell monkey -p $PACKAGE -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1
    sleep 8
    [ -n "$(center 'text="Skip"')" ] && tap_text "Skip" && sleep 2
}
wait_drawn() { for _ in $(seq 1 60); do adb logcat -d -s EditorViewer | grep -q "render page" && break; sleep 2; done; sleep 3; }
gallery() {
    adb shell am force-stop $PACKAGE
    adb logcat -c
    launch
    for _ in 1 2 3; do
        [ -n "$(center 'text="See all"')" ] && break
        adb shell input swipe 540 1600 540 1000 400
        sleep 1
    done
}

gallery
shot templates-home
tap_text "See all"
sleep 3
shot templates-gallery
tap_text "Spreadsheets"
sleep 2
expect 'text="Electrical loads"'
shot templates-sheets
tap_text "Electrical loads"
wait_drawn
# It's written at once, and its formulas have their results
expect 'content-desc="Bold"'
shot templates-loads
adb shell input keyevent BACK
sleep 3
adb shell ls /sdcard/Androffice | grep -q "Electrical loads.xlsx" || fail "the document isn't in the app's folder"

gallery
tap_text "See all"
sleep 2
tap_text "Spreadsheets"
sleep 1
tap_text "Monthly budget"
wait_drawn
shot templates-budget
tap_desc "File"
sleep 1
tap_text "Save as a template"
sleep 1
adb shell input text "Mybudget"
sleep 1
tap_text "Save"
sleep 6
adb shell input keyevent BACK
sleep 3

gallery
tap_text "See all"
sleep 2
expect 'text="Mybudget"'
shot templates-mine
tap_text "Presentations"
sleep 1
tap_text "Project pitch"
wait_drawn
shot templates-pitch
adb shell input keyevent BACK
sleep 3
gallery
tap_text "See all"
sleep 2
tap_text "Documents"
sleep 1
# Below the others
for _ in 1 2 3; do
    [ -n "$(center 'text="Technical visit"')" ] && break
    adb shell input swipe 540 1700 540 900 600
    sleep 1
done
tap_text "Technical visit"
wait_drawn
shot templates-visit
