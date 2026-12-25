#!/bin/bash
# Renders documents the tests saved (in the engine's container)
out=build/work/engine-tests
for f in docs-equations.docx docs-equations-ready.docx docs-links.docx docs-drawing-layout.docx slides-format-tools.pptx cells-data-tools.xlsx docs-format-tools.docx docs-table-layout.docx docs-styles.docx docs-ruler.docx docs-shortcuts.docx; do
    [ -f $out/$f ] || continue
    d=build/work/imagenes/${f%.*}
    mkdir -p $d
    eo-render /package/bin $out/$f $d 1 >/dev/null 2>&1
done
