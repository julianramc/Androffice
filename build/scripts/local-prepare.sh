#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 Euro-Office contributors
# SPDX-License-Identifier: AGPL-3.0-only

# Puts what the editors' native build needs into build/out, without Docker: the prebuilt core
# (from core's build cache), sdkjs' bundles and the dictionaries. Runs in Linux or Git Bash; needs
# git, python, node and npm. Only needed again when core, sdkjs or the dictionaries change.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$root"
out=build/out
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
native() { if command -v cygpath > /dev/null; then cygpath -m "$1"; else echo "$1"; fi; }
retry() { for _ in 1 2 3 4 5 6 7 8; do "$@" && return; sleep 3; done; return 1; }

for abi in arm64-v8a x86_64; do
    retry python core/scripts/core_package.py fetch --core core --platform "android-$abi" \
        --product android --dest "build/core-prebuilt/$abi"
    rm -rf "$out/core-android/$abi"
    mkdir -p "$out/core-android"
    cp -r "build/core-prebuilt/$abi" "$out/core-android/"
done

# As in sdkjs/.docker/sdkjs.bake.Dockerfile (sdkjs-native), in a copy
mkdir -p "$work/app" "$work/sdkjs-forms"
git -C sdkjs -c core.autocrlf=false archive HEAD | tar x -C "$work/app"
git -C sdkjs-forms -c core.autocrlf=false archive HEAD | tar x -C "$work/sdkjs-forms"
(
    cd "$work/app/build"
    retry npm ci --no-audit --no-fund
    SDK_ADDONS="$(native "$work/sdkjs-forms")" SKIP_DEVELOP=1 BUILD_ROOT="$(native "$work/package")" npm run build
)
deploy="$work/package/sdkjs"
rm -rf "$out/sdkjs"
mkdir -p "$out"/sdkjs/{word,slide,cell} "$out"/sdkjs/common/{Native,libfont/engine,SmartArts,Charts} "$out/sdkjs/pdf/src/engine"
for editor in word slide cell; do
    cp "$deploy/$editor/sdk-all-min.js" "$deploy/$editor/sdk-all.js" "$out/sdkjs/$editor/"
done
cp -r "$deploy/slide/themes" "$out/sdkjs/slide/"
cp "$deploy"/common/Native/*.js "$out/sdkjs/common/Native/"
cp "$deploy/common/libfont/engine/fonts_native.js" "$out/sdkjs/common/libfont/engine/"
cp "$deploy/pdf/src/engine/drawingfile_native.js" "$out/sdkjs/pdf/src/engine/"
cp -r "$work/app/common/SmartArts/SmartArtDrawing" "$work/app/common/SmartArts/SmartArtData" "$out/sdkjs/common/SmartArts/"
cp "$work/app/common/Charts/ChartStyles.js" "$out/sdkjs/common/Charts/"
cp "$work/app/3DPARTY.md" "$out/sdkjs/"

# As in build/android.Dockerfile (dictionaries)
mkdir -p "$work/dictionaries"
git -C dictionaries -c core.autocrlf=false archive HEAD | tar x -C "$work/dictionaries"
python - "$(native "$work/dictionaries")" "$out/dictionaries" "$(git rev-parse HEAD:dictionaries)" <<'PY'
import hashlib, json, os, re, shutil, sys
source, out, commit = sys.argv[1:4]
languages, files = {}, {}
for name in sorted(os.listdir(source)):
    paths = [os.path.join(source, name, name + e) for e in (".aff", ".dic", ".json")]
    if not all(map(os.path.isfile, paths)):
        continue
    with open(paths[2], encoding="utf8") as f:
        text = f.read()
    languages[name] = [int(code) for code in re.findall(r"\d+", text[text.rindex("["):text.rindex("]")])]
    for path in paths[:2]:
        with open(path, "rb") as f:
            data = f.read()
        files[os.path.basename(path)] = {"size": len(data), "sha256": hashlib.sha256(data).hexdigest()}
os.makedirs(os.path.join(out, "en_US"), exist_ok=True)
for e in (".aff", ".dic"):
    shutil.copy(os.path.join(source, "en_US", "en_US" + e), os.path.join(out, "en_US"))
with open(os.path.join(out, "index.json"), "w", newline="\n") as f:
    json.dump({"commit": commit, "url": "https://raw.githubusercontent.com/Euro-Office/dictionaries",
               "languages": languages, "files": files}, f)
PY
echo "Ready: build/scripts/local-gradle.sh :appmanager:assembleDebug"
