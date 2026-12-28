cd /src; P=.github/pesado
run() { echo "--- $*"; timeout ${T:-120} stdbuf -oL eo-render /package/bin "$@" > build/work/x.log 2>&1; r=$?; grep "^@@\|PASS\|THROWS\|rror" build/work/x.log | grep -v "namespace error" | cut -c1-400 | head -40; echo "exit $r"; }
mkdir -p build/work/imagenes
for f in $P/estr-*.pdf $P/pesado-*.pdf $P/raro-*.pdf editors-engine/tests/documents/subset-fonts.pdf editors-engine/tests/documents/links.pdf; do n=$(basename $f .pdf); D=build/work/e-$n; mkdir -p $D $D-0; echo "##### $n"
  run $f $D-0 1; run $f $D 1 $P/sonda4.js $D/salida.pdf
  cp $D-0/page1-tiled.png build/work/imagenes/$n-0.png; cp $D/page1-tiled.png build/work/imagenes/$n-1.png; done; true
