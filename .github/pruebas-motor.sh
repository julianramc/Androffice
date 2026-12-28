cd /src; P=.github/pesado
run() { echo "--- $*"; timeout ${T:-200} stdbuf -oL eo-render /package/bin "$@" 2>&1 | grep -v "namespace error" | cut -c1-900 | tail -40; echo "exit ${PIPESTATUS[0]}"; }
mkdir -p build/work/imagenes
for f in $P/estr-*.pdf; do n=$(basename $f .pdf); D=build/work/e-$n; mkdir -p $D; echo "##### $n"; run $f $D 1 $P/sonda4.js $D/salida.pdf; done
for d in build/work/e-*; do cp $d/page1-tiled.png build/work/imagenes/$(basename $d).png 2>/dev/null; done; true
