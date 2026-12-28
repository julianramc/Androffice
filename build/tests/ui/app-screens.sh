# Explores the main screens (temporary)
texts() { screen | grep -o -E '(text|content-desc)="[^"]+"' | sort -u | tr '\n' ' ' | cut -c1-1500; echo; }
look() { sleep "${2:-4}"; echo "[$1]"; texts; shot "app-$1"; crashed && fail "crashed at $1"; }
adb logcat -c
adb shell monkey -p $PACKAGE -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1
look start 14
for _ in 1 2 3 4; do
    for button in "Skip" "SKIP" "Next" "Got it" "Agree" "Allow" "Continue"; do [ -n "$(center "text=\"$button\"")" ] && tap_text "$button" && sleep 3 && break; done
done
look home 3
for tab in Recent Clouds Settings "On Device"; do
    tap_node "\"$tab\""; look "tab-$(echo "$tab" | tr -d ' ')"
done
tap_node 'id/app_floating_action_button"'; look plus
tap_text "Document"; look new-name
[ -n "$(center 'text="Create"')" ] && tap_text "Create"
[ -n "$(center 'text="OK"')" ] && tap_text "OK"
look new-document 25
adb shell input tap 540 900; sleep 2; adb shell input text "Hello"; look typed 3
adb shell input keyevent BACK; sleep 2; adb shell input keyevent BACK; look back 5
[ -n "$(center 'text="Save"')" ] && tap_text "Save"; look saved 6
tap_node '"Recent"'; look recent-after
adb logcat -d | grep -E "FATAL|AndroidRuntime|ClassNotFound|NoSuchMethod|NoSuchField" | head -20
