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
  - [ ] 4c: tema negro AMOLED. 4d: funciones de ONLYOFFICE 9.4/10.0 viables.

Todo está en la rama local `feat/androffice` de tres repositorios: la raíz, `documents-app-android` y `editors-android`.
La fase 4b está en las ramas `fase-4b` (raíz), `fase-4b-app` (`documents-app-android`) y `fase-4b-editores` (`editors-android`).
Publicado en https://github.com/julianramc/Androffice (público): la raíz en `main`, y los dos submódulos modificados en las ramas
`documents-app-android` y `editors-android` del mismo repositorio (ver `.gitmodules`).

## Lo que quiere el usuario

Funciones nuevas de ONLYOFFICE, IA local sin internet ni APIs de pago, leer PDF fácil, salir en Compartir,
Google Drive y OneDrive fáciles, y extras llamativos. `PLAN_DESARROLLO.md` lo escribió otra IA: sirve de
referencia, pero tiene datos sin verificar y estos objetivos mandan sobre él.

Trato: español sencillo, pasos exactos, sin preguntas obvias.

## Reglas obligatorias

1. No ejecutar `git push`, ni abrir PR o issues, salvo que el usuario lo pida. Nunca a los repositorios de Euro-Office (`origin`).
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
build/scripts/local-gradle.sh :core:testDebugUnitTest :libtoolkit:testDebugUnitTest :libgeditors:testDebugUnitTest :libeditors:testDebugUnitTest :appmanager:testDebugUnitTest :feature_local_ai:testDebugUnitTest :feature_pdf_tools:testDebugUnitTest :feature_ocr:testDebugUnitTest :appmanager:assembleDebug
```

- APK para el celular: `documents-app-android/app_manager/appmanager/build/outputs/apk/debug/androffice-*-arm64-v8a-debug.apk`.
  Se entrega copiado en la carpeta Descargas como `Androffice-faseN.apk`. Se instala encima, sin desinstalar.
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

**Arquitectura:** módulo Gradle `:feature_local_ai` en `documents-app-android/app_manager/feature_local_ai`.

1. `AiModel`: catálogo de la tabla. `ModelStore`: descarga con `DownloadManager` a `getExternalFilesDir("models")/<archivo>.part`,
   verifica tamaño y SHA-256, y solo entonces renombra. Borrar, cancelar, aviso de Wi-Fi y de espacio libre.
2. `DocumentChunks`: parte el texto para que quepa en el modelo. `Prompts`: resumir, preguntar, corregir, traducir.
   Documentos largos: resumir por partes y luego resumir los resúmenes; para preguntas, elegir las partes con más palabras en común.
3. `AssistantActivity`, en el proceso aparte `android:process=":ai"`: si el modelo agota la memoria, el editor y los cambios
   sin guardar no se caen. El texto llega en un archivo de la caché (no en el Intent: límite de 1 MB) y vuelve como resultado.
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
4. Tema AMOLED: los colores están en `values-night/colors.xml` (XML) y en `libcompose` (`ManagerNightColors`); hay que cambiar ambos. El bloqueo con código y huella ya existe en la app: revisarlo antes de rehacerlo.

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
