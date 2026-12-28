cd /src; P=.github/pesado
run() { echo "--- $*"; timeout ${T:-150} stdbuf -oL eo-render /package/bin "$@" 2>&1 | grep -v "namespace error" | cut -c1-900 | tail -90; echo "exit ${PIPESTATUS[0]}"; }
for f in $P/*.pdf editors-engine/tests/documents/subset-fonts.pdf; do n=$(basename $f .pdf); D=build/work/p-$n; mkdir -p $D $D-2 $D-3 $D-4; echo "##### $n"
  run $f $D 2 $P/sonda.js $D/salida.pdf
  echo "## otra vez lo guardado"; run $D/salida.pdf $D-2 1 $P/sonda.js
  echo "## guardado como la version de antes"; run $f $D-3 1 $P/sonda-antes.js $D/antes.pdf; run $D/antes.pdf $D-4 1 $P/sonda.js
done
mkdir -p build/work/imagenes; for d in build/work/p-*; do cp $d/page1-tiled.png build/work/imagenes/$(basename $d).png 2>/dev/null; done; true
