# What a page with too much in it does
adb shell pm grant $PACKAGE android.permission.POST_NOTIFICATIONS
for pdf in muchos-100000 muchos-letras-6000 muchos-letras-20000 muchos-letras-60000; do
    echo "##### $pdf"
    adb logcat -c
    open_document /src/.github/pesado/$pdf.pdf || continue
    sleep 5; shot "$pdf-0"; echo "pid $(adb shell pidof $PACKAGE)"
    screen | grep -q 'content-desc="Edit"' && tap_desc "Edit" && sleep 1
    tap_tool "Edit text"
    for s in 2 6 14 14 30; do sleep $s; n=$((${n:-0} + 1)); shot "$pdf-$n"; screen | grep -oE 'text="[^"]+"' | tr '\n' ' ' | cut -c1-400; echo; [ -n "$(center 'text="Open again"')" ] && break; done
    if [ -n "$(center 'text="Open again"')" ]; then
        tap_text "Open again"
        for s in 1 2 6 12; do sleep $s; shot "$pdf-again-$s"; echo "pid $(adb shell pidof $PACKAGE)"; screen | grep -oE 'text="[^"]+"' | tr '\n' ' ' | cut -c1-300; echo; done
    fi
    adb logcat -d -v time | grep -E "EditorViewer|EditorEngine|CrashLog|sdkjs|ANR|FATAL|ActivityTaskManager.*andro|Process.*died" | cut -c1-260 | tail -45
    adb shell am force-stop $PACKAGE
done
