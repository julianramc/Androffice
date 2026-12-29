#!/bin/bash
# Real PDFs to try, out of the test files of packages on PyPI (only read, nothing is installed or run)
set -e
mkdir -p "$1/dl" "$1/x"; here=$(cd "$(dirname "$0")" && pwd)
cd "$1/dl"; xargs -P4 -n1 curl -fsSLO --retry 3 < "$here/urls.txt"; sha256sum -c "$here/sums.txt"
for f in *.tar.gz; do n=$(basename $f .tar.gz); mkdir -p "../x/$n"; tar xzf $f -C "../x/$n" --wildcards --no-same-owner '*.pdf' 2>/dev/null || true; done
