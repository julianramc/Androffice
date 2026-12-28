# How long making the text of heavy PDFs editable takes, and what is seen meanwhile
adb shell getprop ro.product.cpu.abi; adb shell pm grant $PACKAGE android.permission.POST_NOTIFICATIONS
for pdf in pesado-libre pesado-imagen pesado-trazos; do
    echo "##### $pdf"
    adb logcat -c
    open_document /src/.github/pesado/$pdf.pdf || continue
    shot "$pdf-0"
    screen | grep -q 'content-desc="Edit"' && tap_desc "Edit" && sleep 1
    tap_tool "Edit text"
    for s in 4 8 16 30; do sleep $s; shot "$pdf-$s"; done
    adb logcat -d -v time | grep -E "EditorViewer|CrashLog|sdkjs|ANR|FATAL|lowmemory|Editor" | cut -c1-260 | tail -45
    adb shell "top -b -n 1 -H | head -14" | cut -c1-150
    adb shell am force-stop $PACKAGE
done
