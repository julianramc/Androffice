cd /src; P=.github/pesado
run() { echo "--- $*"; timeout ${T:-280} stdbuf -oL eo-render /package/bin "$@" 2>&1 | grep -v "namespace error" | cut -c1-700 | tail -40; echo "exit ${PIPESTATUS[0]}"; }
for f in $P/pesado-imagen.pdf $P/pesado-trazos.pdf $P/muchos-*.pdf; do n=$(basename $f .pdf); D=build/work/p-$n; mkdir -p $D; echo "##### $n"; run $f $D 1 $P/sonda3.js $D/salida.pdf; done
mkdir -p build/work/imagenes; for d in build/work/p-*; do cp $d/page1-tiled.png build/work/imagenes/$(basename $d).png 2>/dev/null; done; true
