# Animations of a slide's objects and how a slide show plays them, slides taken elsewhere in the
# strip, objects lined up, and slides as pictures and as a PDF with their notes
open_document /src/document-templates/sample/sample.pptx || return
adb shell "rm -f $FILES_DIR/*.zip $FILES_DIR/sample*.pdf"
# The title of the first slide
adb shell input tap 540 640
sleep 3
shot slides-show-selected
command_named "animations" "Animations"
expect 'text="Add animation"'
shot slides-show-animations
tap_text "Add animation"
sleep 2
shot slides-show-effects
tap_text "Fly in"
sleep 3
expect 'text="On tap"'
tap_text "Left"
sleep 1
shot slides-show-settings
# To the list of the slide's: the phone's back closes the panel
tap_desc "Back"
sleep 2
expect 'content-desc="1, Fly in'
adb shell input keyevent BACK
sleep 2

# The show: a tap plays the animation, the next one goes to the second slide
adb logcat -c
tap_desc "Slideshow"
sleep 6
shot slides-show-begins
adb shell input tap 900 1200
sleep 2
shot slides-show-played
adb shell input tap 900 1200
sleep 4
expect 'content-desc="Slide 2"'
shot slides-show-second
# Keys go back, and the presenter view has the notes
adb shell input keyevent PAGE_UP
sleep 4
expect 'content-desc="Slide 1"'
tap_text "Presenter view"
sleep 3
expect 'content-desc="Next"'
expect 'text="Black screen"'
shot slides-show-presenter
# Pointing at the slide
adb shell input swipe 540 500 700 600 1500 &
swipe=$!
sleep 1
shot slides-show-pointer
# Only for the swipe: the emulator runs in the background too, and never ends
wait "$swipe"
tap_desc "Next"
sleep 3
tap_text "End"
sleep 2
crashed && fail "it crashed: $(crash_trace)"

# The first slide goes to the third place
set -- $(center 'content-desc="Slide 1"') $(center 'content-desc="Slide 3"')
if [ $# = 4 ]; then
    adb shell input draganddrop "$1" "$2" $(($3 + 30)) "$4" 2500
    sleep 5
    shot slides-show-moved
else
    fail "the slides aren't in the strip: $*"
fi

# Pictures of all slides next to the presentation, and its notes
command_named "pictures" "Slides as pictures"
tap_text "All slides"
tap_text "Save"
sleep 12
adb pull "$FILES_DIR/sample.zip" "$OUT/sample-slides.zip" > /dev/null 2>&1 && unzip -l "$OUT/sample-slides.zip" | grep -c "png" | grep -q 7 || fail "no pictures of the 7 slides"
command_named "notes" "PDF with the notes"
sleep 12
adb pull "$FILES_DIR/sample with notes.pdf" "$OUT/slides-notes.pdf" > /dev/null 2>&1 || fail "no PDF with the notes"
shot slides-show-exported
close_and_pull
[ "$(count_in_file ppt/slides/slide3.xml '<p:timing')" -ge 1 ] || fail "the animated slide isn't the third"
[ "$(count_in_file ppt/slides/slide1.xml '<p:timing')" = 0 ] || fail "the first slide has the animation"
[ "$(count_in_file ppt/slides/slide3.xml 'presetID="2" presetClass="entr" presetSubtype="8"')" -ge 1 ] || fail "it doesn't fly in from the left"
