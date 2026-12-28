cd /src; editors-engine/tests/run.sh eo-render /package/bin; mkdir -p build/work/imagenes
for f in .github/pesado/estr-firmado.pdf editors-engine/tests/documents/signature-stamp.pdf; do n=$(basename $f .pdf); D=build/work/e-$n; mkdir -p $D $D-0; echo "##### $n"
  timeout 100 eo-render /package/bin $f $D-0 1 > build/work/x0.log 2>&1; echo "exit $?"; timeout 100 eo-render /package/bin $f $D 1 .github/pesado/sonda4.js $D/salida.pdf > build/work/x.log 2>&1; echo "exit $?"
  cp $D-0/page1-tiled.png build/work/imagenes/$n-0.png; cp $D/page1-tiled.png build/work/imagenes/$n-1.png; done; true
