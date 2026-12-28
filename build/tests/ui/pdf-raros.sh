# Pages with letters the installed fonts don't have: how long making them editable takes
adb shell pm grant $PACKAGE android.permission.POST_NOTIFICATIONS; adb shell ls -la /system/fonts | awk '{print $5, $NF}' | sort -rn | head -12; adb shell ls /system/fonts | wc -l
for n in signos invisibles privados emojis asia rtl raros; do
    pdf=raro-$n; echo "##### $pdf"
    adb logcat -c
    open_document /src/.github/pesado/$pdf.pdf || continue
    sleep 3; shot "$pdf-0"
    screen | grep -q 'content-desc="Edit"' && tap_desc "Edit" && sleep 1
    adb logcat -c; adb shell log -t MARCA tap
    tap_tool "Edit text"
    for s in $(seq 1 45); do adb logcat -d -s EditorViewer | grep -q "render page 1" && break; sleep 1; done
    sleep 2; shot "$pdf-1"
    adb logcat -d -v time | grep -E "MARCA|EditorViewer|EditorEngine|CrashLog|sdkjs|ANR|FATAL|libc |died" | cut -c1-240 | tail -25
    adb shell am force-stop $PACKAGE
done
