cd /src; editors-engine/tests/run.sh eo-render /package/bin
for f in .github/pesado/*.pdf document-templates/sample/sample.pdf; do s=$(date +%s%N); mkdir -p build/work/a; timeout 100 eo-render /package/bin $f build/work/a 0.3 > build/work/a.log 2>&1; echo "$(basename $f) exit $? $(( ($(date +%s%N) - s) / 1000000 )) ms"; done; true
