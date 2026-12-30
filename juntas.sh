#!/bin/bash
# Las dos apps con un solo modelo, en Android 16
set -u
export OUT=$PWD/fotos; mkdir -p "$OUT"
# En el directorio que espera lib.sh
FAILED=0
. ./lib.sh
ok() { echo "✓ $*"; }
exige() { if [ "$1" = "$2" ]; then ok "$3"; else fail "$3 (hay «$1», se esperaba «$2»)"; fi; }
motores() { adb shell 'for p in $(pgrep -f libllama-server.so); do [ "$(readlink /proc/$p/exe | grep -c libllama-server)" = 1 ] && echo "$(stat -c %u /proc/$p) $p $(readlink /proc/$p/exe)"; done' | tr -d '\r'; }
crudo() { echo "  motores: $(motores | tr '\n' ';') apps: $(de co.electria.app) $(de $PACKAGE)"; adb shell "ps -A -o UID,PID,ARGS" | grep -E 'llama' | cut -c1-160; }
de() { adb shell "stat -c %u /data/data/$1" | tr -d '\r'; }
quien() { motores | awk '{print $1}' | sort | tr '\n' ' ' | sed "s/$(de co.electria.app)/ElectrIA/; s/$(de $PACKAGE)/Androffice/; s/ $//"; }
adb root > /dev/null; sleep 3; adb wait-for-device
echo "Android $(adb shell getprop ro.build.version.release)"
adb install -r electria.apk > /dev/null; adb install -r androffice.apk > /dev/null
adb shell "appops set --uid co.electria.app MANAGE_EXTERNAL_STORAGE allow; appops set --uid $PACKAGE MANAGE_EXTERNAL_STORAGE allow"
E2B=gemma-4-E2B-it-Q4_0.gguf

echo "== Androffice baja el modelo a la carpeta"
adb shell am start -n $PACKAGE/lib.localai.ui.ModelsActivity > /dev/null
wait_for 'text="AI on the device"' 60
scroll_to 'text="Gemma 4 E2B"'; adb shell input swipe 540 1500 540 1100 400; sleep 1
shot androffice-modelos
tap_last "Download"
sleep 2; [ -n "$(center 'text="Cancel"')" ] && screen | grep -q "not on Wi-Fi" && tap_last "Download"
for i in $(seq 1 90); do adb shell ls /sdcard/ModelosIA 2> /dev/null | grep -q "^$E2B" && break; [ $((i % 12)) = 0 ] && adb shell "du -sh /sdcard/Android/data/$PACKAGE/files/models /sdcard/ModelosIA 2>/dev/null"; sleep 5; done
sleep 4; shot androffice-bajado
adb shell "find /sdcard/ -name '*.gguf*' -exec ls -l {} \;"
exige "$(adb shell "find /sdcard/ -name '*.gguf*' | wc -l" | tr -d '\r')" 1 "hay un solo archivo de modelo en todo el celular"
exige "$(adb shell sha256sum /sdcard/ModelosIA/$E2B | cut -c1-64)" 8e30dff3ac4c8434c49a7036fa15564bdbb6044e42bf04550bf1a096ad7e6a52 "y es el original, completo"

echo "== ElectrIA lo encuentra sin bajar nada"
N=1 node electria.mjs estado | grep -o '"modelos":\[[^]]*\]'
N=2 node electria.mjs preguntar 'corriente de una carga de 3500 W a 240 V monofásica' | tee r; grep -q 16,2 r && ok "responde" || fail "ElectrIA no respondió"
crudo; exige "$(quien)" ElectrIA "su motor es el único encendido"

echo "== Androffice con el mismo archivo"
mkdir -p docs; open_document "$PWD/sample.docx"
tap_desc "File"; sleep 2; tap_text "AI assistant"; wait_for 'text="Model: Gemma 4 E2B"' 60
tap_text "Summarize"; wait_for 'on the processor' 420; shot androffice-resumen
screen | grep -oE 'text="(Done|On)[^"]*processor[^"]*"'
crudo; exige "$(quien)" Androffice "ElectrIA soltó la memoria, y solo queda el motor de Androffice"
adb shell "cat /proc/$(motores | awk '{print $2}')/maps" | grep -m1 gguf
adb shell cat /proc/meminfo | head -3

echo "== De vuelta en ElectrIA"
N=3 node electria.mjs preguntar 'corriente de una carga de 1500 W a 120 V monofásica' | tee r; grep -qE '13,8|13,9' r && ok "responde" || fail "ElectrIA no respondió"
crudo; exige "$(quien)" ElectrIA "Androffice soltó la memoria"

echo "== Las dos a la vez: Androffice resume y ElectrIA pregunta"
adb shell am start --activity-reorder-to-front -n $PACKAGE/lib.localai.ui.AssistantActivity > /dev/null 2>&1; sleep 1
adb shell input keyevent KEYCODE_APP_SWITCH; sleep 1; shot recientes; adb shell input keyevent KEYCODE_HOME; sleep 1
TAREA=$(adb shell dumpsys activity recents | grep -m1 -oE "Task\{[^}]*$PACKAGE" | grep -oE '#[0-9]+' | tr -d '#'); echo "tarea $TAREA"
adb shell am task focus "$TAREA" 2>/dev/null || adb shell am start -n $PACKAGE/app.editors.manager.ui.activities.main.MainActivity
sleep 3; shot androffice-vuelta
if [ -n "$(center 'text="Summarize"')" ]; then
  tap_text "Summarize"; sleep 6; echo "encendido: $(quien)"
  N=4 node electria.mjs preguntar 'corriente de una carga de 2000 W a 120 V monofásica' | tee r; grep -qE '18,5' r && ok "ElectrIA esperó a que Androffice terminara y respondió" || fail "ElectrIA no respondió"
  crudo; exige "$(quien)" ElectrIA "y otra vez hay un solo motor"
else echo "(no se pudo volver al asistente con adb; esta parte no se probó)"; fi

echo "== Androffice abre su pantalla principal con el modelo en el celular"
adb shell am force-stop $PACKAGE; sleep 1
adb shell monkey -p $PACKAGE -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1; sleep 12; tap_text "Skip"; sleep 8; shot androffice-principal; screen | grep -oE 'text="[^"]*AI[^"]*"' | head -5
[ -n "$(adb shell pidof $PACKAGE)" ] && ok "abre" || fail "se cerró al abrirse"
crashed && { fail "Androffice se cerró"; crash_trace; }
adb logcat -d | grep -iE "lowmemorykiller|FATAL EXCEPTION" | tail -5
adb logcat -d -s Assistant ModelStore | tail -12
[ $FAILED = 0 ] && echo "TODO BIEN" || echo "HAY FALLAS"
for f in "$OUT"/*; do case $f in *.png) convert "$f" -resize 40% -quality 60 "${f%.png}.jpg"; rm "$f";; esac; done
for f in "$OUT"/*.jpg; do echo "FOTO $(basename "$f" .jpg) $(base64 -w0 "$f")"; done
exit $FAILED
