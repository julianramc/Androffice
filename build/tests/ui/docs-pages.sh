# What the pages have besides their text: color, borders and a watermark; bookmarks and links to
# places; a picture cropped; the document as Markdown; and what it was before it was saved over
open_document /src/document-templates/new/en-US/new.docx || return
adb shell rm -rf "$FILES_DIR/editor-versions" "$FILES_DIR/new.md"
adb shell input tap 540 700
sleep 2
adb shell input text "FirstWords"
wait_changed
command_named "watermark" "Page color, borders and watermark"
expect 'text="Page borders"'
tap_text "Thick"
sleep 1
tap_text "CONFIDENTIAL"
sleep 2
for _ in 1 2 3; do
    adb shell input swipe 540 2000 540 1300 500
    sleep 1
    [ -n "$(center 'text="Remove the watermark"')" ] && break
done
expect 'text="Remove the watermark"'
shot docs-pages-look
adb shell input keyevent BACK
sleep 2
shot docs-pages-looked

command_named "bookmark" "Bookmark"
shot docs-pages-bookmark
tap_node 'content-desc="Name, without spaces"' || tap_node 'class="android.widget.EditText"'
type_text "ThePlace"
sleep 1
# The keyboard may be over the button
[ -n "$(center 'text="Name this place"')" ] || adb shell input keyevent BACK
sleep 1
shot docs-pages-named
tap_text "Name this place"
sleep 2
[ -n "$(center 'text="Name this place"')" ] && fail "the name wasn't taken"
key KEYCODE_CTRL_LEFT KEYCODE_S
sleep 5
close_and_pull
[ "$(count_in_file word/document.xml '<w:pgBorders')" -ge 1 ] || fail "no borders in the file"
[ "$(count_in_file word/document.xml 'w:name="ThePlace"')" -ge 1 ] || fail "no bookmark in the file"
unzip -p "$OUT/$NAME" 'word/header*.xml' | grep -q CONFIDENTIAL || fail "no watermark in the file"

# What it was before that: an empty document
adb shell am start -n "$PACKAGE/lib.editors.gdocs.ui.activities.DocsActivity" -d "file://$FILES_DIR/$NAME" > /dev/null
sleep 12
command_named "versions" "Previous versions"
shot docs-pages-versions
expect 'Until '
line=$(screen | grep -F 'Until ' | head -1 | center_of)
adb shell input tap $line
sleep 2
shot docs-pages-version
tap_text "Bring back"
sleep 12
shot docs-pages-restored
adb pull "$FILES_DIR/$NAME" "$OUT/$NAME" > /dev/null 2>&1
unzip -p "$OUT/$NAME" word/document.xml | grep -q FirstWords && fail "the version wasn't brought back"
command_named "versions" "Previous versions"
[ "$(screen | grep -c -F 'Until ')" = 2 ] || fail "what was replaced isn't among the versions"
shot docs-pages-versions-after

# A picture: the part of it that shows
open_document /src/build/tests/ui/files/picture.docx || return
adb shell input tap 540 700
sleep 2
shot docs-pages-picture
tap_tool "Format"
sleep 2
tap_text "Crop"
sleep 4
expect 'content-desc="Part that shows"'
expect 'text="Square"'
tap_text "Square"
sleep 1
shot docs-pages-crop
tap_text "Apply"
sleep 3
shot docs-pages-cropped
# As Markdown, next to it
tap_desc "File"
sleep 1
tap_text "Save a copy"
sleep 2
shot docs-pages-copy
tap_text "MD"
sleep 1
tap_text "Save"
sleep 5
close_and_pull
[ "$(count_in_file word/document.xml '<a:srcRect')" -ge 1 ] || fail "the picture isn't cropped in the file"
adb shell "cat $FILES_DIR/*.md" | tr -d '\r' > "$OUT/copy.md"
sed 's/^/  md: /' "$OUT/copy.md" | cut -c1-120 | head
grep -q '^# Under the picture' "$OUT/copy.md" || fail "the Markdown copy hasn't the heading"
grep -q 'A test picture' "$OUT/copy.md" || fail "the Markdown copy hasn't the picture's description"
