# The AI on the device with a real model: it corrects a selection, whose changes are shown before they
# are made, translates and answers; what goes wrong is told; and the document's text doesn't stay
fetch_model Qwen2.5-0.5B-Instruct/resolve/49bfd323c25c9dae2118906e1f3ffd16e0729b13/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task \
    e608953f169aeb1bd7b9155fec2559825e08453fc209b84eda3a781ed0452fd2 || return
clear_models
adb shell mkdir -p "$MODELS_DIR"
adb push "$MODEL" "$MODELS_DIR/" > /dev/null
adb shell "chown -R \$(stat -c %u:%g /data/data/$PACKAGE) $MODELS_DIR; ls -la $MODELS_DIR"

HANDED=/data/data/$PACKAGE/cache/assistant.txt
assistant() {
    tap_desc "File"
    sleep 2
    tap_text "AI assistant"
    wait_for 'text="Model: Light"' 30
}

open_document /src/document-templates/sample/sample.docx || return
adb shell input tap 540 1300
sleep 2
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
adb shell input text "Yesterday\ we\ go\ to\ the\ beach\ and\ my\ sister\ eated\ two\ ice\ creams."
wait_changed
key KEYCODE_CTRL_LEFT KEYCODE_SHIFT_LEFT KEYCODE_MOVE_HOME

assistant
expect 'text="About the selected text"'
adb shell cat $HANDED | grep -q "eated" || fail "the text wasn't handed over"
tap_text "Correct"
wait_for 'on the processor' 300
shot ai-assistant-corrected
expect 'to leave it out'
expect 'text="Yesterday we go'
# A tap on the first change, the third word, leaves it out, and another one takes it back
line=$(screen | grep -F 'text="Yesterday we go' | grep -o 'bounds="\[[0-9]*,[0-9]*' | cut -d , -f 2)
adb shell input tap 380 $((line + 30))
sleep 1
shot ai-assistant-left-out
expect 'text="Yesterday we go to the beach'
adb shell input tap 340 $((line + 30))
sleep 1
screen | grep -q -F 'text="Yesterday we go to the beach' && fail "the change can't be taken back"
tap_text "Replace selection"
sleep 3
editor_shown || fail "the editor isn't back"
adb shell ls $HANDED 2> /dev/null | grep -q assistant && fail "the text stays after it was inserted"
shot ai-assistant-replaced

key KEYCODE_CTRL_LEFT KEYCODE_SHIFT_LEFT KEYCODE_MOVE_HOME
assistant
tap_text "Translate"
sleep 1
tap_text "Spanish"
wait_for 'on the processor' 300
shot ai-assistant-translated
expect 'text="Before"'
expect 'text="After"'
adb shell input keyevent BACK
sleep 2
adb shell ls $HANDED 2> /dev/null | grep -q assistant && fail "the text stays after the assistant was closed"
adb shell ls -la /data/data/$PACKAGE/cache | head -30

# A question about the whole document
adb shell input keyevent DPAD_RIGHT
assistant
expect 'text="About the whole document"'
tap_text "Ask about the text"
adb shell input text "What\ does\ secure\ collaboration\ have?"
sleep 1
tap_text "Ask"
wait_for 'on the processor' 300
shot ai-assistant-answer
expect 'access'

# The process with the model ends while it works, as if by the system or by itself: only that is told
model_dies() {
    tap_text "Summarize"
    sleep 4
    adb shell "kill -$1 \$(pidof $PACKAGE:ai)"
    wait_for "$2" 20
    screen | grep -q 'text="Model: Light"' || fail "the assistant closed with the model"
}
model_dies 9 'text="There does not seem to be enough free memory'
shot ai-assistant-killed
model_dies SEGV 'text="The model closed by itself'
shot ai-assistant-crashed
adb logcat -d | grep -q "FATAL EXCEPTION" && { echo "somebody crashed"; crash_trace; }
app_crashed && { fail "the app crashed"; crash_trace; }
adb logcat -c
# And the next time it works as before, without a report as if the app had stopped
tap_text "Summarize"
wait_for 'on the processor' 300
adb shell "grep -l ':ai' $FILES_DIR/crash-reports/*" 2> /dev/null | grep -q crash && fail "it's reported as a crash of the app"
adb shell input keyevent BACK
sleep 2
editor_shown || fail "the editor closed with the model"
assistant

# A damaged model
adb shell "dd if=/dev/zero of=\"$MODELS_DIR/$(basename "$MODEL")\" bs=1M count=20 conv=notrunc" > /dev/null 2>&1
tap_text "Summarize"
wait_for 'text="The file of the model is damaged' 120
shot ai-assistant-damaged
tap_text "See the models"
sleep 2
expect 'text="Your own model"'
shot ai-assistant-models
adb logcat -d -s Assistant ModelStore | tail -30
close_and_pull
file_has_text word/document.xml "Yesterday we went to the beach"
clear_models
