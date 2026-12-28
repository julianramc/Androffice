# The settings of the AI on the device: loading a model of one's own, choosing it, and the GPU, which
# an emulator doesn't have
fetch_model SmolLM-135M-Instruct/resolve/dc3dd0de20bff7695054b9918a7e54214ef30c37/SmolLM-135M-Instruct_multi-prefill-seq_q8_ekv1280.task \
    6987dce5ac4f71032b070cf13412a5de0e49c04d271a053fc7d9d59a0dc104e9 || return
clear_models
# Without what Google writes into the names
adb push "$MODEL" "/sdcard/Download/My model.task" > /dev/null
adb shell "echo 'Not a model, whatever its name' > /sdcard/Download/notes.task"
adb logcat -c
adb shell am start -n $PACKAGE/lib.localai.ui.ModelsActivity > /dev/null
wait_for 'text="Recommended"' 30
shot ai-models
adb shell input swipe 540 2000 540 600 400
sleep 1

# Chooses a file of the Downloads folder
pick() {
    tap_text "Load a file"
    sleep 3
    [ -n "$(center "text=\"$1\"")" ] || {
        tap_desc "Show roots"
        sleep 2
        tap_text "Downloads"
        sleep 3
    }
    shot ai-models-picker
    tap_text "$1"
}
pick "notes.task"
wait_for 'text="This file is not a model the app can use' 20
shot ai-models-not-a-model
pick "My model.task"
wait_for 'text="My model"' 120
adb shell input swipe 540 2000 540 600 400
sleep 1
shot ai-models-own
expect 'text="In use"'
expect 'Takes in about 600 words at once.'
expect 'text="Your own model"'
screen | grep -q "This file is not a model" && fail "the error stays"
adb shell "ls $MODELS_DIR/own" | grep -q "^My model.task" || fail "the model isn't in the app"
adb shell "ls $MODELS_DIR/own" | grep -q "part" && fail "something is left of the copy"

tap_text "Use the GPU"
wait_for 'text="(Trying the GPU|The GPU of this device)' 20
shot ai-models-gpu-trying
wait_for 'text="The GPU of this device cannot run this model' 200
shot ai-models-gpu
adb shell ps -A -o NAME | grep -q "$PACKAGE:gpu" && fail "the process that tried the GPU stays"
# Without OpenCL, MediaPipe ends the process it's used in: that must not be the app's
adb logcat -d | grep -E "FATAL EXCEPTION|Cmdline: $PACKAGE" | grep -v "$PACKAGE:gpu" && fail "the app crashed"
adb logcat -c
# It's kept after the app was closed
adb shell am force-stop $PACKAGE
adb shell am start -n $PACKAGE/lib.localai.ui.ModelsActivity > /dev/null
wait_for 'text="My model"' 30
adb shell input swipe 540 2000 540 400 400
sleep 1
adb shell input swipe 540 2000 540 400 400
sleep 1
expect 'text="The GPU of this device cannot run this model'
# This start doesn't tell the end of that process as if the app had stopped
adb shell "grep -l ':gpu' $FILES_DIR/crash-reports/*" 2> /dev/null | grep -q crash && fail "it's reported as a crash of the app"
adb shell am force-stop $PACKAGE
clear_models
adb shell "rm -f '/sdcard/Download/My model.task' /sdcard/Download/notes.task"
