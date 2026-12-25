#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Euro-Office contributors
# SPDX-License-Identifier: AGPL-3.0-only

"""The key and certificate the app is signed with, made from one password.

Android updates an app only with one signed with the same certificate. A keystore would be a file
to keep safe and to have at hand; this makes the same key and certificate from the password each
time, so the password is all there is to keep: it is the key. Who has it, or guesses it, can sign
an update of the app, and anyone can try guesses against a published APK. So short ones are
refused, and each try takes seconds and a gigabyte of memory (scrypt).

Nothing here may change what a password gives: the apps signed before couldn't be updated any
more (test_signing_key.py keeps one result).

Usage: signing_key.py FOLDER writes key.pk8 and certificate.pem there, for apksigner, from the
password in ANDROFFICE_SIGNING_PASSWORD. Only Python's standard library is needed.
"""

import base64
import hashlib
import hmac
import os
import sys
import unicodedata

VARIABLE = "ANDROFFICE_SIGNING_PASSWORD"
MIN_LENGTH = 20
MIN_DIFFERENT = 10
# The exit code that tells it is too weak
WEAK = 3

# The curve P-256 (FIPS 186-4)
P = 0xFFFFFFFF00000001000000000000000000000000FFFFFFFFFFFFFFFFFFFFFFFF
A = P - 3
N = 0xFFFFFFFF00000000FFFFFFFFFFFFFFFFBCE6FAADA7179E84F3B9CAC2FC632551
G = (
    0x6B17D1F2E12C4247F8BCE6E563A440F277037D812DEB33A0F4A13945D898C296,
    0x4FE342E2FE1A7F9B8EE7EB4A7C0F9E162BCE33576B315ECECBB6406837BF51F5,
)


class WeakPassword(Exception):
    """The password is too easy to guess."""


def clean(password):
    # As typed or pasted on any device: without line ends or spaces around it, and with accents
    # written one way
    return unicodedata.normalize("NFC", password.strip())


def check(password):
    password = clean(password)
    if len(password) < MIN_LENGTH or len(set(password.casefold())) < MIN_DIFFERENT:
        raise WeakPassword(
            f"the password needs {MIN_LENGTH} characters or more, {MIN_DIFFERENT} of them different")


# ---------------------------------------------------------------------------------
# ECDSA


def _add(a, b):
    if a is None or b is None:
        return a or b
    if a[0] == b[0]:
        if (a[1] + b[1]) % P == 0:
            return None
        slope = (3 * a[0] * a[0] + A) * pow(2 * a[1], -1, P) % P
    else:
        slope = (b[1] - a[1]) * pow(b[0] - a[0], -1, P) % P
    x = (slope * slope - a[0] - b[0]) % P
    return x, (slope * (a[0] - x) - a[1]) % P


def _times(factor, point):
    result = None
    while factor:
        if factor & 1:
            result = _add(result, point)
        point = _add(point, point)
        factor >>= 1
    return result


def public_point(key):
    return _times(key, G)


def sign(key, message):
    """(r, s) for SHA-256, with the nonce RFC 6979 gives: the same each time."""
    digest = hashlib.sha256(message).digest()
    number = int.from_bytes(digest, "big")
    seed = key.to_bytes(32, "big") + (number % N).to_bytes(32, "big")
    v, k = b"\x01" * 32, b"\x00" * 32
    for step in (b"\x00", b"\x01"):
        k = hmac.digest(k, v + step + seed, "sha256")
        v = hmac.digest(k, v, "sha256")
    while True:
        v = hmac.digest(k, v, "sha256")
        nonce = int.from_bytes(v, "big")
        if 0 < nonce < N:
            r = _times(nonce, G)[0] % N
            s = pow(nonce, -1, N) * (number + r * key) % N
            if r and s:
                return r, s
        k = hmac.digest(k, v + b"\x00", "sha256")
        v = hmac.digest(k, v, "sha256")


# ---------------------------------------------------------------------------------
# DER


def _der(tag, *parts):
    content = b"".join(parts)
    if len(content) < 0x80:
        length = bytes([len(content)])
    else:
        size = (len(content).bit_length() + 7) // 8
        length = bytes([0x80 | size]) + len(content).to_bytes(size, "big")
    return bytes([tag]) + length + content


def _integer(value):
    return _der(0x02, value.to_bytes(value.bit_length() // 8 + 1, "big"))


def _bits(content):
    return _der(0x03, b"\x00" + content)


EC_PUBLIC_KEY = bytes.fromhex("06072a8648ce3d0201")
PRIME256V1 = bytes.fromhex("06082a8648ce3d030107")
ECDSA_WITH_SHA256 = _der(0x30, bytes.fromhex("06082a8648ce3d040302"))
KEY_ALGORITHM = _der(0x30, EC_PUBLIC_KEY, PRIME256V1)
COMMON_NAME = bytes.fromhex("0603550403")


def _public(key):
    x, y = public_point(key)
    return b"\x04" + x.to_bytes(32, "big") + y.to_bytes(32, "big")


def private_key(key):
    """PKCS #8."""
    ec_key = _der(0x30, _integer(1), _der(0x04, key.to_bytes(32, "big")), _der(0xA1, _bits(_public(key))))
    return _der(0x30, _integer(0), KEY_ALGORITHM, _der(0x04, ec_key))


def certificate(key):
    """X.509 v1, self-signed, as Android's own tools make them."""
    name = _der(0x30, _der(0x31, _der(0x30, COMMON_NAME, _der(0x0C, b"Androffice"))))
    validity = _der(0x30, _der(0x17, b"260101000000Z"), _der(0x18, b"20760101000000Z"))
    subject_key = _der(0x30, KEY_ALGORITHM, _bits(_public(key)))
    content = _der(0x30, _integer(1), ECDSA_WITH_SHA256, name, validity, name, subject_key)
    r, s = sign(key, content)
    return _der(0x30, content, ECDSA_WITH_SHA256, _bits(_der(0x30, _integer(r), _integer(s))))


def pem(der):
    text = base64.b64encode(der).decode("ascii")
    body = "\n".join(text[i:i + 64] for i in range(0, len(text), 64))
    return f"-----BEGIN CERTIFICATE-----\n{body}\n-----END CERTIFICATE-----\n"


# ---------------------------------------------------------------------------------


def make(password):
    """The private key (PKCS #8) and the certificate, both DER, that belong to a password."""
    seed = hashlib.scrypt(
        clean(password).encode("utf-8"), salt=b"Androffice APK signing key 1",
        n=2 ** 20, r=8, p=1, maxmem=2 ** 31 - 1, dklen=48)
    key = int.from_bytes(seed, "big") % (N - 1) + 1
    return private_key(key), certificate(key)


def main(arguments):
    if len(arguments) != 1:
        sys.exit(__doc__)
    password = os.environ.get(VARIABLE, "")
    try:
        check(password)
    except WeakPassword as error:
        print(f"{VARIABLE}: {error}", file=sys.stderr)
        sys.exit(WEAK)
    key, public = make(password)
    for name, content in (("key.pk8", key), ("certificate.pem", pem(public).encode("ascii"))):
        path = os.path.join(arguments[0], name)
        # Readable by its owner only
        with os.fdopen(os.open(path, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600), "wb") as file:
            file.write(content)


if __name__ == "__main__":
    main(sys.argv[1:])
