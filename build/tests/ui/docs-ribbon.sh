# A wide window (a tablet's, DeX's): the tabs with the tools, and the ruler with its handles
adb shell wm size 2200x1400
adb shell wm density 240
sleep 3
wide_ends() {
    adb shell wm size reset
    adb shell wm density reset
}
open_document /src/document-templates/new/en-US/new.docx || { wide_ends; return; }
adb shell input tap 1100 600
sleep 2
adb shell input text "RibbonText"
key KEYCODE_SHIFT_LEFT KEYCODE_MOVE_HOME
shot docs-ribbon-home
expect 'text="Home"'
expect 'text="Review"'
tap_desc "Justify"
sleep 1
tap_desc "Bold"
sleep 1
tap_desc "Copy format"
sleep 1
shot docs-ribbon-brush
tap_text "Insert"
sleep 2
shot docs-ribbon-insert
expect 'text="Equation"'
tap_text "Review"
sleep 2
shot docs-ribbon-review
expect 'text="Track changes"'
tap_text "Layout"
sleep 2
shot docs-ribbon-layout
[ -n "$(center 'content-desc="Ruler"')" ] || tap_text "Ruler"
sleep 2
# A tab where the ruler is tapped
set -- $(center 'content-desc="Ruler"')
echo "  ruler at $*"
[ $# -eq 2 ] && adb shell input tap "$1" "$2"
sleep 2
shot docs-ribbon-ruler
# The open tab again: more room
tap_text "Layout"
sleep 1
shot docs-ribbon-closed
close_and_pull
wide_ends
sleep 3
unzip -p "$OUT/$NAME" word/document.xml | grep -q '<w:jc w:val="both"' || fail "the text isn't justified"
unzip -p "$OUT/$NAME" word/document.xml | grep -q '<w:tab w:val="left"\|<w:tab w:pos' || fail "no tab was saved"
