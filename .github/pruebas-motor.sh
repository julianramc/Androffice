#!/bin/bash
out=build/work/engine-tests
for f in editors-engine/tests/documents/subset-fonts.pdf $out/pdf-editpage-fonts.pdf $out/pdf-editpage.pdf; do
    [ -f $f ] || continue
    d=build/work/imagenes/$(basename $f .pdf)
    mkdir -p $d
    eo-render /package/bin $f $d 1 >/dev/null 2>&1
done
