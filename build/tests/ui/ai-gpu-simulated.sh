# TEMPORARY: a build in which the processor plays the GPU
fetch_model Qwen2.5-0.5B-Instruct/resolve/49bfd323c25c9dae2118906e1f3ffd16e0729b13/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task \
    e608953f169aeb1bd7b9155fec2559825e08453fc209b84eda3a781ed0452fd2 || return
clear_models
adb shell "mkdir -p $MODELS_DIR; rm -f $FILES_DIR/gpu-sim"
adb push "$MODEL" "$MODELS_DIR/" > /dev/null
adb shell "chown -R \$(stat -c %u:%g /data/data/$PACKAGE) $MODELS_DIR"
simulate() { adb shell "echo $1 > $FILES_DIR/gpu-sim; chown \$(stat -c %u:%g /data/data/$PACKAGE) $FILES_DIR/gpu-sim; restorecon $FILES_DIR/gpu-sim"; }
assistant() { tap_desc "File"; sleep 2; tap_text "AI assistant"; wait_for 'text="Model: Light"' 30; }
adb logcat -c
adb shell am start -n $PACKAGE/lib.localai.ui.ModelsActivity > /dev/null
wait_for 'text="In use"' 30
adb shell input swipe 540 2000 540 600 400
sleep 1
tap_text "Use the GPU"
wait_for 'text="It works with this model, so the GPU is used' 400
shot ai-gpu-works
adb logcat -d -s ModelStore
adb shell ps -A -o NAME | grep -q "$PACKAGE:gpu" && fail "the process that tried the GPU stays"
open_document /src/document-templates/sample/sample.docx || return
assistant
tap_text "Summarize"
wait_for 'on the GPU' 300
shot ai-gpu-done
# It breaks while it works
simulate break
tap_text "Summarize"
wait_for 'on the processor' 300
shot ai-gpu-fallback
adb logcat -d -s ModelStore Assistant | tail; adb shell cat $FILES_DIR/ai.properties
adb shell input keyevent BACK
sleep 2
# It ends the process
adb shell "sed -i 's/=failed|/=works 100 200|/' $FILES_DIR/ai.properties; cat $FILES_DIR/ai.properties"
simulate die
assistant
tap_text "Summarize"
wait_for 'on the processor' 300
shot ai-gpu-died
adb logcat -d -s Assistant | tail; adb shell cat $FILES_DIR/ai.properties
adb shell grep -q "=failed" $FILES_DIR/ai.properties || fail "the GPU isn't known to fail"
adb shell input keyevent BACK
sleep 2
editor_shown || fail "the editor closed with the model"
adb logcat -c
clear_models
