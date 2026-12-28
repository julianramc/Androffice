# What the AI on the device gives back besides text, with a real model: a formula for a cell, the data
# of an invoice, the page an answer comes from, and a presentation of what a document says
fetch_model Qwen2.5-0.5B-Instruct/resolve/49bfd323c25c9dae2118906e1f3ffd16e0729b13/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task \
    e608953f169aeb1bd7b9155fec2559825e08453fc209b84eda3a781ed0452fd2 || return
clear_models
adb shell mkdir -p "$MODELS_DIR"
adb push "$MODEL" "$MODELS_DIR/" > /dev/null
adb shell "chown -R \$(stat -c %u:%g /data/data/$PACKAGE) $MODELS_DIR"

assistant() {
    tap_desc "File"
    sleep 2
    tap_text "AI assistant"
    wait_for 'text="Model: Light"' 30
}

# One of the assistant's tasks, whose row scrolls
task() {
    for _ in 1 2 3 4 5 6; do
        [ -n "$(center "text=\"$1\"")" ] && break
        adb shell input swipe 900 "$(center 'text="Ask about the text"' | cut -d ' ' -f 2 | awk '{print $1 - 150}')" 400 "$(center 'text="Ask about the text"' | cut -d ' ' -f 2 | awk '{print $1 - 150}')" 400
        sleep 1
    done
    tap_text "$1"
}

# A formula. A small model may miss it: then it's told, and nothing is offered to put in the cell
open_document /src/document-templates/new/en-US/new.xlsx || return
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
for row in "City:Sales" "Bello:120" "Medellin:300" "Envigado:80"; do
    adb shell input text "${row%%:*}"
    adb shell input keyevent TAB
    adb shell input text "${row##*:}"
    adb shell input keyevent ENTER
done
sleep 1
key KEYCODE_CTRL_LEFT KEYCODE_MOVE_HOME
for _ in 1 2 3; do adb shell input keyevent DPAD_RIGHT; done
sleep 1
shot ai-more-sheet
assistant
wait_for 'text="About cell D1' 10
expect 'text="What should it calculate?"'
shot ai-more-formula-empty
tap_node 'text="What should it calculate?"'
adb shell input text "the\ sum\ of\ Sales"
sleep 1
tap_text "Create"
wait_for 'on the processor' 300
shot ai-more-formula
if screen | grep -q 'text="Put it in D1"'; then
    tap_text "Put it in D1"
    sleep 3
    editor_shown || fail "the editor isn't back"
    shot ai-more-formula-put
    screen | grep -q 'text="=' || fail "no formula in the bar"
    # What it does, in words
    assistant
    task "Explain the formula"
    wait_for 'on the processor' 300
    shot ai-more-explained
    adb shell input keyevent BACK
    sleep 2
else
    screen | grep -q -E "(write a formula|isn&apos;t complete|count its own cell)" || fail "it doesn't tell why the formula can't be used"
    adb shell input keyevent BACK
    sleep 2
fi
close_and_pull

# The data of an invoice, and where an answer comes from
open_document /src/build/tests/ui/files/invoice.docx || return
assistant
expect 'text="About the whole document"'
task "Find its data"
wait_for 'on the processor' 300
shot ai-more-data
screen | grep -q -E 'text="(Seller|Total|Date|Subtotal|Buyer)"' || fail "no data of the invoice"
expect 'text="Page 1"'
tap_node 'text="Ask about the text"'
adb shell input text "When\ is\ the\ coffee\ delivered?"
sleep 1
tap_text "Ask"
wait_for 'on the processor' 300
shot ai-more-answer
if screen | grep -q 'text="Page 2"'; then
    tap_text "Page 2"
    sleep 3
    editor_shown || fail "the page isn't shown"
    shot ai-more-page
    assistant
else
    echo "  the answer has no source"
fi

# Its presentation, made beside it
task "Make slides"
wait_for 'on the processor' 400
shot ai-more-slides
if screen | grep -q 'text="Create the presentation"'; then
    tap_text "Create the presentation"
    for _ in $(seq 1 45); do
        adb shell ls "$FILES_DIR" | grep -q "presentation.pptx" && break
        sleep 2
    done
    sleep 3
    editor_shown || fail "the document isn't back"
    shot ai-more-presentation
    adb pull "$FILES_DIR/invoice, presentation.pptx" "$OUT/ai-more.pptx" > /dev/null 2>&1 || fail "no presentation"
    unzip -l "$OUT/ai-more.pptx" | grep -c "ppt/slides/slide" | grep -q -v "^[012]$" || fail "the presentation has no slides"
else
    expect 'write slides'
fi
adb shell am force-stop $PACKAGE

# How the models fit in this phone
adb shell am start -n $PACKAGE/lib.localai.ui.ModelsActivity > /dev/null 2>&1
sleep 5
shot ai-more-memory
clear_models
