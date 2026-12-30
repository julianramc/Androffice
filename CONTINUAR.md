# Androffice: guía para continuar

Para la persona o el agente de IA que siga. Léela junto con `AGENTS.md` (raíz y el de cada submódulo).
Actualiza la sección "Estado" al terminar cada paso.

## Estado

- [x] Fase 1: nombre, icono, app ID `app.androffice.documents`, inicio local, nubes opcionales. Confirmada por el usuario.
- [x] Fase 2: Compartir / Abrir con, modo noche y sepia, pantalla encendida, compartir PDF. Confirmada por el usuario.
- [x] Fase 3: IA local sin internet. Terminada y probada en el emulador en modo avión. El usuario pidió avanzar sin reportar fallos.
- [ ] Fase 4, en partes:
  - [x] 4a: Herramientas PDF (unir, elegir páginas, fotos a PDF): módulo `feature_pdf_tools`, en el botón + de "En dispositivo".
  - [x] 4b: OCR sin internet: módulo `feature_ocr`, en el botón + de "En dispositivo", en Compartir de otras apps y en el menú ⋮ del editor.
    Hecha en la nube sin compilar (ver "Fase 4b: cómo quedó"): falta compilar, probar en el celular y la confirmación del usuario.
  - [x] 4c: tema negro AMOLED: el modo oscuro de la app y de los editores es negro puro (hecho en la fase 5, sin compilar).
  - [x] 4d: revisado el changelog de ONLYOFFICE 9.4 y 10.0: ninguna función es viable sin cambiar `core`/`sdkjs` (regla 2);
    por ejemplo "guardar como XLS" (10.0) no está en el `core` fijado (no tiene escritor de XLS). Ver "Fase 5: cómo quedó".
- [ ] Fase 5: escanear con la cámara a PDF buscable, buscar dentro de todos los documentos, firmar PDF, quitar la contraseña
  de un PDF (la que el usuario conoce) y convertir archivos. Hecha en la nube sin compilar (ver "Fase 5: cómo quedó"):
  falta compilar, probar en el celular y la confirmación del usuario.
- [ ] Fase 6: abrir y guardar en Google Drive, OneDrive y otras apps con el selector de archivos de Android, sin llaves
  ni registros (ver "Fase 6: cómo quedó"). Hecha en la nube: falta probar en el celular y la confirmación del usuario.
  La conexión dentro de la app (ver las carpetas de Drive y OneDrive) necesita llaves propias registradas por el usuario
  en Google Cloud y Microsoft Azure: queda para después.
- [ ] Fase 7: llevar la edición al nivel de un programa de PC. Va por subfases, una por una y con la confirmación del usuario
  entre una y otra (la lista, en "Fase 7: subfases").
  - [ ] Subfase 1, S Pen: escribir a mano en documentos, hojas, presentaciones y PDF sin que la pantalla detecte la mano
    (ver "Fase 7, subfase 1: cómo quedó"). Compilada en GitHub Actions: falta probarla con un S Pen de verdad y la
    confirmación del usuario.
  - [ ] Subfase 2, firma fija del APK: cada versión se instala encima de la anterior, sin perder datos (ver "Fase 7,
    subfase 2: cómo quedó"). El usuario ya guardó su contraseña en GitHub y pidió seguir (24 dic 2026).
  - [ ] Subfases 3, 4, 5, 8, 10 y 12, edición como en un computador: atajos, clic derecho y ventanas; enlaces, formatos
    copiados y ecuaciones; tablas y estilos; barra por pestañas; regla; dos documentos a la vez (ver "Fase 7, edición: cómo
    quedó"). El usuario pidió hacerlas de corrido con un solo APK al final. Falta que las pruebe en el celular y su
    confirmación.
  - [ ] Leer en voz alta y copiar y pegar con formato entre apps: lo eligió el 25 dic 2026 (ver "Fase 7, voz y portapapeles:
    cómo quedó"). Falta que lo pruebe en el celular y su confirmación.
  - [ ] Subfases 6 y 9, IA: el Bloque 2 completo de su plan, que eligió el 27 dic 2026 (ver "Fase 7, IA: cómo quedó"): GPU con
    respaldo al procesador, mejor búsqueda en el documento, elegir y cargar modelos, errores claros, el texto temporal que se
    borra y los cambios a la vista antes de aplicarlos. Falta que la pruebe en el celular, sobre todo la GPU.
  - [ ] Subfase 7, PDF: el Bloque 3 de su plan (ver "Fase 7, PDF: cómo quedó"). El 27 dic 2026 pidió seguir "con lo que falta", o
    sea este bloque y después el 4 (Releases). Falta que lo pruebe en el celular.
  - [ ] Subfase 11, Releases: el Bloque 4 de su plan (ver "Fase 7, Releases: cómo quedó"). Falta su sí para publicar el primero, y que
    decida si `main` se pone al día.
- [ ] Fase 8, el análisis profundo que mandó el 28 dic 2026: pidió hacerlo "todo de corrido", sin esperar entre etapas, con un APK por
  etapa (el análisis comparado con el código, en sus archivos). Etapas: 1 mejoras rápidas, 2 rediseño y nubes, 3 hojas, documentos y
  presentaciones, 4 IA y PDF avanzado.
  - [ ] Antes de la etapa 1, los arreglos de su primera prueba en el celular (ver "Fase 8, arreglos del PDF: cómo quedó"): "Editar
    texto" en un PDF volvía ilegible la página, salir de la app reemplazaba el PDF sin preguntar y el nombre del archivo no cabía
    arriba. Falta que los pruebe en su celular.
  - [ ] Etapa 1, mejoras rápidas (ver "Fase 8, etapa 1: cómo quedó"): colores de cada editor, lectura con toda la pantalla, mesa de
    páginas en Herramientas PDF, asistente, inicio con portadas y carpetas fijadas, y fórmulas en colores. Falta que la pruebe.
  - [ ] Segundo arreglo del PDF (ver "Fase 8, que el PDF no se quede cargando: cómo quedó"): el 28 dic avisó que al tocar "Editar
    texto" se quedaba cargando. Va en un APK aparte, encima de la etapa 1. Falta que lo pruebe.
  - [ ] Etapa 2, rediseño y nubes (ver "Fase 8, etapa 2: cómo quedó"): barra flotante, búsqueda de funciones, plantillas, apariencia,
    copia limpia, bóveda, etiquetas, pantallas anchas y arrastrar entre dos documentos. Falta que la pruebe.
  - [ ] Etapa 3, hojas, documentos y presentaciones (ver "Fase 8, etapa 3: cómo quedó"): datos y fórmulas en español, páginas,
    versiones, recortar y Markdown, animaciones, presentador y alinear. Falta que la pruebe.
  - [ ] Etapa 4, IA, dictado y PDF avanzado (ver "Fase 8, etapa 4: cómo quedó"): fórmulas, facturas y diapositivas con la IA, dictar,
    firmar con certificado, tachar datos y pasar escaneos y PDF a Word o Excel. Falta que la pruebe.
- [ ] Fase 9, Editor PDF nivel Adobe Acrobat Pro + Rediseño de espacio de trabajo, barras laterales e inteligencia local (ver "Fase 9:
  cómo quedó"): unificación de la edición PDF con fuentes incrustadas y respaldo híbrido sobre imagen (`editPageOverPicture`), paneles
  laterales desplegables en los editores (`SideToolsUi`) y en el PDF (`PdfNavDrawerUi`: páginas, índice y notas), modos continuos de
  resaltado/subrayado/tachado/nota adhesiva (`PdfMarkupController` + `PdfActiveModeBar`), llamadas con flecha, sellos dinámicos con autor y
  fecha, enlaces web/página, diseñador y probador de formularios AcroForm, marcas de agua y numeración Bates en un solo paso de deshacer,
  bibliografía APA 7 en documentos, y rediseño completo de la app principal con 5 pestañas (`Herramientas` en el centro), buscador de 17
  herramientas (`ToolsHubFragment`), barra lateral izquierda de navegación/creación y barra lateral derecha de Copiloto IA 100 % local y
  sugerencias contextuales (`MainSidebars`), más redacción libre y análisis directo de cualquier archivo en `AssistantActivity`. Compilada y
  verificada con pruebas unitarias locales: falta generar/instalar el APK en el celular y la confirmación del usuario.
- [ ] Fase 10, Word, Excel y PowerPoint en el celular (ver "Fase 10: cómo quedó"): cinta por pestañas y barra inferior con las
  herramientas de cada editor, barras laterales izquierdas e IA a un toque. Compilada y con pruebas unitarias; las pantallas se vieron en
  el emulador con datos inventados. Falta probarla con el motor y documentos de verdad (APK en el celular) y la confirmación del usuario.
- [ ] Un solo modelo de IA para todas las apps del celular (ver "Modelo compartido: cómo quedó"): lo pidió el 30 dic 2026. Falta que lo pruebe
  en su celular y su confirmación.

Todo está en la rama local `feat/androffice` de tres repositorios: la raíz, `documents-app-android` y `editors-android`.
La fase 4b está en las ramas `fase-4b` (raíz), `fase-4b-app` (`documents-app-android`) y `fase-4b-editores` (`editors-android`).
La fase 5 (encima de la 4b) está en las ramas `fase-5`, `fase-5-app` y `fase-5-editores`.
La fase 6 (encima de la 5) está en las ramas `fase-6`, `fase-6-app` y `fase-6-editores` (esta última igual a la de la fase 5).
La subfase 1 de la fase 7 (encima de la 6) está en las ramas `fase-7-spen`, `fase-7-spen-editores` (`editors-android`) y
`fase-7-spen-motor` (`editors-engine`, que hasta aquí era el de Euro-Office sin cambios); la app sigue en `fase-6-app`.
La subfase 2 (encima de la 1) solo cambia la raíz: rama `fase-7-firma`.
La edición (encima de la 2) está en las ramas `fase-7-edicion` (raíz), `fase-7-edicion-editores` (`editors-android`),
`fase-7-edicion-motor` (`editors-engine`) y `fase-7-edicion-app` (`documents-app-android`).
La voz y el portapapeles (encima de la edición) están en las ramas `fase-7-voz` (raíz), `fase-7-voz-editores` (`editors-android`)
y `fase-7-voz-motor` (`editors-engine`); la app sigue en `fase-7-edicion-app`.
La IA (encima de la voz) está en las ramas `fase-7-ia` (raíz), `fase-7-ia-app` (`documents-app-android`) y `fase-7-ia-editores`
(`editors-android`); el motor sigue en `fase-7-voz-motor`.
El PDF (encima de la IA) está en las ramas `fase-7-pdf` (raíz), `fase-7-pdf-app` (`documents-app-android`) y `fase-7-pdf-editores`
(`editors-android`); el motor sigue en `fase-7-voz-motor`.
Los Releases (encima del PDF) están en las ramas `fase-7-releases` (raíz) y `fase-7-releases-app` (`documents-app-android`); el editor
sigue en `fase-7-pdf-editores` y el motor en `fase-7-voz-motor`.
Los arreglos del PDF (encima de los Releases) están en las ramas `fase-8-arreglos` (raíz), `fase-8-arreglos-editores`
(`editors-android`) y `fase-8-arreglos-motor` (`editors-engine`); la app sigue en `fase-7-releases-app`.
La etapa 1 (encima de los arreglos) está en las ramas `fase-8-etapa-1` (raíz), `fase-8-etapa-1-app` (`documents-app-android`),
`fase-8-etapa-1-editores` (`editors-android`) y `fase-8-etapa-1-motor` (`editors-engine`).
El segundo arreglo del PDF (encima de la etapa 1) está en las ramas `fase-8-arreglo-pdf` (raíz), `fase-8-arreglo-pdf-app`
(`documents-app-android`), `fase-8-arreglo-pdf-editores` (`editors-android`) y `fase-8-arreglo-pdf-motor` (`editors-engine`).
La etapa 2 (encima de la 1) está en las ramas `fase-8-etapa-2` (raíz), `fase-8-etapa-2-app`, `fase-8-etapa-2-editores` y
`fase-8-etapa-2-motor`, en los mismos módulos.
La etapa 3 (encima de la 2) está en las ramas `fase-8-etapa-3` (raíz), `fase-8-etapa-3-app`, `fase-8-etapa-3-editores` y
`fase-8-etapa-3-motor`.
La etapa 4 (encima de la 3) está en las ramas `fase-8-etapa-4` (raíz), `fase-8-etapa-4-app`, `fase-8-etapa-4-editores` y
`fase-8-etapa-4-motor`.
La fase 9 (encima de la etapa 4) está en las ramas `fase-9` (raíz), `fase-9-app` (`documents-app-android`), `fase-9-editores`
(`editors-android`) y `fase-9-motor` (`editors-engine`). Unifica y completa lo que había quedado separado en `pruebas/pdf-*-4` y
`pruebas/paneles-6*` del 29 dic 2026.
La fase 10 (encima de la 9) está en las ramas `fase-10` (raíz), `fase-10-app`, `fase-10-editores` y `fase-10-motor` (esta última igual a
la de la fase 9: el motor no cambió).
El modelo compartido (encima de la fase 10) está en las ramas `modelo-compartido` (raíz) y `modelo-compartido-app` (`documents-app-android`); el
editor y el motor siguen en `fase-10-editores` y `fase-10-motor`.
Las ramas `fase-7-motor` y `pruebas/*` son ensayos del 24 dic 2026: no partir de ellas.
Publicado en https://github.com/julianramc/Androffice (público): la raíz en `main`, y los dos submódulos modificados en las ramas
`documents-app-android` y `editors-android` del mismo repositorio (ver `.gitmodules`).

## Lo que quiere el usuario

Funciones nuevas de ONLYOFFICE, IA local sin internet ni APIs de pago, leer PDF fácil, salir en Compartir,
Google Drive y OneDrive fáciles, y extras llamativos. `PLAN_DESARROLLO.md` lo escribió otra IA: sirve de
referencia, pero tiene datos sin verificar y estos objetivos mandan sobre él.

Trato: español sencillo, pasos exactos, sin preguntas obvias.

## Reglas obligatorias

1. No ejecutar `git push`, ni abrir PR o issues, salvo que el usuario lo pida. Nunca a los repositorios de Euro-Office (`origin`).
   El 24 dic 2026 aceptó que se suban ramas nuevas a su propio repositorio, sin tocar las que ya existen, para compilar el APK.
2. No modificar `core`, `core-fonts`, `sdkjs`, `sdkjs-forms`, `dictionaries` ni `document-templates`, ni cambiar sus versiones.
   El motor (`core`/`sdkjs`) solo si es imprescindible y el usuario lo aprueba antes.
3. No renombrar clases, extras ni códigos de `EditorsContract.kt`. Agregar sí, en los dos repositorios a la vez.
4. Todo texto visible va en inglés y español:
   - app: `documents-app-android/app_manager/appmanager/src/main/res/values{,-es}/translatable.xml`
   - editor: `editors-android/libresources/src/main/res/values{,-es}/strings.xml`
5. Primero la prueba que falla, luego el código. La lógica va en clases puras, sin Android.
6. Commits Conventional Commits, con la línea `Assisted-by: AGENTE:MODELO` (por ejemplo `Assisted-by: Antigravity:gemini-3-pro`,
   con el modelo realmente usado). Nunca `Signed-off-by`.
   Orden: primero cada submódulo, al final la raíz (`git add documents-app-android editors-android`).
7. Iconos nuevos: Material Icons con comentario de licencia y entrada en `editors-android/REUSE.toml`. `reuse lint` debe pasar.
8. Al terminar cada fase: pruebas, APK, resumen corto y **esperar la confirmación del usuario**.
9. Nunca borrar `build/out` ni ejecutar `git clean` o `git submodule update`: se perdería trabajo local.

## Compilar y probar (sin Docker, en Git Bash)

```sh
build/scripts/local-prepare.sh     # solo si falta build/out (en el PC del usuario ya está hecho)
build/scripts/local-gradle.sh :core:testDebugUnitTest :libtoolkit:testDebugUnitTest :libgeditors:testDebugUnitTest :libeditors:testDebugUnitTest :appmanager:testDebugUnitTest :feature_local_ai:testDebugUnitTest :feature_pdf_tools:testDebugUnitTest :feature_ocr:testDebugUnitTest :feature_search:testDebugUnitTest :feature_convert:testDebugUnitTest :feature_home:testDebugUnitTest :appmanager:assembleDebug
```

- APK para el celular: `documents-app-android/app_manager/appmanager/build/outputs/apk/debug/androffice-*-arm64-v8a-debug.apk`.
  Se entrega copiado en la carpeta Descargas como `Androffice-faseN.apk`. Se instala encima, sin desinstalar.
- Sin el PC: en GitHub, Actions > CI > Run workflow con la rama de la raíz. El APK queda en el artefacto `apk` (un .zip con el
  de `arm64-v8a`, para el celular, y el de `x86_64`). Si el repositorio tiene el secreto `ANDROFFICE_SIGNING_PASSWORD`, sale con
  la firma fija y se instala encima del anterior. Si no, el archivo termina en `-sin-firma-fija.apk` y hay que desinstalar
  antes, como con cualquier APK hecho antes de la subfase 2 o en este PC. Al desinstalar se borra la memoria privada de la app,
  y ahí están también los documentos de "En dispositivo" si la app no tiene el permiso de todos los archivos: con ese
  permiso pasan a la carpeta `Androffice` del celular (`LocalContentTools.createRootDir`), que no se borra.
- El DNS de este PC falla a ratos: reintentar, no cambiar configuraciones.
- Tras cambiar un valor de `gradle.properties`, limpiar los módulos que lo usan: quedaban constantes viejas.
- Emulador: `%LOCALAPPDATA%\Android\Sdk\emulator\emulator.exe -avd androffice -no-window -gpu swiftshader_indirect -port 5580`
  (usar el APK `x86_64`). Para abrir archivos con `adb shell am start`, hacer antes `adb unroot`: root no puede ceder permisos.

## Dónde está cada cosa

- `IncomingFileActivity.kt` (app): recibe Compartir y Abrir con. `IncomingFile.kt` (libtoolkit): reconoce y protege archivos.
- `BaseEditorActivity.kt` y `FileUi.kt` (`editors-android/libgeditors`): pantalla del editor y su menú ⋮ (`moreItems`).
- Texto del documento: `PagedDocument.textBlocks(page)`, `EditorDocument.copy()` (selección) y `EditorDocument.paste(texto)`,
  siempre en `EditorEngine.dispatcher`.
- Ajustes: `appmanager/.../ui/fragments/main/settings/AppSettingsScreen.kt` y `AppSettingsFragment.kt`.

## Fase 3: cómo quedó

**Librería:** `com.google.mediapipe:tasks-genai:0.10.35` (Apache-2.0, API Java, trae arm64-v8a y x86_64).
No usar `litertlm-android` 0.21.0: depende de Kotlin 2.4 y el proyecto compila con Kotlin 2.0.0.

**Modelos** (Hugging Face `litert-community`, Apache-2.0, sin cuenta; URL
`https://huggingface.co/litert-community/<repo>/resolve/<commit>/<archivo>`):

| Nombre | Repo y commit | Archivo | Bytes | SHA-256 |
|---|---|---|---|---|
| Ligero | `Qwen2.5-0.5B-Instruct` `49bfd323c25c9dae2118906e1f3ffd16e0729b13` | `Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task` | 546660344 | `e608953f169aeb1bd7b9155fec2559825e08453fc209b84eda3a781ed0452fd2` |
| Recomendado | `Qwen2.5-1.5B-Instruct` `60257f9f1d00ca1f24cc5ce3b829b4139be1ca2b` | `Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task` | 1598556720 | `82968d0a6c3872cf016fdbcfc591571605f4c7fd2b0f64d2533df502cc6596b3` |

`ekv1280`/`ekv4096` es el máximo de tokens, entrada más respuesta.

**Arquitectura:** módulo Gradle `:feature_local_ai` en `documents-app-android/app_manager/feature_local_ai`. La fase 7 cambió la
búsqueda, la elección del modelo y los errores: ver "Fase 7, IA: cómo quedó".

1. `AiModel`: catálogo de la tabla. `ModelStore`: descarga con `DownloadManager` a `getExternalFilesDir("models")/<archivo>.part`,
   verifica tamaño y SHA-256, y solo entonces renombra. Borrar, cancelar, aviso de Wi-Fi y de espacio libre.
2. `DocumentChunks`: parte el texto para que quepa en el modelo. `Prompts`: resumir, preguntar, corregir, traducir.
   Documentos largos: resumir por partes y luego resumir los resúmenes; para preguntas, elegir las partes con más palabras en común.
3. `AssistantActivity`: la pantalla del asistente. Desde la fase 7 el modelo trabaja en `ModelService`, en el proceso aparte `:ai`:
   si agota la memoria, el editor y los cambios sin guardar no se caen. El texto llega en un archivo de la caché (no en el Intent:
   límite de 1 MB) y vuelve como resultado.
4. `ModelsActivity`: administrador de modelos, desde Ajustes > IA local y desde el asistente si no hay modelo.
5. Editor: opción "Asistente IA" en el menú ⋮. Envía la selección, o todo el documento si no hay; al volver, inserta con `paste()`
   solo si el usuario tocó "Insertar" y el documento se está editando.

**Lo aprendido (no deshacer):**

- Los modelos traen mal codificadas las letras sueltas (`ó` es `Ã³`). `TokenizerLetters` lo corrige al entrar y al salir.
- La orden va al final del mensaje, en partes cortas, y al corregir se nombra el idioma del texto (`TextLanguage`).
- El motor no da el texto de los PDF (`eoEngine.textBlocks` está vacío en `pdf.js`): se lee del archivo con `EditorEngine.openDrawingFile`.
  Por eso no incluye lo agregado sin guardar ni el texto de PDF escaneados (eso es el OCR de la fase 4).
- En hojas de cálculo trabaja solo con las celdas seleccionadas, y el resultado solo se copia.
- Memoria medida: 1 GB con el modelo Ligero y 2,5 GB con el Recomendado. Al cerrar el asistente se libera.

## Fase 4: cómo empezar

1. Verificar en el changelog oficial de ONLYOFFICE (github.com/ONLYOFFICE/DocumentServer, `CHANGELOG.md`) qué trae 9.4 y 10.0.
   No fiarse de la lista de `PLAN_DESARROLLO.md`.
2. Ver qué comandos `eoEngine.*` ya existen en `editors-engine` y proponer al usuario una lista corta.
3. OCR sin internet: hecho en la fase 4b (abajo).
4. Tema AMOLED: hecho en la fase 5. Los colores están en `values-night/colors.xml` (XML) y en `libcompose` (`ManagerNightColors`). El bloqueo con código y huella ya existe en la app: revisarlo antes de rehacerlo.

## Fase 4b: cómo quedó

**Librería:** `com.google.mlkit:text-recognition:16.0.1`, con el modelo de letras latinas dentro de la app (unos 4 MB por ABI),
sin Google Play services. No es software libre (ML Kit Terms of Service): está en `licenses.html`. El texto no sale del celular;
ML Kit sí puede enviar a Google estadísticas anónimas de uso cuando hay internet.

**Arquitectura:** módulo Gradle `:feature_ocr` en `documents-app-android/app_manager/feature_ocr`.

1. Lógica pura con pruebas en `lib.ocr.text`: `ReadingOrder` ordena las líneas como se leen (columnas una tras otra, filas de
   arriba abajo, párrafos por el espacio, une palabras cortadas con guion; un precio lejos a la derecha no es una columna),
   `Pages` (qué página de un PDF se lee de su imagen: menos de 20 letras o números; unir páginas; reconocer un PDF por `%PDF-`)
   y `PictureSize` (páginas a 300 dpi, máximo 4000 px por lado y 12 Mpx; fotos grandes con `inSampleSize`).
2. `lib.ocr.engine` (necesita un dispositivo, fuera de la cobertura del CI): `TextReader` (ML Kit), `PdfPages` (texto con
   PDFBox, imagen de la página con `PdfRenderer`) y `Pictures` (fotos al derecho según el EXIF).
3. `OcrActivity`: no exportada. El alias exportado `OcrShareActivity` la pone en Compartir para fotos y PDF; solo los intents de
   la propia app pueden pasar rutas (`KEY_OCR_FILE`, `KEY_OCR_RESULT_FILE` de `EditorsContract`). Copiar, compartir como .txt,
   guardar como .txt, "Preguntar a la IA" (abre `AssistantActivity` con el texto) e "Insertar" si la abrió el editor.
4. Editor (`BaseEditorActivity`): en el menú ⋮, "Leer texto de páginas escaneadas" en un PDF (`OcrSource.pdf`) e "Insertar
   texto de una foto" al escribir un documento o presentación. Si el Asistente IA no encuentra texto en un PDF, abre el OCR.

**Límites:** PDF con contraseña no (`PdfRenderer` no las abre). Se lee el PDF como se abrió o guardó, sin lo dibujado sin guardar.
Solo letras latinas (para otras haría falta otro modelo de ML Kit).

## Fase 5: cómo quedó

Todo sin internet, en el botón + de "En dispositivo". Sin librerías nuevas: PDFBox-Android, ML Kit (de la 4b), SQLite y
`androidx.documentfile`, que ya estaban.

1. **Escanear documentos** (`feature_ocr`, `lib.ocr.scan`): foto con la cámara del sistema (pide el permiso de cámara, que la
   app ya declara) o de la galería. `EdgeFinder` encuentra la hoja (umbral de Otsu y la mayor parte clara, en una copia de
   320 px); `CornersScreen` deja arrastrar las esquinas; `ScanPictures` endereza con `Matrix.setPolyToPoly` y aplica el
   aspecto (Documento, Gris, Color). `ScanPdf` guarda cada página como JPEG de hasta 2500 px y escribe encima, invisible
   (`RenderingMode.NEITHER`, Helvetica, `WinAnsi` cambia por "?" lo que no puede escribir), cada línea leída por ML Kit en su
   lugar (`TextLayer`): el PDF se puede buscar y copiar. `OfflineText` es la entrada pública al OCR para otros módulos.
2. **Buscar en documentos** (`feature_search`): índice FTS4 de SQLite en la memoria privada de la app (`SearchIndex`).
   Lee docx, xlsx, pptx y OpenDocument desde su XML (`OfficeText`, sin los editores), PDF con PDFBox y txt/csv/md.
   Mayúsculas y tildes no importan (`Folding`). Solo relee lo nuevo o cambiado (`IndexPlan`). Recorre la carpeta de la app,
   o todo el almacenamiento si la app tiene permiso de todos los archivos, sin carpetas ocultas ni `Android`. Con la casilla
   "Leer también fotos y páginas escaneadas" usa el OCR; las fotos solo de Documentos, Descargas y la carpeta de la app.
3. **Firmar PDF** (`feature_pdf_tools`, `lib.pdftools.sign`, desde "Herramientas PDF"): la firma se dibuja una vez y queda en
   `filesDir/signature.png`. Se arrastra y se cambia de tamaño sobre la página (dibujada con `PdfRenderer`), en varias
   páginas. `SignatureBox.placement` calcula la matriz para páginas giradas (`/Rotate`) y con caja de recorte. Es una firma
   dibujada, no un certificado digital.
4. **Quitar la contraseña de un PDF** (`lib.pdftools.unlock`, desde "Herramientas PDF"): solo con la contraseña que el
   usuario conoce; no adivina. Con la del autor quita todo; con la de abrir, la copia abre sin contraseña y conserva los
   límites del autor (imprimir, copiar), con una contraseña de autor al azar; si abre sin contraseña pero tiene límites, pide
   la del autor (`UnlockPlan`). Las pruebas de `PdfUnlocker` usan PDFBox-Android de verdad.
5. **Convertir un archivo** (`feature_convert`): documentos, hojas y presentaciones con los editores: la app abre el editor
   con `EditorsContract.KEY_CONVERT_TO` y `KEY_CONVERT_RESULT_FILE`; el editor (`BaseEditorActivity.convertAndClose`) lo
   guarda como en "Guardar como" y se cierra. PDF a Word (solo el texto, `DocxWriter`, con OCR de las páginas escaneadas), a
   texto y a imágenes JPG (una por página, en la carpeta que el usuario elige).
6. **AMOLED**: el modo oscuro es negro puro (fondo `#000000`, superficies `#161616`) en la app, en Compose y en los editores.

**4d (ONLYOFFICE 9.4/10.0):** revisado `CHANGELOG.md` de ONLYOFFICE/DocumentServer el 19 dic 2026. Lo nuevo de 10.0 es de
`sdkjs`/`core` o de la interfaz web (gráficos con tabla de datos, modos de vista de presentaciones, redactar PDF, formularios
por roles...), y "guardar en XLS" necesita un escritor de XLS que el `core` fijado no tiene. Nada se pudo hacer sin la regla 2.

**Pruebas:** hay 65 pruebas nuevas (escáner 20, búsqueda 18, firma y contraseña 13 + 5 de `PdfUnlocker`,
conversión 9), que pasaron en la nube con Kotlin 2.0 en JVM. `ScanPdf`, `PdfUnlocker` y `PdfSigner` también se probaron
con Apache PDFBox de escritorio (misma API). No se pudo compilar el APK ni correr las pruebas de Android: la red de la nube
bloquea `dl.google.com`.

**Límites:** el escáner encuentra mal la hoja si el fondo es tan claro como el papel (se ajustan las esquinas a mano). PDF
a Word lleva solo el texto. Un CSV guarda una sola hoja. Firmar un PDF con contraseña pide quitarla antes.

## Fase 6: cómo quedó

Google Drive y OneDrive sin llaves: el código heredado de ONLYOFFICE para conectarlos dentro de la app necesita las llaves
OAuth de `eurooffice-keystore.properties`, que esta versión no tiene. No se tocó. En su lugar se usa el selector de
archivos de Android (Storage Access Framework): las apps de Drive y OneDrive instaladas muestran ahí sus archivos.

1. **Abrir** (`CloudFilePicker`, `appmanager/.../ui/fragments/main`): en el botón + de "En dispositivo", "Abrir desde
   Google Drive o OneDrive" (y en la pestaña de nubes, como antes). Si ya se abrieron documentos, primero muestra la lista
   de recientes con su nube ("Informe.docx · Google Drive"); "Elegir archivo" abre el selector. El documento se abre con
   `IncomingFileActivity` (la de Compartir / Abrir con, fase 2): si la nube deja escribir, el editor guarda en el mismo
   archivo de Drive/OneDrive; si no, al cerrar pregunta dónde guardar.
2. **Recientes** (`CloudRecents`): la app conserva el permiso de cada documento elegido (`takePersistableUriPermission`,
   lectura y escritura si la nube lo permite) mientras está en la lista (máximo 20) y lo devuelve al salir de ella, porque
   Android limita cuántos guarda una app. Lista en `SharedPreferences` `cloud_documents`. La lógica pura (orden, máximo,
   guardar y leer la lista, qué nube es por la `authority`) está en `RecentCloudFiles` y `CloudDocuments` (libtoolkit),
   con 13 pruebas en `CloudDocumentsTest`.
3. **Documentos propios de Google** (Docs, Sheets, Slides): no tienen archivo; el selector los da como "virtuales".
   `IncomingFileActivity` los pide en otro formato (`CloudDocuments.exportType`: Word, Excel, PowerPoint, OpenDocument, PDF...)
   y los abre como copia: al guardar pregunta dónde, porque no se puede escribir encima de un Google Doc.
4. **Guardar una copia** (`ExplorerContextItem.SaveCopy`): en el menú de un archivo de "En dispositivo", "Guardar una copia
   en Drive u otra app" abre el selector para crear el archivo (`ACTION_CREATE_DOCUMENT`) y la copia queda en recientes.
   Desde el editor, "Guardar como" de un documento abierto desde la nube ya preguntaba dónde guardar (fase 2).

**Límites:** hace falta la app de Google Drive o de OneDrive instalada y con la cuenta abierta. No se ven las carpetas de la
nube dentro de Androffice (eso es la conexión con llaves). Sin internet, Drive y OneDrive solo dan lo que tengan guardado
sin conexión. Si la nube no deja escribir en un archivo, se guarda como archivo nuevo.

## Fase 7: subfases

Orden propuesto al usuario el 24 dic 2026, con lo que ya existe y lo que falta de su plan. Confirmó la 1, la 2 y las de
edición (3, 4, 5, 8, 10 y 12). La letra a mano convertida en texto (ML Kit de Google) la decide él: no está integrada.
Nada de esto obliga a tocar `core` ni `sdkjs`; lo que pide órdenes nuevas (`eoEngine.*`) va en `editors-engine`.

1. S Pen en los cuatro editores. 2. Firma fija del APK. 3. Atajos de teclado, clic derecho, ventanas, negro AMOLED y botón
de OCR. 4. Enlaces, copiar formato y ecuaciones. 5. Tablas, estilos e índice. 6. IA: buscar en el documento, errores y archivo
temporal. 7. Herramientas PDF. 8. Barra por pestañas. 9. IA: elegir modelo, importar, ver cambios y GPU. 10. Regla.
11. Releases automáticos. 12. Dos documentos a la vez.

## Fase 7, subfase 1: cómo quedó (S Pen)

**Lo que hace:** al arrastrar el lápiz sobre la página se escribe, sin elegir nada antes. La barra de lápices toma el lugar de
la de herramientas: lápiz, resaltador, borrador, cuatro colores, todos los colores, grosor, "Dibujar con el dedo" y terminar.
El botón del S Pen borra mientras se escribe; fuera de la escritura selecciona texto o celdas. Si el lápiz se queda quieto al
final del trazo, sale una línea recta o una figura limpia. Con el lápiz cerca, la mano no dibuja, no mueve la página ni toca
los botones; los dedos vuelven a servir cuando el lápiz se aleja. Un dedo dibuja solo si nunca se ha usado un lápiz, o si se
elige en la barra.

**Arquitectura** (`editors-android/libgeditors/.../gbase/ink`):

1. `PalmGuard` (pura, con pruebas): qué dedos cuentan según el lápiz (toca, está encima, se acaba de ir) y el tamaño del
   contacto. `PenFilter` la aplica a toda la ventana desde `dispatchTouchEvent` de `BaseEditorActivity`, y convierte las
   acciones propias de Samsung con el botón del S Pen (211 a 214) en las normales de Android.
   Si el sistema le quita el toque al lápiz porque llegó la mano, lo ya escrito se queda (`PalmGuard.keepsCancelled`).
2. `InkInput`: dibuja el trazo encima de la página mientras se escribe y lo entrega completo al levantar el lápiz, para que la
   línea no se atrase. El trazo se quita de encima cuando la página ya lo trae dibujado. `DocumentView` y `SheetView` lo usan.
   `InkPace` (pura, con pruebas) decide cuándo se vuelven a dibujar las páginas, y hace esperar la salida del editor hasta que
   el documento tenga todo lo escrito.
3. `StrokeFitter` (puntos a curvas suaves), `ShapeGuess` (figuras limpias) e `InkGeometry` (distancias): puras, con pruebas.
4. `InkUi`: la barra. Guarda el color, el grosor y si el dedo dibuja en `SharedPreferences` `editor_ink`.
   `TapOrder` (pura, con pruebas): lo que se toca en la barra justo antes de apoyar el lápiz cuenta para ese trazo, aunque
   Android entregue el toque después.
5. Motor (`editors-engine/src/engine.js` y `src/pdf.js`): `eoEngine.addInk` y `eoEngine.eraseInk`. En Word, Excel y PowerPoint
   un trazo es una forma libre como las del lápiz de `sdkjs`; en PDF, una anotación de tinta: se ven en otros programas.

**`.gitmodules`:** `editors-engine` apunta ahora al repositorio del usuario, porque su motor ya tiene cambios. En el PC, después
de bajar la rama: `git submodule sync editors-engine`, y dentro de `editors-engine`, `git fetch origin fase-7-edicion-motor` y
`git checkout` del commit que fija la raíz (`git ls-tree HEAD editors-engine`). No usar `git submodule update` (regla 9).

**Pruebas:** 28 de lógica en `ink/*Test.kt`, cuatro del motor (`docs-ink`, `slides-ink`, `cells-ink`, `pdf-ink`, cada una vuelve
a abrir lo guardado) y cuatro en pantalla con un lápiz simulado en el emulador (`build/tests/ui/*-ink.sh`).

**Límites:** el grosor no cambia con la presión. En la vista móvil (texto corrido) escribir pasa a la vista de páginas, porque los
trazos tienen un lugar en la página. El borrador quita trazos enteros, no pedazos. En los formularios PDF hechos con ONLYOFFICE
no se escribe a mano: solo se llenan sus campos (en los demás PDF sí). Un emulador no tiene la mano ni el botón del S Pen de
verdad: eso solo se prueba en el celular.

## Fase 7, subfase 2: cómo quedó (firma fija)

Android solo actualiza una app con otra que tenga el mismo certificado. La compilación con Docker inventaba una llave cada vez.

1. **La llave es una contraseña** (`build/scripts/signing_key.py`, solo la librería estándar de Python): con scrypt (1 GB de
   memoria, unos segundos) sale siempre la misma llave P-256 y el mismo certificado. No hay archivo de llave que guardar ni
   nada secreto en el repositorio. **No cambiar nada de lo que calcula**: las versiones ya instaladas no se podrían actualizar
   (`test_it_never_changes` lo vigila).
2. **La firma** (`build/scripts/sign-apk.sh`) es un paso aparte, después de compilar, con el `apksigner` de Android: la llave no
   pasa por Docker, Gradle, la caché ni los registros, y se borra al terminar. En `ci.yml`, solo dos pasos del trabajo `apk` ven
   el secreto: uno revisa la contraseña antes de compilar y otro firma.
3. **Sin el secreto** (o en un PR de un fork) el APK se compila igual, con la firma temporal: lo dicen su nombre
   (`-sin-firma-fija.apk`), un aviso y el resumen de la corrida. Con una contraseña fácil (menos de 20 caracteres o de 10
   distintos) la corrida se detiene antes de compilar.
4. **En el PC**: `build/scripts/sign-apk.sh archivo.apk` pide la contraseña y firma igual que GitHub.
5. **El certificado** de la contraseña del usuario está en `build/signing-certificate.sha256` (es público, viene en cada APK).
   Con otra contraseña la corrida se detiene, en vez de dar un APK que no se instala encima. Solo cambiarlo si el usuario
   perdió la contraseña y acepta desinstalar una vez.
6. Una corrida lanzada antes de guardar el secreto no lo ve, aunque firme después: tras cambiarlo, lanzar una nueva.

**Lo que hay que saber:** la contraseña es la llave. Quien la tenga o la adivine puede firmar una actualización falsa, y cualquiera
puede probar contraseñas contra un APK publicado; por eso debe ser larga. GitHub no la vuelve a mostrar: el usuario la guarda en su
gestor de contraseñas. Si se pierde pero sigue en GitHub, todo sigue funcionando. Si se pierde y se borra de GitHub, la siguiente
versión tendrá otra firma y habrá que desinstalar una vez más. Nunca pedirla ni escribirla en un chat, un commit o un registro.

**Pruebas:** `python3 -m unittest discover -s build/tests/scripts` (10 pruebas: los valores oficiales de RFC 6979, `openssl` y el
guion de firma), también en CI. En un emulador con Android 14, un APK se instaló encima del de otra compilación, firmados los
dos con la contraseña del usuario: los datos siguieron, la app abrió y un APK con otra firma fue rechazado. Primer APK con la
firma fija: corrida 51708890694 de CI, commit `c296bd545`.

## Fase 7, edición: cómo quedó (subfases 3, 4, 5, 8, 10 y 12)

Todo se hizo sin tocar `core`, `sdkjs` ni los demás módulos vedados: las órdenes nuevas (`eoEngine.*`) están en
`editors-engine/src`, cada una con su prueba, que guarda y vuelve a abrir el archivo.

**3. Atajos, clic derecho y ventanas**

1. Al girar, partir la pantalla, pasar a modo oscuro o cambiar la densidad ya no se pierde lo que no se ha guardado ni
   deshacer: antes el documento se volvía a leer del archivo. `window/OpenEditor.kt` lleva el documento abierto de una actividad
   a la que la reemplaza (`Handover`, pura, con pruebas), y la mayoría de los tamaños solo se vuelven a acomodar. En hojas
   también se guarda la celda a medio escribir.
2. Atajos (`keyboard/Keys.kt`, y `eoEngine.keyDown` en el motor): los del plan (`Ctrl+H`, `Ctrl+K`, `Ctrl+Enter`, `Ctrl+Shift+V`,
   `Ctrl+Shift+C`, `Ctrl+Alt+1/2/3`, `Ctrl+Shift+L`, `Ctrl+]` y `Ctrl+[`, zoom con Ctrl y la rueda), los de siempre en Word y, en
   hojas, los de Excel (flechas y Tab al escribir, F2, Ctrl+flechas, Ctrl+D, Ctrl+R, Ctrl+;). Lo que se teclea enseguida de una
   flecha, Tab o Enter ya es de la celda siguiente, aunque el motor no haya respondido (`tools/CellBar.kt`, pura, con pruebas).
   El primer Escape descarta lo escrito en la celda: el teclado de pantalla se lo quedaba para cerrarse (`views/CellText.kt`).
3. Clic derecho o la tecla de menú (`menu/ContextMenu.kt`): cortar, copiar, pegar, pegar solo el texto, sugerencias de
   ortografía, copiar formato, enlace, comentario y lo de tablas, imágenes o celdas, según dónde se toca.
4. Página "Negro" en los colores de página (`PageColors.kt`, `darkest = 0f`), y el botón del OCR en el aviso del asistente
   cuando el PDF es escaneado.

**4. Enlaces, formatos copiados, ecuaciones y símbolos** (`EditingToolsUi.kt`, `tools/*`)

1. Enlaces en texto, imágenes y celdas: poner, cambiar, quitar y abrir. `LinkAddress` arregla la dirección escrita.
2. Copiar formato: se toca la brocha y se selecciona dónde pegarlo; si se deja oprimida, sigue para varios sitios.
3. Pegar solo el texto, mayúsculas y minúsculas, símbolos, y ecuaciones propias de Word escritas en una línea o en LaTeX, con
   ejemplos listos. Se vuelven a editar al tocarlas.
4. Imágenes: tamaño exacto, giro, reflejo, posición con el texto y título numerado.
5. Hojas: ordenar, filtrar por valores y suma, promedio, conteo, máximo y mínimo con un toque.

**5. Tablas, estilos e índice** (`page/TableGrips.kt`, `StylePanel.kt`)

1. Los bordes de las tablas se arrastran con el dedo o el ratón, con la medida en centímetros.
2. Panel de tabla: ancho y alto, repartir por igual, dividir y unir celdas, repetir el encabezado en cada página, franjas,
   relleno y bordes.
3. Cambiar un estilo cambia todos sus párrafos: a mano, "como el texto del cursor" o como estilo nuevo.
4. Con el cursor en el índice sale el botón para actualizarlo. Texto justificado.

**8. Barra por pestañas** (`ribbon/Ribbon.kt`, pura, con pruebas; `RibbonUi.kt`): en ventanas de 840 dp o más (tableta, DeX,
celular plegable abierto), Inicio, Insertar, Diseño y Revisar, y Datos en hojas, arriba y en vez de la barra de abajo. Tocar la
pestaña abierta esconde sus herramientas. En el celular todo sigue abajo.

**10. Regla** (`page/RulerModel.kt`, pura, con pruebas; `RulerView.kt`): horizontal siempre y vertical en ventanas grandes, con los
márgenes de la página, las sangrías y los tabuladores. Se mueven de a cuarto de centímetro con una línea sobre la página.
Un toque pone un tabulador, otro toque elige su tipo y arrastrarlo hacia abajo lo quita. No sale en la vista móvil.

**12. Dos documentos a la vez**

1. El motor tiene un solo documento por proceso y borra su carpeta temporal al abrir otro. Por eso la segunda ventana corre en
   otro proceso (`android:process=":second"` en las actividades `DocsSecondActivity`, `CellsSecondActivity`, `SlidesSecondActivity`
   y `PdfSecondActivity`), con su propia carpeta temporal (`getCacheDir` de `BaseEditorActivity`).
2. `EditorWindows.kt` (libtoolkit, con pruebas) reparte las ventanas: cada una tiene el candado de un archivo mientras tiene un
   documento, y Android lo suelta si el proceso se cierra por lo que sea. El mismo documento no se abre dos veces, y un tercero
   avisa que hay que cerrar uno. Antes, abrir otro documento desde otra app con uno ya abierto le borraba los temporales al
   primero: eso también quedó arreglado.
3. "Abrir otro al lado" en el menú del editor pide el archivo y lo abre en la otra mitad de la pantalla
   (`EditorsContract.ACTION_OPEN_BESIDE`, que recibe `IncomingFileActivity`).

**En el PC**, después de bajar la rama `fase-7-edicion` de la raíz: `git submodule sync editors-engine` y, dentro de
`editors-engine`, `editors-android` y `documents-app-android`, `git fetch` de la rama nueva (arriba, en "Estado") desde el
repositorio del usuario y `git checkout` del commit que fija la raíz (`git ls-tree HEAD <carpeta>`). No usar
`git submodule update` (regla 9).

**Pruebas:** de lógica en `keyboard`, `menu`, `tools`, `page`, `ribbon`, `window` y `EditorWindowsTest`; del motor en
`editors-engine/tests`; en pantalla, en el emulador, `build/tests/ui/{docs,cells}-{window,keyboard,ribbon}.sh`, `docs-tables.sh`,
`docs-tools.sh`, `cells-data.sh` y `windows-two.sh`. Todas pasaron en la corrida 51752385677 de CI, commit `0b72e41db`, que es la
del APK entregado.

**Límites:**

- Un archivo del celular se reconoce como el mismo por cualquier camino. Uno de la nube, solo si se abre dos veces por el mismo.
- La memoria se reparte: dos documentos grandes a la vez pueden hacer que Android cierre el que no se ve.
- El clic derecho, la pantalla partida y la suavidad con el dedo solo se han probado en un emulador.

## Fase 7, voz y portapapeles: cómo quedó

Todo sin internet y sin tocar los módulos vedados. No usa llaves ni servicios: la voz es la del celular.

**Leer en voz alta** (`speech/`, puro y con pruebas; `ui/speech/`, lo de Android)

1. Se empieza desde el menú del documento, la pestaña Revisar, el menú de lo seleccionado, el clic derecho o `Ctrl+Alt+Espacio`.
   Lee desde el cursor o la selección; si no hay, desde lo que se ve. En hojas lee por filas, desde la celda activa, o solo las
   celdas seleccionadas.
2. `Reading.kt` da el orden (frase por frase, por páginas, hacia adelante y hacia atrás) y `Player.kt` lo va diciendo: la frase
   que sigue ya espera en la cola de la voz, y al pausar retoma en la palabra donde iba. `Sentences.kt` parte el texto en frases
   sin cortar en "Dr.", "No. 5" o "EE. UU.". `PageParagraphs.kt` junta los renglones de los PDF, une las palabras cortadas con
   guion y salta los números de página y los encabezados repetidos.
3. El motor da el texto y el lugar de cada parte sin mover el cursor (`eoEngine.speechBlocks`, `speechAreas`, `speechStart`,
   `speechPage`; en hojas, `speechRows` y `speechRange`). La frase se marca en amarillo y la palabra en naranja, y la vista la
   sigue mientras la persona no se vaya a otra parte.
4. `SpokenLanguage.kt` reconoce el idioma por el texto, y `Voices.kt` elige una voz de ese idioma que no necesite internet. Si no
   hay, avisa y lleva a los ajustes de voz del celular. La velocidad y la voz elegida se recuerdan.
5. `ReadAloudService` (y `ReadAloudSecondService`, para la segunda ventana) sigue leyendo con la pantalla apagada o con otra app
   al frente, con botones en la notificación, la pantalla de bloqueo y los audífonos. Se pausa con las llamadas y al
   desconectar los audífonos. Android manda los botones de los audífonos a la app que suena, y la que suena es la voz del
   celular: por eso el servicio toca un silencio propio mientras lee.

**Copiar y pegar con formato** (`editors-engine/src/html.js`; `clipboard/`, puro y con pruebas; `ui/clipboard/EditorClipboard.kt`)

1. Lo copiado va al portapapeles de Android como texto y como HTML con sus imágenes adentro. Lo copiado entre las dos ventanas
   de Androffice usa además el formato propio de sdkjs, que no pierde nada (`CopyStore.kt` lo guarda con sus imágenes en la
   carpeta temporal de la app).
2. Lo que se copia en otra app se pega con negritas, colores, tamaños, listas, tablas, enlaces e imágenes. sdkjs lee el HTML de
   los elementos de una página, que el motor no tiene: `html.js` se los arma. Una imagen sola también se pega.
3. "Pegar solo el texto" sigue igual. El HTML no ejecuta nada: se quitan los programas, los marcos y las imágenes por dirección.

**En el PC**, igual que en la edición: bajar la rama `fase-7-voz` de la raíz, `git submodule sync editors-engine` y, en
`editors-engine` y `editors-android`, `git fetch` de su rama nueva y `git checkout` del commit que fija la raíz. No usar
`git submodule update` (regla 9).

**Pruebas:** de lógica en `speech`, `clipboard`, `menu` y `keyboard`; del motor, `html-reading.js`, `*-paste-html.js` y
`*-speech.js`; en pantalla, `docs-read-aloud.sh`, `cells-read-aloud.sh` (hojas, presentaciones y PDF) y `docs-clipboard.sh`
(con Chrome). Todas pasaron, con las de antes, en la corrida 51797619947 de CI, commit `c7e433298`, que es la del APK entregado.

**Límites:**

- Android no deja pasar más de 1 MB por el portapapeles: un texto muy largo va sin formato a otras apps, y si ni así cabe, avisa.
  Entre las dos ventanas de Androffice no hay ese límite.
- Al editar en grupo, las imágenes copiadas en otra app no se pegan.
- En presentaciones, un cuadro copiado entero va a otras apps como texto; su texto seleccionado va con formato.
- Los PDF escaneados no tienen texto: hay que sacarlo antes con el OCR. En el editor de PDF se lee el archivo como se abrió, sin
  lo que se le haya agregado después.
- Las voces de cada celular son distintas. Algunas no avisan en qué palabra van: ahí solo se marca la frase.

## Fase 7, IA: cómo quedó

El Bloque 2 del plan del usuario, en `feature_local_ai`. Sin internet, sin librerías nuevas y sin tocar los módulos vedados.
Sigue con `tasks-genai:0.10.35`: Google ya no le agrega funciones, pero su reemplazo (LiteRT-LM) exige Kotlin 2.4.

**Buscar en el documento lo que responde una pregunta** (`text/`, puro y con pruebas)

1. `TextParts.kt` parte el texto en pasajes que se montan entre 10 y 15 %, para no cortar una respuesta en el borde, y arma con los
   mejores lo que cabe en el modelo, en el orden del documento y sin repetir lo que comparten.
2. `Bm25.kt` los puntúa: cuentan más las palabras raras que las comunes, y un pasaje largo no gana solo por largo. `Terms.kt` quita
   tildes, mayúsculas y palabras vacías, y compara también las raíces en español e inglés (`pagos`, `pagar`, `paid`).
3. Al corregir y traducir, lo que separa los párrafos se conserva: antes un párrafo largo volvía partido en renglones.

**Modelos** (`model/`)

1. `InstalledModel.active` da el modelo en uso: el que eligió el usuario o, si no eligió o ya no está, el mejor de la app.
   Se elige en Ajustes > IA en el dispositivo, o en el asistente con el botón "Modelo".
2. Un `.task` propio se copia a `files/models/own`. `TaskFile.kt` comprueba que esté entero y lee de él cuánto texto abarca (la
   memoria `kv_cache_k_0` de la red, con `NetworkFile.kt`) y cómo se le habla. Un `.task` es un zip con cuatro bytes delante:
   las clases de Android no lo abren. Si el archivo es uno de los dos modelos de la app, queda como descargado.
3. La primera vez que se usa un modelo, MediaPipe deja en `cache/` un archivo `<modelo>.xnnpack_cache_…` casi tan grande como él. Por
   eso se pide el doble de espacio, y al eliminar un modelo se borra también ese archivo.
4. Los ajustes están en `files/ai.properties` (`AiSettings.kt`), que se lee cada vez: la app y el modelo son procesos
   distintos y las preferencias de Android no se comparten entre procesos.
5. El modelo trabaja en `ModelService` (proceso `:ai`), y la pantalla le habla con `ModelLink`. **No volver a poner una pantalla en
   ese proceso:** si un proceso muere por un fallo nativo, Android cierra su actividad y también la que se ve detrás, o sea el
   editor con lo que no se ha guardado. Así era desde la fase 2 y se corrigió aquí. El texto del documento va por una tubería, y la
   respuesta vuelve en pedazos (`GrowingText.kt`), porque un mensaje entre procesos no pasa de 1 MB.

**GPU** (`model/Gpu.kt`, puro y con pruebas; `GpuTrialProvider.kt`)

1. Apagada al principio. Al encenderla se prueba cada modelo una vez, en el proceso `:gpu`: en algunos celulares el controlador
   cierra el proceso (en el emulador, sin OpenCL, MediaPipe lo cierra de golpe, sin excepción) o el modelo escribe disparates. La prueba lee un texto corto y su respuesta se revisa; el mismo trabajo se
   mide en el procesador. Se usa la GPU solo si acierta y es más rápida. La pantalla dice los dos tiempos.
2. Si aun así falla al trabajar, `FallbackGenerator` repite lo pedido en el procesador y anota que ese modelo no va en la GPU. Si la
   GPU cierra el proceso del modelo, `withProcessor` hace lo mismo en uno nuevo. Una actualización del celular borra esa nota y se
   prueba de nuevo.

**Errores y privacidad**

1. `AssistantError` distingue memoria, celular lleno, modelo ausente, modelo dañado, documento sin texto y un modelo que se cerró
   solo (Android 11 o más dice por qué murió un proceso). El asistente sigue abierto y lo explica en el momento.
2. `HandedText`: el texto del documento se borra al cerrar el asistente, o cuando el editor lee lo que va a insertar. El editor borra
   además lo que haya quedado de un cierre inesperado.

**Antes y después** (`text/Revision.kt`, puro y con pruebas; `ui/RevisionView.kt`)

1. Una corrección muestra lo que quita en rojo y tachado, y lo que pone en verde y subrayado. Un toque en un cambio lo descarta o lo
   recupera, y se copia o se reemplaza solo lo aceptado. Una traducción muestra el antes y el después.
2. Lo que se detuvo a la mitad ya no puede reemplazar la selección.

**En el PC**, igual que en la voz: bajar la rama `fase-7-ia` de la raíz y, en `documents-app-android` y `editors-android`, `git fetch`
de su rama nueva y `git checkout` del commit que fija la raíz. No usar `git submodule update` (regla 9).

**Pruebas:** de lógica, 100 en `feature_local_ai` y 2 en `libtoolkit` (`ModelProcesses`: la muerte de esos procesos no sale como un
cierre de la app). En pantalla, con modelos de verdad que la prueba baja de Hugging Face y sin GPU: `ai-models.sh` (cargar un `.task`
desde Descargas, rechazar otro archivo, y la GPU que falla sin cerrar la app) y `ai-assistant.sh` (corregir una selección, descartar
un cambio, reemplazar, traducir, preguntar, el texto que se borra, el proceso del modelo que muere a la mitad y un modelo dañado). El
camino de una GPU que sí sirve se probó aparte, con una compilación de ensayo en la que el procesador hace de GPU (rama
`pruebas/ia-gpu-simulada`, que no se integra). Todas pasaron, con las de antes, en la corrida 52193715142 de CI, commit `b7db7e736`,
que es la del APK entregado.

**Límites:**

- La GPU solo se puede probar en un celular de verdad. Un mismo modelo puede fallar en unos equipos y servir en otros, y por eso se
  prueba antes.
- Solo se cargan archivos `.task`, no `.litertlm` ni `.gguf`. De un modelo propio se comprueba que esté entero, no que escriba bien.
- El modelo Ligero se equivoca bastante, sobre todo al traducir: por eso siempre se ven los cambios antes de aplicarlos.
- El reemplazo entra como texto: si la selección mezclaba negritas o colores, queda con un solo formato.

## Fase 7, PDF: cómo quedó

El Bloque 3 del plan del usuario, en `feature_pdf_tools` ("Herramientas PDF"). Sin internet y sin librerías nuevas (PDFBox-Android).

1. **Orden y vista previa:** cada archivo muestra su primera página o foto en pequeño (`Thumbnails.kt`, con `PdfRenderer`) y sube o
   baja en la lista. "Ver páginas" muestra las de un PDF: un toque descarta o recupera una, y lo escrito ("1-3, 5") cambia con ella
   (`PdfItem.kt`, `PageRanges.format`).
2. **Girar:** de a 90°, un archivo entero o una sola página. En las fotos se suma al giro que anotó la cámara. `PicturePlacement.kt`
   calcula dónde queda la foto en la hoja, sin gastar memoria en girarla.
3. **Calidad** (`Quality.kt`, `PdfPictures.kt`):
   - Original: las fotos JPEG entran tal cual, sin volver a comprimirlas, pero sin sus datos (quién, cuándo y dónde) ni el video
     que agregan algunas cámaras (`JpegFile.kt`). De los PDF no se toca nada.
   - Equilibrado (la de siempre): fotos a 200 puntos por pulgada. En los PDF solo se achican las imágenes de más de 320.
   - Ligero: 140 puntos por pulgada y más compresión, también en las imágenes de los PDF, si ahorra al menos la quinta parte.
   - En los PDF se dejan como están las imágenes en blanco y negro, JPEG 2000, para imprenta y las que tienen un color
     transparente.
4. **Contraseña conocida:** un PDF con contraseña ya no se rechaza: se pide ahí mismo. La app usa una copia sin contraseña en su
   caché, que se borra al cerrar la pantalla; la contraseña no se guarda. Los límites del autor se respetan: si no deja usar sus
   páginas, hace falta la contraseña del autor (`PdfUnlocker`, de la fase 5).
5. **Enviar un PDF sin su contraseña** (lo pidió el 27 dic 2026: un certificado del banco que va con una cuenta de cobro). La
   herramienta existía desde la fase 5, pero escondida y sin poder compartir. Ahora se llega por tres caminos:
   - Desde otra app, Compartir > "Quitar contraseña" o "Unir PDF" (nombres cortos: ahí se cortan). Son alias de `IncomingFileActivity`,
     que revisa el archivo y pide el código de la app antes de abrir la herramienta.
   - Desde el PDF abierto con su contraseña: Compartir pregunta si va con ella o sin ella, y el menú trae "Retirar contraseña". No la
     vuelve a pedir (`EditorsContract.UNLOCK_CLASSNAME`, `KEY_UNLOCK_PASSWORD`).
   - Desde Herramientas PDF, como antes.
   La copia se comparte con su mismo nombre, se une con otros PDF o se guarda. "Crear y compartir" hace el PDF unido sin guardarlo.
   Si el autor no deja unirlo, va aparte en el mismo envío, sin contraseña de abrir y con sus límites (`Delivery` en `PdfItem.kt`).
   Lo compartido queda en la caché (`SharedFiles`) hasta el siguiente envío, o una hora si se vuelve a abrir una herramienta.

De paso, dos fallas de las hojas que ya venían de antes:
- Lo que se escribía en una celda y no se había confirmado se perdía al guardar, imprimir, compartir o salir. Ahora entra primero en
  su celda (`withTypedText` en `BaseEditorActivity`). Al irse a otra app también, menos una fórmula, que puede estar a medias.
- Con teclado físico y muy rápido se perdían letras al empezar una celda, mientras el teclado de la pantalla cambiaba de campo
  (`CellText.startTyping`). La prueba `cells-keyboard.sh` fallaba a veces por eso.

**Pruebas:** 64 de lógica en `feature_pdf_tools`, y en pantalla `pdf-tools.sh` y `pdf-unlock.sh`, con los archivos de
`build/tests/ui/files`, todos hechos para la prueba: una foto acostada con una ubicación inventada, una cuenta y dos PDF cuya contraseña
es "abc", uno de ellos con límites del autor. Desde aquí GitHub corre las pruebas de lógica de todos los módulos: antes solo corría las
de los editores, y las demás se corrían en el PC.

Las de pantalla ahora corren en tres partes a la vez (`ui-tests` en `ci.yml`), cada una en su celular simulado. La que falla tiene un
segundo intento y el final dice cuáles lo necesitaron ("passed on the second try"): sin tarjeta gráfica, el celular simulado a veces se salta un
toque, y recién encendido aún no tiene voces. Las 26 pasaron en la corrida 52222508906 de CI, commit `28ef155e7`, que es la del APK
entregado; dos, al segundo intento, y ninguna por la app: `docs-read-aloud` (sin voces) y `ai-assistant` (se cerró `uiautomator`, la
herramienta de Android que lee la pantalla; `lib.sh` ya no lo cuenta como cierre de la app).

## Fase 7, Releases: cómo quedó

El Bloque 4 del plan del usuario. Publicar lo ve cualquiera: ningún Release sale sin que él lo pida.

1. **Versión final de la app** (`assembleRelease`): R8 quita el código que no se usa, pero no cambia los nombres (`proguard-rules.pro`):
   el código es público y así los informes de fallas se entienden. Lleva la misma firma fija y el mismo identificador que los APK de
   prueba, o sea que se instala encima sin perder nada. Sin la llave, el APK sale sin firmar y no se publica.
2. **`.github/workflows/release.yml`**: con una etiqueta `v<VERSION>` o a mano. Revisa que esa versión no esté publicada, corre las
   pruebas unitarias, arma la versión final, corre con ella todas las pruebas de pantalla y solo entonces publica. El APK que se
   publica es el `arm64-v8a`, con su suma SHA-256; el `x86_64` se arma nada más para probar en el celular simulado.
3. **`build/scripts/publish-release.sh`**: arma el Release (notas en español e inglés; alfa, beta y rc quedan como versión previa). Sus
   pruebas (`build/tests/scripts/test_publish_release.py`) usan un `gh` de mentira y no publican nada.
4. La invitación a calificar la app solo sale si se instaló desde Google Play; Androffice no está allá.

**Cómo publicar:**
1. Cambia el número en `VERSION` (la primera puede ser la `0.1.0-alpha.1` que ya dice). Una versión se publica una sola vez.
2. En GitHub: Actions > Release > Run workflow, en la rama que se va a publicar. Con "Dejarlo en borrador" solo lo ve el dueño, hasta
   que lo publique. GitHub muestra ese botón cuando `release.yml` ya está en `main`; mientras tanto solo sirve la etiqueta:
   `git tag v0.1.0-alpha.1 && git push androffice v0.1.0-alpha.1`.
3. Necesita el secreto `ANDROFFICE_SIGNING_PASSWORD`, el mismo de los APK de prueba. No va en el repositorio ni en los registros.

De paso, una falla que venía de Euro-Office: en "En dispositivo", un documento nuevo no aparecía en la lista al cerrarlo, solo al
halarla hacia abajo (`onEditorActivityResult` en `DocsOnDeviceFragment.kt`). La halló `app-screens.sh`, que entra por el ícono de la app
y recorre lo que ninguna otra prueba tocaba: un documento nuevo, Recientes, Nubes y Ajustes. En la versión final R8 podría dañar algo de
ahí sin que se note.

**Pruebas:** los guiones, en `build/tests/scripts` (18 pruebas). La versión final se probó con la rama `pruebas/release`, que corre lo
mismo que un Release sin publicarlo: pasaron las pruebas de lógica y las 27 de pantalla en la corrida 52222739245, con el código de app
`930c2f117` (`app-screens` y `pdf-unlock`, al segundo intento, por la prueba: el teclado tardaba, y Android no siempre abría Archivos). También se instaló encima
del APK de la IA con la misma firma y sin perder datos (corrida 52213658700). Lo único sin probar de verdad es el paso que publica: sus
pruebas usan un `gh` de mentira, porque hacerlo en serio lo ve cualquiera.

## Fase 8, arreglos del PDF: cómo quedó

- La falla: casi todos los programas guardan en el PDF un recorte de la fuente, con las letras numeradas a su manera. Al tocar
  "Editar texto", sdkjs trae cada letra con ese número (`CPdfRunText.charGid`) y `useInstalledFonts` (`editors-engine/src/pdf.js`)
  cambiaba el nombre de la fuente por el de una instalada, donde el mismo número es otra letra. Así se veía y así quedaba también en
  el archivo guardado. Los PDF de las pruebas no lo mostraban porque estaban hechos con las mismas fuentes completas.
- El arreglo: cada letra se vuelve a poner por lo que es (Unicode, número 0) con el ancho que tenía en el archivo, así nada se corre
  de su lugar. Se dibuja con la fuente parecida del celular, no con la del archivo: la forma puede cambiar un poco. Usar la fuente
  del propio archivo quedó anotado para la etapa 4.
- Si el archivo no dice qué letras tiene (sin ToUnicode), la página se queda como estaba y la app lo avisa
  (`isUnreadable`; `editors_pdf_edit_text_unreadable`).
- Salir de la app con un PDF cambiado ya no escribe en el archivo: los cambios van a un borrador (`draft/DraftStore.kt`, en
  `files/editor-drafts`, con la huella del contenido como nombre; 10 como máximo y 30 días) y al volver a abrir ese PDF la app
  pregunta si se recuperan; si Android cerró la app sola, vuelven sin preguntar. Guardar sigue siendo con el botón de guardar.
  Documentos, hojas y presentaciones se siguen guardando solos al salir.
- Dos fallas más, encontradas de paso y corregidas: "Descartar" guardaba igual al cerrarse la pantalla (`leaveWithout`), y después de
  compartir, imprimir o guardar una copia el documento contaba como guardado, así que un cambio podía perderse sin preguntar
  (`eoEngine.savesCopy`, `EditorDocument.saveCopy`).
- Barra de arriba: los botones que no caben pasan al menú de tres puntos y el nombre siempre tiene al menos 104 dp
  (`topbar/Folding.kt`, `ui/views/TopButtons.kt`).
- Pruebas: `tests/pdf-editpage-fonts.js`, `pdf-editpage-unreadable.js`, `*-savecopy.js` (motor, con PDF inventados: `subset-fonts.pdf` y
  `no-unicode.pdf`), `DraftStoreTest`, `FoldingTest` y `build/tests/ui/pdf-edit-text.sh`.
- Nunca usar en pruebas ni subir los documentos del usuario ni sus capturas: el repositorio es público.

## Fase 8, etapa 1: cómo quedó

- Colores: cada editor tiene el suyo, claro y oscuro (`?attr/editorsAccent`, `EditorAccent`; en la app, `libcompose/.../Accent.kt` con
  los mismos valores), y en modo oscuro el fondo es negro puro (AMOLED).
- Lectura: con un documento abierto para leer, las barras se van al bajar y vuelven al subir o al tocar (`reader/ReadingBars.kt`,
  `ui/activities/ReadingUi.kt`), una pastilla dice la página y al arrastrarla dice el capítulo, y al seleccionar texto sale otra con
  copiar, resaltar, comentar y la IA. No se van con un lector de pantalla ni al editar.
- Herramientas PDF: una mesa con todas las páginas (`LightTable.kt`, `ui/LightTableGrid.kt`): se arrastran, giran, quitan, separan y
  vienen de varios archivos o fotos, con deshacer.
- Asistente: dice que todo pasa en el celular, sobre qué texto se le pregunta y tiene tareas según el tipo de documento.
- Inicio: módulo nuevo `app_manager/feature_home`. "Continuar trabajando" con la portada de cada documento y por dónde iba, y carpetas
  fijadas con el selector de Android (del celular, Drive, OneDrive o cualquier app), sin cuentas ni claves. Las portadas las guarda el
  editor al cerrar (`libtoolkit/.../covers/CoverStore.kt`, en `files/covers`): el nombre del archivo lleva la página y cuántas hay, o
  0 y las milésimas que iban leídas si se leía en la vista de celular, que no tiene páginas.
- Hojas: las referencias de la fórmula y sus celdas en colores (`formula/`), la barra se abre en varias líneas y una pastilla dice suma,
  promedio y cuántas celdas de lo seleccionado (`eoEngine.selectionStats` en `editors-engine`).
- Lo que el análisis pedía y ya estaba, en `comparacion-analisis.md` (no está en el repositorio). Nada de esto tocó `core` ni `sdkjs`.
- Pruebas de pantalla nuevas: `app-home`, `cells-formulas` y `docs-reading-bars`; `pdf-tools`, `ai-assistant` y `docs-reading` cambiaron.

## Fase 8, que el PDF no se quede cargando: cómo quedó

- Lo que dijo (28 dic): "El editor de pdf sigue sin funcionar ahora se queda cargando", al tocar "Editar texto". Con su PDF no se ha
  podido probar (nadie más lo tiene, y no debe subirse). Con PDF inventados parecidos no se reproduce, ni en el motor ni en el
  emulador con el mismo APK. El arreglo no depende de saber la causa: nada puede quedarse cargando sin salida.
- Lo que se descartó, para no repetirlo: fondo con imagen y varias fuentes recortadas, 3.000 a 100.000 trazos, 2.000 a 60.000 palabras,
  letras que el celular no tiene (signos, invisibles, de uso privado, emojis, chino, árabe) y un PDF ya guardado por la versión vieja.
  Lo más lento es buscar los renglones de una página con decenas de miles de palabras: crece con el cuadrado.
- Motor (`editors-engine/src/pdf.js`): `eoEngine.editPage(página, límite)` hace el trabajo de sdkjs con un tiempo máximo (20 s). Si se
  pasa o falla, deshace lo que alcanzó y la página queda como estaba, sin nada en Deshacer; `editPageProblem()` dice por qué
  ("unreadable", "slow", "failed"). `readPage` lee la página aparte y antes, para saber en qué paso se quedó. Cortar a sdkjs por la
  mitad deja apagado su historial (`ExecuteNoHistory`) y su tabla de objetos: hay que volver a encenderlos (`attempt`).
- Lo que lee `core` (`scanPage`, `DocxRenderer`) no se puede cortar sin cambiar `core`. Para eso está la salida de la app: el hilo del
  motor no se puede parar, así que se abre el documento otra vez en un proceso nuevo.
- App (`libgeditors/.../wait/EngineWait.kt`, `BaseEditorActivity.waitForEngine`): dice "Preparando el texto de la página…" y a
  los 30 segundos avisa "Esto está tardando mucho", con "Seguir esperando" y "Volver a abrir". Un latido cada 5 segundos
  (`watchEngine`) hace lo mismo si el motor se queda pegado en cualquier otra cosa por un minuto, en todos los editores.
- "Volver a abrir" (`ReopenActivity`, en el proceso `:reopen`): termina el proceso del editor y Android vuelve a abrir el documento
  donde iba, con los cambios que tenía (el borrador se guarda antes de preparar la página, porque después el motor ya no responde). Queda un informe en el registro de fallas de la app (`CrashLog.report`) con el paso en
  que se quedó el motor (`EngineSteps`): nombres de funciones y tiempos, nada del documento. La app lo ofrece al volver a entrar.
- Abrir un PDF ya no lo convierte antes (`IsPlainPdf` en `Document.cpp`): para saber si era un formulario, docbuilder mandaba a x2t a
  convertir todas sus páginas a un documento, y siempre fallaba al final. En una página con 60.000 palabras eran 77 segundos con el
  círculo de carga; ahora se mira solo el comienzo del archivo. Puede ser parte de lo que él vio; sin confirmar con su PDF.
- De paso: los enlaces de un PDF ya no salen en la lista de comentarios (`getComments`).
- Con la etapa 2 van dos arreglos más de "Editar texto". Las páginas giradas en el archivo (`/Rotate`) quedaban de lado o al revés: el lector
  de `core` da sus objetos como se ven y sdkjs los giraba otra vez (`turnAsInFile`). Y la app compara cómo se ve la página antes y
  después (`page/PageLook.kt`): si algo se movió, desapareció o cambió de color, la deja como estaba y lo dice
  (`eoEngine.leavePage`). Pasa, por ejemplo, con máscaras de transparencia. Pruebas: `tests/pdf-editpage-turned.js`,
  `tests/pdf-editpage-leave.js`, `PageLookTest` y `build/tests/ui/pdf-edit-look.sh`.
- Pruebas: `tests/pdf-editpage-limits.js`, `tests/pdf-opening.js`, `tests/pdf-links.js` (motor), `EngineWaitTest`, `EngineStepsTest`, `EditorStateTest` y
  `build/tests/ui/pdf-edit-wait.sh`.

## Fase 8, etapa 2: cómo quedó

- Editores: la barra de abajo es una cápsula flotante cuyos botones dependen de lo seleccionado (`toolbar/`), los paneles tienen tres
  alturas que se arrastran (`panel/PanelHeights.kt`), "Buscar una función" encuentra cualquier herramienta por su nombre
  (`command/`, `CommandPalette.kt`) y el nombre de arriba se toca para cambiarlo.
- Pantallas anchas (720 dp o más): el panel queda al lado y su borde se arrastra (`panel/SidePaneWidth.kt`, `ui/views/PaneDivider.kt`);
  las cuadrículas de los paneles usan `CellGrid`, que acomoda las columnas al ancho. En la app, desde 600 dp el menú queda a un lado
  (`layout-w600dp/activity_main.xml`).
- Arrastrar: mantener oprimido lo seleccionado y moverlo lo lleva a otro lugar del documento, al otro documento o a otra app, y se
  puede soltar texto o fotos de otras apps (`drag/Drops.kt`, `DragUi.kt`; en el motor `dropPlace`, `dropAt` y `moveSelectionTo`, que
  usan el arrastre propio de sdkjs). Lo arrastrado va en `cache/dragged`, aparte del portapapeles.
- Copia limpia: Compartir > Copia limpia quita autor, fechas, comentarios y cambios de un documento de Office (`share/CleanCopy.kt`) o
  de un PDF (`feature_pdf_tools/clean/PdfCleaner.kt`); el original queda igual.
- Inicio: 18 plantillas y las propias (`Template.kt`, `TemplatesActivity`), documentos fijados, etiquetas de seis colores
  (`Labels.kt`, por la clave del documento, así que siguen al que cambia de nombre), widget, accesos directos y en las carpetas crear,
  cambiar de nombre, borrar y ver en lista o con portadas.
- Apariencia: claro u oscuro (negro o grafito) y siete colores, uno el del sistema en Android 12 o más (`managers/colors/`). No se pasó a Material 3:
  los colores se cambian con una tabla de recursos propia (`ColorTable.kt`, Android 11 o más) sobre los componentes de siempre.
- Mis documentos en otras apps: `provider/AndrofficeDocuments.kt`, un proveedor de Android, apagado hasta que se enciende en Ajustes.
- Bóveda: `feature_home/vault`. AES-256-GCM por partes, clave de la contraseña con PBKDF2 (600 000 vueltas) o de la huella; lo abierto
  va en `cache/vault-open` y se borra al salir. Si se olvida la contraseña no hay cómo abrirla: la app lo dice al crearla.
- Volver con el gesto: el documento se encoge con el dedo (`BackPreview.kt`, Android 14 o más). La animación propia de Android, que
  muestra la pantalla de atrás, solo está en las carpetas y pantallas de `feature_home`.
- Corregido de paso: una tabla o una foto puestas desde la vista de celular quedaban del ancho de la pantalla también en el
  documento, y tras insertar una fila no se podía escribir en ella (`onDocumentPages` y `goToNewCells` en `engine.js`).
- Pruebas de pantalla nuevas: `app-look`, `app-provider`, `app-templates`, `app-vault`, `docs-clean-copy`, `docs-drag`, `docs-toolbar`
  y `wide-screens`.

## Fase 8, etapa 3: cómo quedó

- Hojas, en el menú de ordenar y filtrar y en sus paneles (`sheet/`): filtros por condición, listas desplegables y límites para las
  celdas, formato por valor (barras, escalas de color, iconos y reglas), minigráficos, tablas dinámicas y color de las pestañas
  (`DataUi.kt`). Todo sale de funciones que ya tenía sdkjs; `cells.js` solo las expone (`setFilterCondition`, `setLimits`,
  `addSparklines`, `insertPivot` y las demás).
- La región del celular manda en las hojas: coma decimal, día antes del mes y funciones con su nombre en español, que también se
  pueden escribir en inglés (`formula/FunctionCatalog.kt`). El archivo guarda siempre los nombres internos, así que se abre igual en
  Excel en cualquier idioma.
- Sobre el teclado hay una fila con los signos de las fórmulas y lo que pide la función donde está el cursor (`formula/FormulaCall.kt`).
- Documentos: color, bordes y marca de agua de las páginas, marcadores y enlaces a títulos, recortar imágenes, guardar como Markdown
  y convertir desde él (`markdown.js`), y versiones anteriores en el celular (`draft/VersionStore.kt`): al guardar encima
  se conserva cómo estaba antes de empezar a cambiarlo. De la bóveda no se guarda ninguna.
- Las imágenes recortadas se veían aplastadas en pantalla: el dibujo de core ajusta la imagen al contorno y no mira el lugar que le da sdkjs
  (`fillPart` en `engine.js`; en el PDF, `drawFillStroke`). `EditorDocument.execute` solo devuelve textos: un sí o no se pide con `String(…)`.
  Poner un marcador o recortar no avisaba que hubo cambios y al cerrar se perdía: `getState` mira el último punto del historial.
- Los bordes de página son de una línea: sdkjs lee los dobles pero no los guarda. Es el único punto que pediría tocar sdkjs, y
  es opcional.
- Presentaciones (`slides.js`, `show/`): las animaciones de los objetos se ven al presentar, vista del presentador en el celular con las
  diapositivas en otra pantalla, puntero, teclas de un control remoto, ordenar arrastrando las miniaturas, alinear, distribuir,
  guías al mover objetos, y sacar las diapositivas como imágenes o como PDF con sus notas.
- Al presentar, una diapositiva con animaciones salía en blanco: el motor da los colores enteros y Android los guarda multiplicados por
  su opacidad, así que lo vacío de cada objeto se sumaba como blanco (`LayerPixels.kt`). Toda imagen "sobre nada" del motor lo necesita.
  La primera tecla de un control remoto se perdía después de tocar la pantalla: la diapositiva conserva el foco (`Slideshow.kt`).
- Corregido de paso: con un teclado conectado, Android oscurecía toda la hoja o el documento que tenía el foco
  (`defaultFocusHighlightEnabled`).
- Pruebas de pantalla nuevas: `cells-spanish`, `cells-tools`, `docs-pages` y `slides-show`.

## Fase 8, etapa 4: cómo quedó

- IA en el celular (`feature_local_ai`): desde una hoja propone una fórmula, la explica o la corrige con lo que hay alrededor de la
  celda (`reader/SheetContext.kt` en `editors-android`, `FormulaAnswer.kt`); saca los datos de una factura a una hoja (`FoundData.kt`);
  las respuestas dicen de qué página salen y llevan a ella (`PagedText.kt`, `Citations.kt`); arma diapositivas con un esquema
  (`SlideOutline.kt`, `eoEngine` en `slides.js`), y cada modelo dice si cabe en la memoria del celular (`PhoneMemory.kt`).
- Dictar (`gbase/dictation/`, `ui/speech/`): solo con el reconocedor de Android que funciona sin internet; si el celular no lo tiene, lo
  dice y no dicta. Entiende signos y órdenes por su nombre ("punto y aparte", "borra eso"). Pide el permiso del micrófono la primera vez.
  El ícono de la app tiene el acceso directo "Nota dictada": crea un documento con la fecha y la hora en el nombre (`NoteName.kt`) y
  empieza a dictar. La primera vez, Android puede ofrecer bajar el idioma para oírlo sin internet.
- Firmar con certificado (`feature_pdf_tools/.../sign/`): PAdES básico con un archivo .p12 o .pfx, hecho en el celular con el PDFBox que ya
  estaba; ni el certificado ni su clave se guardan. No lleva sello de tiempo ni comprueba con la entidad que lo emitió: las dos cosas
  piden internet. En "Firmar un PDF", uno ya firmado dice quién lo firmó y si lo cambiaron después (`SignatureCheck.kt`).
- Las firmas y los sellos de un PDF ahora se ven también en el editor: sdkjs los dibuja con la imagen que traen en el archivo y su
  versión para celular no maneja píxeles, así que un PDF firmado se veía sin firma. Los dibuja el motor
  (`DrawingDocument::DrawAppearances`, `pictureFields` en `pdf.js`).
- Tachar datos (`RedactUi.kt`, `redact` en `pdf.js`): por selección, por área o por texto. Borra lo que hay debajo, y la app vuelve a escribir
  el archivo sin lo que tenía antes (`ForgetProvider.kt`); si no puede, no guarda nada. Las versiones anteriores guardadas en el celular
  antes de tachar se conservan: hay que borrarlas aparte.
- El texto de las páginas giradas en el archivo (`/Rotate`) se busca, selecciona, resalta y tacha donde se ve (`textAsInFile` en `pdf.js`):
  el lector de core da sus renglones como se ven y sdkjs los espera como están en el archivo. Tachar una palabra en todo el PDF usa
  `markMatches`: el de sdkjs supone renglones horizontales.
  En esas páginas el lector de core no recibe las marcas aplicadas (`reader["RedactPage"]`): las taparía en otro sitio de la pantalla
  hasta guardar. `drawObjects` las tapa y `getText` quita su texto; al guardar, el escritor de core sí borra donde es.
- Escaneos y PDF a Word y Excel (`feature_ocr/.../office/`, `text/ScanLayout.kt`, `TableFinder.kt`): títulos, párrafos, listas y tablas según
  dónde están los renglones; en Excel los números quedan como números.
- No se agregó un segundo motor para leer escaneos: el que hay ya lee español sin internet y otro sumaría decenas de megas.
- Pruebas de pantalla nuevas: `ai-more`, `docs-dictation`, `pdf-certificate`, `pdf-redact` y `pdf-to-office`. El certificado de
  prueba es inventado.

### Informes de fallas (29 de diciembre)

- En un S26 Ultra salió el aviso de que la app se cerró. El informe solo decía que la falla fue en código nativo, el 28 de
  diciembre a las 9:59, sin decir dónde: `CrashLog` descartaba lo que Android guarda de esas fallas. **La causa no se conoce todavía.**
  Se buscó con el código de esa hora y no se repitió: su motor pasa sus 88 pruebas con 1 MB de pila y no pasa de 300 MB con un PDF
  muy cargado, y pegar emojis no cierra la app.
- Desde ahora el informe dice la señal, el motivo y la pila del hilo que falló (`Tombstone.kt` lee el registro de Android 12 en
  adelante), los últimos pasos del motor (`KeptSteps.kt`, en memoria que también es un archivo, porque en una falla nativa no corre
  nada más de la app) y el commit del APK (`-PappCommit`, que CI pasa como `APP_COMMIT`; sale también en Acerca de).
  La primera vez que se abre esta versión vuelve a leer las fallas nativas que Android conserve, así que el aviso puede salir otra vez
  por una vieja: ese informe sí dirá dónde fue.
- Compartir un informe ya no lo borra: queda en Ajustes, en Ayuda y comentarios, hasta que se borre (`CrashReports.kt`). El aviso sale en
  español, vuelve a preguntar si girar el celular se lo llevó, y cuando la app no se cerró (un PDF que el motor no terminó) no dice
  que se cerró.
- De paso, en el motor: una excepción de C++ ya no cierra la app, Java la recibe (`Guarded` en `JniSupport.h`); medio emoji o letras de otra
  codificación en un enlace no rompen la conversión de textos (`JavaStrings.h`, con su prueba en `tests/strings.cpp`, que corre al compilar las
  herramientas de escritorio); un documento cerrado no tiene páginas, y el hilo del motor tiene 16 MB de pila: V8 deja que los scripts usen
  casi todo el mega que Android da si no se dice nada.
- En las hojas, con teclado físico, Enter justo después de escribir una fórmula podía escoger una función de la lista en vez de
  entrarla (`=SI(A1>1;VERDADERO;FACT(`). Ahora Enter solo es de la lista si se bajó a ella con las flechas (`ListKeys.kt`).
- Pruebas de pantalla nuevas: `app-crash-report` y `docs-emoji`.

## Fase 9: cómo quedó

1. **Unificación y correcciones de fallos del motor (`editors-engine`)**:
   - Se unificaron las dos líneas de trabajo que habían quedado separadas el 29 de diciembre (`pruebas/pdf-{motor,editores}-4` con fuentes incrustadas del PDF y edición híbrida `editPageOverPicture`, más `pruebas/paneles-6*` con los paneles laterales `SideToolsUi` y las herramientas de `tools.js`).
   - Corregidos dos errores de `tools.js` que rompían pruebas del motor: en `lettersFor` faltaba pasar `Asc.c_oAscSectionBreakType.NextPage` a `SectPr.copyOf(...)` y llamar a `logicDocument.Recalculate()` antes de `FinalizeAction()`; en `keepSources` faltaba escapar `<`, `>` y `&` al serializar nodos XML de bibliografía en `AscWord.CustomXmlCreateContent`.
   - En `pdf.js` se añadieron `addCallout`, `addNoteAt`, `clearPageInk`, `placeImages` (lote de imágenes en un solo paso de deshacer), `addPdfLink` (sobre texto seleccionado, figura seleccionada o área interactiva), `isFormDesignMode` / `setFormDesignMode` y `addFormField` (`text`, `date`, `checkbox`, `radio`, `combobox`, `listbox`, `signature`), con su prueba `tests/pdf-adobe-tools.js`.
2. **Editor PDF nivel Adobe Acrobat Pro y bibliografía APA 7 (`editors-android`)**:
   - **Modos continuos tipo Adobe** (`gbase/pdf/AdobePdfTools.kt`, `PdfProDialogs.kt`, `BaseEditorActivity.kt`): si ya hay texto seleccionado aplica el resaltado/subrayado/tachado al instante; sin selección activa el modo continuo con barra flotante `PdfActiveModeBar` (selector rápido de 5 colores y botón *Listo*) para marcar párrafos seguidos o poner notas adhesivas con un toque en cualquier coordenada de la página.
   - **Barra lateral izquierda del PDF** (`PdfNavDrawerUi.kt`): cajón desplegable desde el borde izquierdo con 3 pestañas (*Páginas* con miniaturas y botones rápidos para insertar, girar o borrar página; *Índice* de capítulos; *Notas* y comentarios).
   - **Barra lateral derecha del PDF** (`SideToolsUi` + `PdfTools.kt` + nueva pestaña `SideTab.FORMS`): llamadas con flecha, sellos oficiales dinámicos de dos líneas con autor y fecha (`DynamicStampFormatter` + `Stamps.dynamicStamp`), enlaces a web o página (`PdfLinkTarget`), diseñador y probador interactivo de formularios PDF AcroForm, marcas de agua diagonales u horizontales y numeración de páginas / Bates en todas las páginas con un solo paso de deshacer (`PdfStampPlanner` + `placeImages`).
   - **Citas y bibliografía APA 7 en documentos Word** (`SourcesXml.kt`, `SourcesUi.kt`, `DocumentTools.kt`): insertar citas, gestionar fuentes guardadas en el XML estándar de Word y generar/actualizar la bibliografía ordenada en formato APA 7.
3. **Rediseño de la app principal, Centro de Herramientas y Barras Laterales (`documents-app-android`)**:
   - **5 pestañas principales** (`bottom_navigation.xml` en celular y `NavigationRailView` en tablet): *Inicio*, *En dispositivo*, *Herramientas* (`ToolsHubFragment`), *Nubes* y *Ajustes*.
   - **Centro de Herramientas (`ToolsHubFragment.kt` + `AppWorkspace.kt` + `WorkspaceLauncher.kt`)**: catálogo interactivo con buscador sin tildes y filtros por categoría (*Estudio PDF Pro*, *Inteligencia Local*, *Escáner y Conversión*, *Bóveda y Productividad*) para las 17 herramientas de la suite.
   - **Barras laterales desplegables izquierda y derecha (`DrawerLayout` en `activity_main.xml` + `MainSidebars.kt`)**:
     - *Izquierda* (botón superior izquierdo o deslizar desde el borde): navegación por las 5 secciones, creación rápida de Word/Excel/Presentación/Nota por voz/Escaneo, accesos directos a Bóveda, Plantillas, Búsqueda global y Apariencia, y carpetas fijadas.
     - *Derecha* (botón superior derecho `✦` o deslizar desde el borde): Copiloto Inteligente 100 % local, estado del modelo Qwen2.5 activo, contadores del espacio de trabajo, tarjeta de *Continuar lectura* con barra de progreso en PDFs a medio leer, sugerencias contextuales (`SmartWorkspaceAdvisor`: extraer datos de facturas, firmar contratos PDF, resumir último archivo) y acciones IA en 1 toque.
   - **Asistente IA autónomo y sobre cualquier archivo (`AssistantActivity`, `Assistant.kt`, `AssistantPanel.kt`)**: ahora funciona también sin tener un editor abierto para redactar correos, informes o cláusulas desde cero con chips de arranque rápido, o analizando/extrayendo datos directamente de cualquier archivo elegido o reciente.

## Fase 10: cómo quedó

Solo cambiaron `editors-android` y `documents-app-android`. No hay comandos nuevos del motor ni iconos nuevos.

1. **Cinta y barra inferior en el celular**:
   - `Ribbon.place(ancho, alto, wanted)` decide dónde va la cinta (`RibbonPlace`): arriba en pantallas anchas, como antes; en el celular, abajo
     y solo si se despliega: pestañas sobre herramientas, o todo en una fila en horizontal. Se abre con la flecha `toolRibbon` de la cápsula y se
     pliega con la suya o tocando la pestaña abierta. Se recuerda en la preferencia `phone_ribbon`.
   - `RibbonButtons` tiene los botones que comparten `RibbonUi` y `QuickToolsUi`; `QuickTools.of(...)` dice cuáles lleva cada editor.
     Las acciones van a `runQuickTool` en `BaseEditorActivity`.
   - En la cápsula caben unas 5 herramientas; las demás se ven deslizándola.
2. **Barras laterales izquierdas** (botón `toolNavigation`): `NavDrawer` es la base común de `DocNavDrawerUi`, `SheetNavDrawerUi` y
   `SlideNavDrawerUi`. `PdfNavDrawerUi` sigue aparte, sin tocar. La lógica pura está en `gbase/nav`.
   - Lo escrito en las notas se guarda al cambiar de diapositiva o de pestaña, al cerrar la barra y al salir de la app (`keepTyped`).
   - En la pestaña "Con IA": un tema corto va a la IA como petición (`isTopic`), un texto largo como documento, y un esquema escrito a mano
     se convierte en diapositivas sin IA (`TypedOutline`).
   - Sin hacer: las tablas dinámicas no salen en la pestaña Rangos, y los nombres de las tablas solo si el motor los da en `cellNames()`.
3. **IA a un toque**: `AssistantAction` dice qué tareas tiene cada editor. `showAssistant(action, about)` las manda en
   `EditorsContract.KEY_ASSISTANT_TASK` y `KEY_ASSISTANT_PROMPT`, y `AssistantStart` (`feature_local_ai`) decide si empieza sola.
   Están en la segunda fila de la píldora de selección, el botón del rayo de la barra (menú), la barra de fórmulas (`cellAssistant`), el
   resumen de las celdas seleccionadas (`CellStatsUi`) y las barras laterales.
4. **Comprobado el 30 dic 2026**:
   - `:libgeditors`: 446 de 447 pruebas; falla `DraftStoreTest` "a new draft takes the place of the one before", ya conocida.
   - `:feature_local_ai`: 142 de 146; fallan 4 de `AiSettingsTest` ("A deleted model leaves nothing", "How the GPU did is kept for each
     model", "A damaged file is like none", "What one screen chooses, another one reads"). `AiSettings.kt` no se tocó en esta fase. Parece la misma causa que
     `DraftStoreTest`: en Windows `File.renameTo` no reemplaza un archivo que existe.
   - Compilan los editores y `:appmanager`.
   - En el emulador, con una pantalla de prueba ya borrada y datos inventados: cinta, barra, barras laterales y píldora, en claro, en oscuro
     con letra grande y en horizontal.
   - **Sin probar**: nada con el motor, un documento abierto o el modelo de IA, porque aquí no está compilado `sdkjs`/`core`. Al probar el APK,
     mirar primero: mover, duplicar y ocultar diapositivas desde la barra, guardar notas, las miniaturas, saltar a un capítulo en lectura
     y en edición, y cada tarea de IA.
   - Las pruebas de `build/tests/ui` tampoco se pasaron ni se revisaron contra los botones nuevos.
5. **Gradle en Windows**: a veces falla con "Unable to delete directory" o `Error: ...merged.dir`. Es una carpeta generada en
   `build/intermediates` o `build/test-results` que Windows tiene bloqueada: borrar esa carpeta y repetir.

### Revisión de las diez fases (30 de diciembre)

- Las ramas de las fases 9 y 10 contienen enteras las de la fase 8 (`fase-8-final`, con toda la CI en verde: corrida 52446662013). Desde
  entonces no se borró ningún archivo ni texto, y cada texto traducible tiene su español.
- Lo que nombra esta guía en cada fase está en el código, o lo reemplazó una fase posterior (por ejemplo, `DocumentChunks` por
  `TextParts`, y `DocxWriter` por `ScanDocx`).
- De `pruebas/pdf-12` faltaban en la raíz `pdf-edit-reasons.sh`, `pdf-edit-typing.sh`, `outlined.pdf` y el cambio de `pdf-edit-look.sh`: ya
  están. El resto de esa rama y de `pruebas/paneles-6` son herramientas de ensayo.
- Pruebas unitarias en Windows: 1050 de 1060. Los 10 fallos son de reemplazar archivos con `renameTo` o de crear enlaces, que Windows no
  permite: 5 de `feature_home` (`VaultTest`, `VaultDeskTest`, `DocumentTreeTest`), 4 de `AiSettingsTest` y `DraftStoreTest`.
- Primera corrida de la CI con las fases 9 y 10: **52754719694** (raíz `935a118`). El APK y las pruebas unitarias, bien; motor, 144 de 151;
  pantalla, 48 de 54. Lo que encontró y se corrigió después (falta que la CI lo confirme):
  - La app se cerraba al abrirse en pantallas anchas y acostadas: `toolbarAiButton` faltaba en `layout-land` y `layout-sw600dp`
    (`WideLayoutsTest`).
  - Un PDF guardado seguía contando como modificado (`afterSave` de `pdf.js`): quedaba un borrador y al reabrirlo pedía recuperar cambios.
  - Lo escrito al final de un renglón de un PDF bajaba al siguiente (`widenForTyped` en `pdf.js`). Las páginas editadas ya dan su texto a los
    lectores de pantalla (`textBlocks`).
  - La negrita quedaba fuera de la vista en la barra de Word, junto a las pestañas de la derecha.
  - `docs-letters` y `docs-sources` no terminaban con `t.done()`: nunca habían dado resultado. Las cartas estaban bien; las citas, no.
  - `pdf-sizes-apart.reopen`: el texto editado queda medio milímetro más abajo si el PDF no trae sus letras; se admite hasta 1 mm.
- Segunda corrida, **52770160470** (raíz `1b9d8d7`): pantalla, 53 de 54; motor, 147 de 151. Corregido después (falta que la CI lo confirme):
  - Con un modelo de IA en el celular la app se cerraba al abrirse: `workspace_right_badge_ready` tenía un "%" suelto (`FormattedTextsTest`).
  - La lista de referencias perdía el final de su campo: al renovarla se duplicaba y el Word quedaba con un campo abierto. Las fuentes con "&"
    se guardaban como XML dañado (`tools.js`).
  - Lo escrito en renglones justificados de un PDF también se queda en su renglón, y las páginas sin editar dan su texto a los lectores de pantalla.

## Modelo compartido: cómo quedó

El usuario tenía el mismo tipo de modelo una vez por app. Ahora un archivo `.gguf` en la carpeta `ModelosIA` del almacenamiento sirve para
Androffice, ElectrIA y las que haga después. Las reglas de la carpeta y cómo sumar otra app: `docs/modelo-compartido.md`.

1. **Motor**: `llama-server`, de llama.cpp, la misma versión y opciones de ElectrIA. Lo compila `build/scripts/ai-engine.sh` (trabajo "AI engine" de la CI,
   se guarda por versión) y va en `feature_local_ai/src/main/jniLibs`, que no se sube al repositorio. `ServerModel` lo corre como un programa aparte y le habla
   por un archivo privado (`EngineHttp`), no por un puerto. No guarda nada del documento: sin caché en disco y con el registro borrado al arrancar.
   - Android solo ejecuta un programa que sea un archivo de verdad: por eso `useLegacyPackaging = true` en `appmanager`.
   - Compilando en el PC sin ese paso, la app no trae el motor (`ServerModel.isThere`) y solo ofrece los modelos `.task`.
2. **Modelos**: `AiModel` ofrece Gemma 4 E4B y E2B, los mismos archivos de ElectrIA. Los `.task` (MediaPipe) siguen funcionando si ya están; solo se
   ofrecen para bajar en celulares de menos de 8 GB. `ModelStore.place` dice si un modelo está en la carpeta, solo en la app o repetido.
3. **Carpeta**: `SharedModels`. Se baja a la carpeta de la app y al terminar se copia ya revisado; un archivo escogido del celular se mueve, no se copia.
4. **Memoria**: antes de cargar, `ModelService` les pide a las otras apps que suelten la suya; `ReleaseReceiver` contesta cuando se la piden a esta. Si la otra
   está respondiendo, espera un minuto y lo dice (`AssistantError.OTHER_APP`).
5. **Pruebas**: `SharedModelsTest`, `EngineTest` y `build/tests/ui/ai-shared.sh`.
