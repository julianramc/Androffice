#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 Euro-Office contributors
# SPDX-License-Identifier: AGPL-3.0-only

# Publishes the app as a GitHub release (in CI, .github/workflows/release.yml): publish-release.sh
# FOLDER, with the signed release APKs that CI built. Only the one for phones, arm64-v8a, is
# published, with its checksum in release/. Without a folder it only checks that VERSION can be
# published: a version is never replaced, as phones wouldn't know that it's another one.
#
# VERSION_NAME and VERSION_CODE come from version.sh. The tag is v<VERSION_NAME>; it's made here
# unless the run is of a tag. DRAFT=true leaves the release for its author to publish. Needs gh and
# its GH_TOKEN.
set -euo pipefail

tag="v$VERSION_NAME"
# For who reads the run on GitHub
stop() { if [ "${GITHUB_ACTIONS:-}" = true ]; then echo "::error title=Release::$1"; else echo "$1" >&2; fi; exit 1; }

if [ "${GITHUB_REF_TYPE:-}" = tag ] && [ "$GITHUB_REF_NAME" != "$tag" ]; then
    stop "La etiqueta $GITHUB_REF_NAME no coincide con el archivo VERSION, que dice $VERSION_NAME."
fi
# One that somebody made by hand, still without the app, gets it
exists=false
if files=$(gh release view "$tag" --json assets --jq '.assets[].name' 2> /dev/null); then
    exists=true
    case "$files" in *.apk*) stop "La versión $VERSION_NAME ya está publicada: sube el número en el archivo VERSION." ;; esac
fi
[ $# -gt 0 ] || exit 0

apk=$(find "$1" -name "*-arm64-v8a-release.apk")
[ -f "$apk" ] || stop "Falta el APK de arm64-v8a con la firma fija."
rm -rf release
mkdir release
name="androffice-$VERSION_NAME-arm64-v8a.apk"
cp "$apk" "release/$name"
(cd release && sha256sum -- "$name" > SHA256SUMS)

notes=$(mktemp)
trap 'rm -f "$notes"' EXIT
cat > "$notes" <<EOF
**Español.** Androffice $VERSION_NAME para celulares y tabletas Android de 64 bits. Descarga \`$name\` y ábrelo: se instala encima de la versión anterior, sin perder tus documentos.

**English.** Androffice $VERSION_NAME for 64-bit Android phones and tablets. Download \`$name\` and open it: it installs over the version before, and your documents stay.

Version code $VERSION_CODE. SHA-256: \`$(cut -d ' ' -f 1 release/SHA256SUMS)\`
EOF

options=()
[[ $VERSION_NAME != *-* ]] || options+=(--prerelease)
[ "${DRAFT:-false}" != true ] || options+=(--draft)
if $exists; then
    gh release upload "$tag" release/*
elif [ "${GITHUB_REF_TYPE:-}" = tag ]; then
    gh release create "$tag" release/* --verify-tag --title "Androffice $VERSION_NAME" "${options[@]}" --notes-file "$notes"
else
    gh release create "$tag" release/* --target "$GITHUB_SHA" --title "Androffice $VERSION_NAME" "${options[@]}" --notes-file "$notes"
fi
echo "published: $name"
