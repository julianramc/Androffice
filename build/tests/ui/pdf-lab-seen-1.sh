#!/bin/bash
# What one sees after "Edit text" on real PDFs: a picture every so often
LAB_PDFS="minimal-signed-twice-both-created extensions-direct"
X=/src/build/work/corpus/x
for pdf in $LAB_PDFS; do
    file=$(find $X -name "$pdf.pdf" | head -1)
    n=lab-$pdf
    echo "== $pdf"
    open_document "$file" || continue
    screen | grep -q 'content-desc="Edit"' && tap_desc "Edit" && sleep 1
    set -- $(center 'content-desc="Edit text"')
    adb logcat -c
    adb shell "input tap $1 $2; for i in 1 2 3 4 5 6 7 8 9; do screencap -p /data/local/tmp/s\$i.png; sleep 0.3; done"
    for i in 1 2 3 5 7 9; do adb pull /data/local/tmp/s$i.png "$OUT/$n-$i.png" > /dev/null 2>&1; done
    sleep 3
    adb logcat -d -s EditorViewer | grep -vE "render page" | cut -c1-200 | tail -8
    screen | grep -F 'content-desc="Undo"' | grep -o 'enabled="[a-z]*"'
done
