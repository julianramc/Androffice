# Pictures of the tools at the side with invented documents, in Spanish, as on a phone of Colombia
adb shell cmd locale set-app-locales $PACKAGE --user current --locales es-CO
es_theme() { screen | grep -F "content-desc=\"Herramientas: $1\"" | grep -q 'selected="true"' || tap_desc "Herramientas: $1"; sleep 2; }
M=/src/.github/muestras
SIDE_TOOLS=yes
open_document $M/Propuesta.docx && {
    sleep 2; shot a1-documento-inicio
    for t in Insertar Página Notas Revisar Ver Archivo; do es_theme "$t"; shot "a2-documento-$(echo $t | tr 'áP' 'ap')"; done
    adb shell input keyevent BACK; sleep 1; shot a3-documento-leyendo
    adb shell input tap 400 900; sleep 3; shot a4-documento-escribiendo
    adb shell input keyevent BACK; sleep 2; shot a5-documento-riel
    adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; sleep 5
    shot a6-documento-acostado
    es_theme Insertar; shot a7-documento-acostado-abierto
    adb shell settings put system user_rotation 0; sleep 4
    adb shell am force-stop $PACKAGE
}
SIDE_TOOLS=yes
open_document $M/Ventas.xlsx && {
    sleep 2; shot b1-hoja-inicio
    for t in Fórmulas Datos Página Insertar; do es_theme "$t"; shot "b2-hoja-$(echo $t | tr 'áóFP' 'aofp')"; done
    adb shell input keyevent BACK; sleep 1; shot b3-hoja-riel
    adb shell am force-stop $PACKAGE
}
SIDE_TOOLS=yes
open_document $M/Presentacion.pptx && {
    sleep 2; shot c1-presentacion-inicio
    for t in Diseño Efectos Presentar; do es_theme "$t"; shot "c2-presentacion-$(echo $t | tr 'ñ' 'n')"; done
    adb shell am force-stop $PACKAGE
}
SIDE_TOOLS=yes
open_document $M/Cotizacion.pdf && {
    sleep 2; shot d1-pdf-inicio
    for t in Editar Firmar Páginas Convertir; do es_theme "$t"; shot "d2-pdf-$(echo $t | tr 'á ' 'a-')"; done
    adb shell am force-stop $PACKAGE
}
adb shell cmd locale set-app-locales $PACKAGE --user current --locales ""
