# Helpers of the UI tests (sourced by ui-tests.sh for each test). A test opens a document, acts
# on the editor through adb and checks the screen (uiautomator) and the saved file; "fail" marks
# it failed. Screenshots go to $OUT.

PACKAGE=app.androffice.documents
FILES_DIR=/data/data/$PACKAGE/files

fail() {
    echo "  failed: $*"
    FAILED=1
}

# Copies a document into the app's storage and opens it in its editor; waits until a page is drawn
# With $OPEN_WITH, what else the intent has this time: READ_ONLY to read it
READ_ONLY="--ei KEY_EDIT_ACCESS 1"
open_document() {
    WITH=${OPEN_WITH:-}
    OPEN_WITH=
    NAME=$(basename "$1")
    adb push "$1" "/data/local/tmp/$NAME" > /dev/null 2>&1
    APP_UID=$(adb shell stat -c %u "/data/data/$PACKAGE" | tr -d '\r')
    adb shell am force-stop $PACKAGE
    # It opens at its beginning, not where a test before left one with this name, and without what
    # one that failed didn't save
    adb shell "rm -rf $FILES_DIR/covers $FILES_DIR/editor-drafts"
    # Nothing left over in front (dialogs of other apps)
    adb shell input keyevent HOME
    adb shell "mkdir -p $FILES_DIR && cp /data/local/tmp/$NAME $FILES_DIR/ && chown -R $APP_UID:$APP_UID $FILES_DIR && restorecon -R $FILES_DIR" > /dev/null 2>&1
    case "$NAME" in
        *.pptx) ACTIVITY=lib.editors.gslides.ui.activities.SlidesActivity ;;
        *.xlsx) ACTIVITY=lib.editors.gcells.ui.activities.CellsActivity ;;
        *.pdf) ACTIVITY=lib.editors.gbase.ui.activities.PdfActivity ;;
        *) ACTIVITY=lib.editors.gdocs.ui.activities.DocsActivity ;;
    esac
    adb logcat -c
    adb shell am start -n "$PACKAGE/$ACTIVITY" -d "file://$FILES_DIR/$NAME" $WITH > /dev/null
    for i in $(seq 1 120); do
        adb logcat -d -s EditorViewer | grep -q "render page" && { sleep 3; return 0; }
        crashed && return 1
        # An emulator that has just started may go home after this
        [ "$i" = 45 ] && ! adb logcat -d -s EditorViewer | grep -q EditorViewer: &&
            adb shell am start -n "$PACKAGE/$ACTIVITY" -d "file://$FILES_DIR/$NAME" $WITH > /dev/null
        sleep 2
    done
    fail "$NAME wasn't shown"
    adb logcat -d -s EditorViewer | tail -5
    return 1
}

# Any process of the app; uiautomator itself crashes now and then, while a screen changes
crashed() {
    adb logcat -d | grep -q -E "(Process|Cmdline): $PACKAGE"
}

# The app's own process, not the ones for the models, whose names go on after a colon
app_crashed() {
    adb logcat -d | tr -d '\r' | grep -q -E "(Process|Cmdline): $PACKAGE(,|$)"
}

# Which process crashed and where, for the log
crash_trace() { adb logcat -d -b crash | grep -E -A14 "FATAL EXCEPTION|Cmdline: " | cut -c1-220 | head -60; }

# The screen as uiautomator sees it (also the text blocks screen readers get), one node per line
screen() {
    # Not the one of a screen before, when this one can't be read
    # Not among the phone's files either: Android's file picker shows them, and reads them again each time
    dumped=$(adb shell "rm -f /data/local/tmp/ui.xml; uiautomator dump /data/local/tmp/ui.xml 2>&1")
    case "$dumped" in *"dumped to"*) ;; *) echo "  the screen can't be read: $dumped" | cut -c1-160 >&2 ;; esac
    adb shell "cat /data/local/tmp/ui.xml 2> /dev/null" | tr '>' '\n'
}

# The center of the first node with the attribute (content-desc="Bold", text="OK", ...)
center() { screen | grep -F "$1" | head -1 | center_of; }

# The one of the node given
center_of() {
    grep -o 'bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' |
        tr -d 'bounds="[' | tr ']' ' ' | awk -F'[ ,]' '{print int(($1+$3)/2), int(($2+$4)/2)}'
}

tap_node() {
    node=$1
    set -- $(center "$node")
    # A busy screen (a document read aloud) may not tell everything it has at once
    for _ in 1 2 3; do [ $# -eq 2 ] && break; sleep 1; set -- $(center "$node"); done
    [ $# -eq 2 ] && adb shell input tap "$1" "$2" || fail "not on screen: $node"
}

tap_desc() { tap_node "content-desc=\"$1\""; }
tap_text() { tap_node "text=\"$1\""; }

# A button in a scrolling row (the node of the row given), scrolling the row step by step to it
# if needed
tap_in_row() {
    tool=$2
    set -- $(center "$1")
    for _ in 1 2 3 4 5 6 7 8; do
        [ -n "$(center "content-desc=\"$tool\"")" ] && break
        [ $# -eq 2 ] && adb shell input swipe 700 "$2" 400 "$2" 400
        sleep 1
    done
    tap_desc "$tool"
}

# A button of the bottom toolbar
tap_tool() { tap_in_row 'id/editorToolbar"' "$1"; }

# The node is on the screen (shown, or read by screen readers)
expect() {
    for _ in 1 2 3; do screen | grep -q -F "$1" && return 0; sleep 1; done
    fail "expected on screen: $1"
    echo "  there is: $(screen | grep -o -E '(text|content-desc)="[^"]+"' | head -20 | tr '\n' ' ')"
}

shot() {
    adb exec-out screencap -p > "$OUT/$1.png"
}

# An entry of the menu of the document, which may be further down than what fits
file_menu() {
    tap_desc "File"
    sleep 1
    for _ in 1 2 3; do
        [ -n "$(center "text=\"$1\"")" ] && break
        adb shell input swipe 800 1600 800 700 400
        sleep 1
    done
    tap_text "$1"
}

# A function by its name: what to type to find it, and its name
command_named() {
    tap_desc "File"
    sleep 1
    tap_text "Search for a function"
    sleep 3
    type_text "$1"
    tap_text "$2"
    sleep 2
}

# An editor is in front
editor_shown() {
    adb shell dumpsys activity activities | grep -E "topResumedActivity|mResumedActivity" | grep -q "lib.editors"
}

# After "adb logcat -c": the document was drawn, however long opening it takes
wait_drawn() {
    for _ in $(seq 1 60); do
        adb logcat -d -s EditorViewer | grep -q "render page" && { sleep 3; return 0; }
        sleep 1
    done
    fail "it wasn't drawn"
}

# Writes in the field that has the focus: letters sent while the keyboard comes up can change places.
# type_text <text> [<what the field has then>]
type_text() {
    adb shell input text "$1"
    for _ in 1 2 3; do
        sleep 1
        [ -n "$(center "text=\"$(echo "${2:-$1}" | sed 's/%s/ /g')\"")" ] && return 0
        key KEYCODE_CTRL_LEFT KEYCODE_A
        adb shell input keyevent KEYCODE_DEL
        adb shell input text "${2:-$1}"
    done
}

# The button of a dialog that has the same words as its title
tap_last() { adb shell input tap $(screen | grep -F "text=\"$1\"" | tail -1 | center_of); }

# Leaves the editor (back, maybe after closing the keyboard), saving the document; then
# copies it to $OUT/<name>
close_and_pull() {
    for _ in 1 2 3; do
        adb shell input keyevent BACK
        sleep 2
        # Leaving asks whether to save the changes
        [ -n "$(center 'text="Save changes?"')" ] && tap_text "Save" && sleep 3
        editor_shown || break
    done
    editor_shown && fail "the editor didn't close"
    adb pull "$FILES_DIR/$NAME" "$OUT/$NAME" > /dev/null 2>&1 || fail "can't read the saved $NAME"
}

# The saved Office file (in $OUT) has the text in one of its XML parts
file_contains() {
    unzip -p "$OUT/$NAME" '*.xml' 2>/dev/null | grep -q -F "$1" || fail "$NAME doesn't contain \"$1\""
}

# As file_contains, for text that is in several runs (words typed at different times)
file_has_text() {
    unzip -p "$OUT/$NAME" "$1" 2>/dev/null | sed 's/<[^>]*>//g' | grep -q -F "$2" || fail "$NAME doesn't have the text \"$2\""
}

# How often the saved Office file has the pattern in the part given
count_in_file() { unzip -p "$OUT/$NAME" "$1" 2>/dev/null | grep -o -E "$2" | wc -l; }

# The keys given at once
key() { adb shell input keycombination "$@"; sleep 1; }

# A pen's stroke (adb's "input swipe" is a finger's), from a point to another in screen pixels, in
# the milliseconds given
pen_line() { adb shell input stylus swipe "$1" "$2" "$3" "$4" "${5:-300}"; }

# A tool tapped with a finger and the pen's stroke right after it: the tool counts for it
tap_then_pen() {
    set -- "$(center "content-desc=\"$1\"")" "$2" "$3" "$4" "$5"
    [ -n "$1" ] && adb shell "input tap $1; input stylus swipe $2 $3 $4 $5 300" || fail "not on screen"
}

# Waits until the document has a change (Undo can be tapped)
wait_changed() {
    for _ in $(seq 1 20); do
        screen | grep -F 'content-desc="Undo"' | grep -q 'enabled="true"' && return 0
        sleep 1
    done
    fail "the document wasn't changed"
}

# How many freeform shapes, as strokes are saved, an Office file has on its pages, sheets or slides
strokes_in() {
    unzip -p "$1" 'word/document.xml' 'xl/drawings/drawing*.xml' 'ppt/slides/slide*.xml' 2> /dev/null |
        grep -o "<a:custGeom>" | wc -l
}

# The saved Office file has so many strokes more than the one that was opened
expect_strokes() {
    before=$(strokes_in "/src/document-templates/sample/$NAME")
    after=$(strokes_in "$OUT/$NAME")
    [ $((after - before)) -eq "$1" ] || fail "$1 strokes were to be saved: $before before, $after after"
}

# The models of the AI on the device
MODELS_DIR=/sdcard/Android/data/$PACKAGE/files/models

# Downloads a language model (of litert-community on Hugging Face, or the third argument; Apache-2.0) into build/work/models,
# where the next test finds it, and checks it. Tells where it is in $MODEL. A test that needs it is
# skipped if it can't be downloaded
fetch_model() {
    MODEL=/src/build/work/models/$(basename "$1")
    mkdir -p "$(dirname "$MODEL")"
    [ -f "$MODEL" ] || curl -fsSL --retry 3 -o "$MODEL" "https://huggingface.co/${3:-litert-community}/$1" || {
        rm -f "$MODEL"
        echo "  skipped: the model can't be downloaded"
        return 1
    }
    [ "$(sha256sum "$MODEL" | cut -d ' ' -f 1)" = "$2" ] && return 0
    fail "another model was downloaded: $(sha256sum "$MODEL")"
    return 1
}

# The folder of the models that all AI apps use
SHARED_DIR=/sdcard/ModelosIA

# The app without models, and its settings of the AI as they are at first
clear_models() {
    adb shell am force-stop $PACKAGE
    adb shell "rm -rf $MODELS_DIR; rm -f $FILES_DIR/ai.properties*; rm -rf $SHARED_DIR"
}

# Scrolls down until the text (a regular expression) is on the screen
scroll_to() {
    for _ in 1 2 3 4 5 6 7 8; do
        screen | grep -q -E "$1" && return 0
        adb shell input swipe 540 1700 540 900 400
        sleep 1
    done
    fail "not on screen: $1"
    return 1
}

# Waits up to the seconds given for one of the texts on the screen (a regular expression)
wait_for() {
    for _ in $(seq 1 "$(($2 / 2))"); do screen | grep -q -E "$1" && return 0; sleep 2; done
    fail "not on screen after $2 s: $1"
    return 1
}

# Leaves only the files given in the Downloads folder. The lists of files come from an index of the
# system, which has to know of it
fill_downloads() {
    adb shell "rm -rf /sdcard/Download/*"
    [ $# -eq 0 ] || adb push "$@" /sdcard/Download/ > /dev/null
    adb shell content call --uri content://media --method scan_volume --arg external_primary > /dev/null
}

# Picks a file of the Downloads folder in Android's own file picker, which opens where it was left
pick_file() {
    for _ in 1 2 3 4 5; do
        sleep 2
        [ -n "$(center "text=\"$1\"")" ] && break
    done
    [ -n "$(center "text=\"$1\"")" ] || {
        tap_desc "Show roots"
        sleep 3
        # The one of the list of places, which comes after the title behind it
        adb shell input tap $(screen | grep -F 'text="Downloads"' | tail -1 | center_of)
        sleep 4
    }
    [ -n "$(center "text=\"$1\"")" ] || { shot "picker-without-$1"; adb shell input swipe 540 1800 540 800 400; sleep 2; }
    tap_text "$1"
}

# The files of the phone, with their folders made: push_shared <file> <folder in the shared storage>
push_shared() {
    adb shell "mkdir -p '/sdcard/$2'"
    adb push "$1" "/sdcard/$2/" > /dev/null 2>&1
    adb shell content call --uri content://media --method scan_volume --arg external_primary > /dev/null
}
