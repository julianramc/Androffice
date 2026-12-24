#!/bin/bash
# Renders the documents the ink tests saved (in the engine's container)
out=build/work/engine-tests
for f in docs-ink.docx slides-ink.pptx cells-ink.xlsx pdf-ink.pdf; do
    [ -f $out/$f ] || continue
    d=build/work/imagenes/${f%.*}
    mkdir -p $d
    eo-render /package/bin $out/$f $d 1 >/dev/null 2>&1
    ls $d
done
