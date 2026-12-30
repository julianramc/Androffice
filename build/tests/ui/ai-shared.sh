# The folder of the models that all AI apps of the phone use: the app is allowed to use it, reads a
# model there without copying it, moves its own into it, and frees the memory when another app asks
fetch_model Qwen3.5-0.8B-GGUF/resolve/6ab461498e2023f6e3c1baea90a8f0fe38ab64d0/Qwen3.5-0.8B-Q4_0.gguf \
    444406ddd926550c724ec18d5120a9d40ded44908a063b0e66e9a7e5464c652c unsloth || return
clear_models
adb shell "rm -rf /sdcard/Android/data/$PACKAGE/cache; appops set --uid $PACKAGE MANAGE_EXTERNAL_STORAGE default"
fill_downloads
SHARED=Qwen3.5-0.8B-Q4_0.gguf
engine() { adb shell "ps -A -o PID,ARGS" | grep libllama-server | grep -v grep | awk '{print $1}' | head -1; }
models() { adb shell am start -n $PACKAGE/lib.localai.ui.ModelsActivity > /dev/null; wait_for 'text="AI on the device"' 30; }

# Without the permission it's offered, and Android's own screen for it opens
models
wait_for 'text="One model for all your apps"' 10
shot ai-shared-offer
tap_text "Allow access"
wait_for 'text="(All files access|Allow access to manage all files)"' 20
shot ai-shared-permission
adb shell appops set --uid $PACKAGE MANAGE_EXTERNAL_STORAGE allow
adb shell input keyevent BACK
sleep 2
models
screen | grep -q 'text="One model for all your apps"' && fail "it's still offered"

# A file of the phone goes into the folder at once, and isn't there twice
fill_downloads "$MODEL"
scroll_to 'text="Load a file"'
tap_text "Load a file"
pick_file "$SHARED"
for _ in $(seq 1 30); do adb shell ls $SHARED_DIR 2> /dev/null | grep -q "^$SHARED" && break; sleep 1; done
[ "$(adb shell ls -A $SHARED_DIR | tr -d '\r')" = "$SHARED" ] || fail "the folder has: $(adb shell ls -A $SHARED_DIR)"
adb shell ls /sdcard/Download | grep -q gguf && fail "the file is there twice"
adb shell am force-stop $PACKAGE
models
scroll_to 'text="In ModelosIA: all your AI apps use it."'
shot ai-shared-list
expect 'text="In use"'

# The assistant works with it
adb logcat -c
open_document /src/document-templates/sample/sample.docx || return
assistant() {
    tap_desc "File"
    sleep 2
    tap_text "AI assistant"
    wait_for 'text="Model: Qwen3.5-0.8B-Q4_0"' 30
}
assistant
tap_text "Summarize"
wait_for 'on the processor' 300
shot ai-shared-summary
adb shell cat "/proc/$(engine)/maps" | grep -q "/ModelosIA/$SHARED" || fail "the engine doesn't read the file where it is"
adb shell "ls /data/data/$PACKAGE/cache" | grep -E '^ai-.*\.log' && fail "the engine's log stays"
adb shell "ls -la $MODELS_DIR 2> /dev/null" | grep -q gguf && fail "the model was copied"

# Another app asks for the memory: while it works it stays, and then it's freed
ask_memory() { adb shell am broadcast -a modelosia.accion.LIBERAR_MOTOR -n $PACKAGE/lib.localai.model.ReleaseReceiver | grep -o 'result=[0-9]'; }
tap_text "Summarize"
sleep 1
answer=$(ask_memory)
[ "$answer" = "result=2" ] || fail "while it works, it told $answer"
wait_for 'on the processor' 300
answer=$(ask_memory)
[ "$answer" = "result=1" ] || fail "when it doesn't work, it told $answer"
sleep 1
[ -z "$(engine)" ] || fail "the engine still runs"
answer=$(ask_memory)
[ "$answer" = "result=0" ] || fail "without a model, it told $answer"
tap_text "Summarize"
wait_for 'on the processor' 300

# Android ends the engine while it works
tap_text "Summarize"
sleep 2
adb shell kill -9 "$(engine)"
wait_for 'text="There does not seem to be enough free memory' 30
shot ai-shared-killed
app_crashed && { fail "the app crashed"; crash_trace; }

# The file is gone
adb shell "mv $SHARED_DIR/$SHARED /data/local/tmp/"
tap_text "Summarize"
wait_for 'text="The model is not on the device any more' 60
adb shell input keyevent BACK
sleep 1

# One that only the app has goes into the folder, and leaves nothing behind
adb shell am force-stop $PACKAGE
adb shell "mkdir -p $MODELS_DIR/own && mv /data/local/tmp/$SHARED $MODELS_DIR/own/ && chown -R \$(stat -c %u:%g /data/data/$PACKAGE) $MODELS_DIR"
models
scroll_to 'text="Move it to the shared folder"'
shot ai-shared-own
tap_text "Move it to the shared folder"
wait_for 'text="In ModelosIA: all your AI apps use it."' 120
[ "$(adb shell ls -A $SHARED_DIR | tr -d '\r')" = "$SHARED" ] || fail "the folder has: $(adb shell ls -A $SHARED_DIR)"
adb shell ls -A $MODELS_DIR/own | grep -q . && fail "the app's own copy stays"
shot ai-shared-moved

# Deleting it tells that others use it
tap_text "Delete"
sleep 1
expect 'text="Delete this model? Your other AI apps use it too'
shot ai-shared-delete
tap_text "Cancel"
adb logcat -d -s Assistant ModelStore | tail -20
adb shell am force-stop $PACKAGE
clear_models
fill_downloads
