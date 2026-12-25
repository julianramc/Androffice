#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 Euro-Office contributors
# SPDX-License-Identifier: AGPL-3.0-only

# Signs APKs with the app's own key (signing_key.py) instead of the temporary one of the build, so
# that a new version installs over the last one: sign-apk.sh APK ...
#
# The key comes from the password in ANDROFFICE_SIGNING_PASSWORD (in CI a secret of the
# repository); in a terminal it asks for it. Without one the APKs stay as they are, and their
# names and a warning say so. Without APKs it only checks the password.
#
# build/signing-certificate.sha256, if there, has the certificate of the versions before (it is
# public: it is in each APK): with another password it stops, as the APK wouldn't update them.
# Needs python and the Android SDK's apksigner; also runs in Git Bash.
set -euo pipefail

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
expected="${SIGNING_CERTIFICATE:-$here/../signing-certificate.sha256}"

native() { if command -v cygpath > /dev/null; then cygpath -m "$1"; else echo "$1"; fi; }
# For who reads the run on GitHub
tell() { if [ "${GITHUB_ACTIONS:-}" = true ]; then echo "::$1 title=$2::$3"; else echo "$2: $3" >&2; fi; }
summary() { [ -z "${GITHUB_STEP_SUMMARY:-}" ] || printf '%s\n' "$@" >> "$GITHUB_STEP_SUMMARY"; }
digest_of() { sed -n 's/^.*certificate SHA-256 digest: *\([0-9a-f]\{64\}\).*$/\1/p' | sort -u; }

find_apksigner() {
    if [ -n "${APKSIGNER:-}" ]; then echo "$APKSIGNER"; return; fi
    local found
    found=$(find "${ANDROID_HOME:-${LOCALAPPDATA:-$HOME}/Android/Sdk}/build-tools" -maxdepth 2 \
        \( -name apksigner -o -name apksigner.bat \) 2> /dev/null | sort -V | tail -1)
    [ -n "$found" ] || found=$(command -v apksigner) || { echo "apksigner not found: set ANDROID_HOME" >&2; exit 1; }
    echo "$found"
}

password="${ANDROFFICE_SIGNING_PASSWORD:-}"
unset ANDROFFICE_SIGNING_PASSWORD
if [ -z "$password" ] && [ -t 0 ]; then
    read -rsp "Contraseña de la firma: " password
    echo >&2
fi

if [ -z "$password" ]; then
    [ $# -gt 0 ] || { echo "no signing password: the APK will have a temporary signature"; exit 0; }
    tell warning "APK sin la firma fija" "Falta el secreto ANDROFFICE_SIGNING_PASSWORD: este APK no se puede instalar encima de otro."
    for apk in "$@"; do mv "$apk" "${apk%.apk}-sin-firma-fija.apk"; done
    summary "## APK SIN la firma fija" "" \
        "Falta el secreto \`ANDROFFICE_SIGNING_PASSWORD\` del repositorio. El APK sirve, pero trae una firma temporal: para instalarlo hay que desinstalar antes la versión anterior, y la siguiente tampoco se instalará encima de esta."
    exit 0
fi

python=$(command -v python3 || command -v python)
keys=$(mktemp -d)
trap 'rm -rf "$keys"' EXIT
ANDROFFICE_SIGNING_PASSWORD="$password" "$python" "$(native "$here/signing_key.py")" "$(native "$keys")" || {
    [ $? -ne 3 ] || tell error "Contraseña de la firma" "Es fácil de adivinar: necesita 20 caracteres o más, y al menos 10 distintos."
    exit 1
}
certificate=$(openssl x509 -in "$keys/certificate.pem" -outform DER | sha256sum | cut -d' ' -f1)
if [ -f "$expected" ] && [ "$(tr -d '[:space:]' < "$expected")" != "$certificate" ]; then
    tell error "Contraseña de la firma" "No es la misma que firmó las versiones anteriores: el APK no se instalaría encima de ellas."
    exit 1
fi
[ $# -gt 0 ] || exit 0

apksigner=$(find_apksigner)
for apk in "$@"; do
    "$apksigner" sign --key "$(native "$keys/key.pk8")" --cert "$(native "$keys/certificate.pem")" --v4-signing-enabled false "$apk"
    [ "$("$apksigner" verify --print-certs "$apk" | digest_of)" = "$certificate" ] ||
        { tell error "Firma del APK" "$(basename "$apk") no quedó con la firma fija."; exit 1; }
    echo "signed: $(basename "$apk")"
done
summary "## APK con la firma fija" "" "Se instala encima de cualquier versión con esta misma firma, sin perder datos." "" \
    "Certificado (SHA-256): \`$certificate\`"
