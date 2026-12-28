# The phone's processor: the arm64 libraries of the APK, translated by the emulator's image
adb shell "getprop ro.product.cpu.abilist; getprop ro.dalvik.vm.native.bridge; ls /system/lib64/*translation* 2>/dev/null"
ARM=$(find /src/build/out -name "*arm64*.apk" | head -1); echo "$ARM"; adb uninstall $PACKAGE; unzip -l "$ARM" | grep "\.so$" | awk '{print $4}' | cut -d/ -f2 | sort | uniq -c
adb install --abi arm64-v8a "$ARM" || { fail "it can't be installed"; return; }
adb shell dumpsys package $PACKAGE | grep -i "abi"
adb shell pm grant $PACKAGE android.permission.POST_NOTIFICATIONS
for pdf in subset pesado-libre pesado-imagen raro-signos; do
    echo "##### $pdf"; f=/src/.github/pesado/$pdf.pdf; [ $pdf = subset ] && f=/src/editors-engine/tests/documents/subset-fonts.pdf
    adb logcat -c
    open_document $f || { shot "arm-$pdf-fail"; adb logcat -d -v time | grep -E "EditorViewer|EditorEngine|FATAL|DEBUG  |ndk_trans" | cut -c1-200 | tail -30; }
    for s in $(seq 1 120); do adb logcat -d -s EditorViewer | grep -q "render page 1" && break; sleep 2; done
    sleep 3; shot "arm-$pdf-0"
    adb logcat -d -v time | grep -E "EditorViewer|EditorEngine|FATAL|DEBUG  " | cut -c1-200 | tail -12
    screen | grep -q 'content-desc="Edit"' && tap_desc "Edit" && sleep 1
    adb logcat -c
    tap_tool "Edit text"; adb shell log -t MARCA tap
    for s in $(seq 1 60); do adb logcat -d -s EditorViewer | grep -q "render page 1" && break; sleep 2; [ $((s % 15)) = 0 ] && shot "arm-$pdf-t$s"; done
    sleep 2; shot "arm-$pdf-1"
    adb logcat -d -v time | grep -E "MARCA|EditorViewer|EditorEngine|CrashLog|ANR|FATAL|DEBUG  |died|lowmemory" | cut -c1-240 | tail -25
    adb shell "top -b -n 1 -H | head -12" | cut -c1-140
    adb shell am force-stop $PACKAGE
done
