echo "== 1 MB of stack"; ulimit -s 1024; ulimit -s
OUT_DIR=build/work/stack-tests editors-engine/tests/run.sh eo-render /package/bin 2>&1 | grep -v "^ok" | head -60
for f in document-templates/sample/*.pdf; do for s in 1024 8192; do (ulimit -s $s 2>/dev/null; mkdir -p build/work/st; echo "== $f $s"; timeout 300 eo-render /package/bin "$f" build/work/st 0.5 2>&1 | tail -4 | cut -c1-200; echo "exit ${PIPESTATUS[0]}"); done; done
