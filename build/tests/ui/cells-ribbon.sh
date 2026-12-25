# The tabs of sheets and presentations on a wide window
adb shell wm size 2200x1400
adb shell wm density 240
sleep 3
wide_ends() {
    adb shell wm size reset
    adb shell wm density reset
}
open_document /src/document-templates/sample/sample.xlsx || { wide_ends; return; }
shot cells-ribbon-home
expect 'text="Data"'
tap_text "Data"
sleep 2
shot cells-ribbon-data
expect 'text="Sum and more"'
adb shell input keyevent BACK
sleep 3
open_document /src/document-templates/sample/sample.pptx || { wide_ends; return; }
shot cells-ribbon-slides
tap_text "Design"
sleep 2
shot cells-ribbon-design
wide_ends
sleep 3
