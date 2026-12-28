cd /src; P=.github/pesado
run() { echo "--- $*"; timeout ${T:-200} stdbuf -oL eo-render /package/bin "$@" 2>&1 | grep -v "namespace error" | cut -c1-900 | tail -60; echo "exit ${PIPESTATUS[0]}"; }
mkdir -p build/work/imagenes
for f in editors-engine/tests/documents/subset-fonts.pdf $P/pesado-libre.pdf $P/pesado-imagen.pdf; do n=$(basename $f .pdf); D=build/work/v-$n; mkdir -p $D $D-2 $D-3; echo "##### $n"
  run $f $D 1 $P/sonda-viejo.js $D/viejo.pdf; ls -la $D/viejo.pdf
  echo "## editar otra vez lo que guardo la version vieja"; run $D/viejo.pdf $D-2 1 $P/sonda4.js $D-2/nuevo.pdf
  echo "## y otra vez"; run $D-2/nuevo.pdf $D-3 1 $P/sonda4.js
  echo "@@PDF $n"; base64 -w 0 $D/viejo.pdf | fold -w 4000; echo; echo "@@FIN"
done
for f in $P/raro-*.pdf; do n=$(basename $f .pdf); D=build/work/r-$n; mkdir -p $D; echo "##### $n"; run $f $D 1 $P/sonda4.js $D/salida.pdf; done
for d in build/work/v-* build/work/r-*; do cp $d/page1-tiled.png build/work/imagenes/$(basename $d).png 2>/dev/null; done; true
