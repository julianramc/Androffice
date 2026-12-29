# With the stack a thread of Android has when nothing is said (1 MB): what crashes there
echo "== 1 MB of stack"; ulimit -s 1024; ulimit -s
OUT_DIR=build/work/stack-tests editors-engine/tests/run.sh eo-render /package/bin 2>&1 | grep -v "^ok" | head -120
