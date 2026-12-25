# SPDX-FileCopyrightText: 2026 Euro-Office contributors
# SPDX-License-Identifier: AGPL-3.0-only

"""Tests of build/scripts/signing_key.py: python3 -m unittest discover -s build/tests/scripts"""

import hashlib
import os
import shutil
import subprocess
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "..", "scripts"))

import signing_key  # noqa: E402

# Only for these tests: it signs nothing that is published
PASSWORD = "only for the tests: not a secret"


class SigningKeyTest(unittest.TestCase):

    def test_signs_as_rfc_6979_says(self):
        # RFC 6979, A.2.5: P-256 with SHA-256
        key = 0xC9AFA9D845BA75166B5C215767B1D6934E50C3DB36E89B127B8A622B120F6721
        self.assertEqual(signing_key.public_point(key), (
            0x60FED4BA255A9D31C961EB74C6356D68C049B8923B61FA6CE669622E60F29FB6,
            0x7903FE1008B8BC99A41AE9E95628BC64F2F1B20C2D7E9F5177A3C294D4462299,
        ))
        self.assertEqual(signing_key.sign(key, b"sample"), (
            0xEFD48B2AACB6A8FD1140DD9CD45E81D69D2C877B56AAF991C34D0EA84EAF3716,
            0xF7CB1C942D657C41D436C7A1B6E29F65F3E900DBB9AFF4064DC4AB2F843ACDA8,
        ))
        self.assertEqual(signing_key.sign(key, b"test"), (
            0xF1ABB023518351CD71D881567B1EA663ED3EFCF6C5132B354F28D3B0B7D38367,
            0x019F4113742A2B14BD25926B49C649155F267E60D3814B4C0CC84250E46F0083,
        ))

    def test_the_same_password_gives_the_same_signature(self):
        first = signing_key.make(PASSWORD)
        self.assertEqual(first, signing_key.make(PASSWORD))
        # Pasted with a line end or a space
        self.assertEqual(first, signing_key.make(f"  {PASSWORD}\r\n"))
        self.assertNotEqual(first, signing_key.make(PASSWORD + "."))

    def test_it_never_changes(self):
        # Apps signed with it can't be updated any more if this changes: never adjust the value
        _, certificate = signing_key.make(PASSWORD)
        self.assertEqual(hashlib.sha256(certificate).hexdigest(), "0d6a7bd85babd5fd581b61dd874486f2f85be69d9ea0e73cc68aab5fab466a67")

    def test_weak_passwords_are_refused(self):
        for weak in ("", "   ", "androffice", "a" * 40, "1234567890123456789", "abcabcabcabcabcabcabcabcabc"):
            with self.assertRaises(signing_key.WeakPassword, msg=weak):
                signing_key.check(weak)
        signing_key.check(PASSWORD)
        signing_key.check("caballo lámpara río tornillo")

    @unittest.skipUnless(shutil.which("openssl"), "needs openssl")
    def test_openssl_accepts_them(self):
        key, certificate = signing_key.make(PASSWORD)
        with tempfile.TemporaryDirectory() as folder:
            key_file, certificate_file = os.path.join(folder, "key"), os.path.join(folder, "certificate")
            with open(key_file, "wb") as file:
                file.write(key)
            with open(certificate_file, "w") as file:
                file.write(signing_key.pem(certificate))

            def openssl(*arguments):
                return subprocess.run(("openssl",) + arguments, check=True, capture_output=True, text=True).stdout

            openssl("pkey", "-inform", "DER", "-in", key_file, "-check", "-noout")
            self.assertEqual(
                openssl("pkey", "-inform", "DER", "-in", key_file, "-pubout"),
                openssl("x509", "-in", certificate_file, "-pubkey", "-noout"))
            openssl("verify", "-check_ss_sig", "-CAfile", certificate_file, certificate_file)
            self.assertRegex(openssl("x509", "-in", certificate_file, "-subject", "-noout"), "CN ?= ?Androffice")


if __name__ == "__main__":
    unittest.main()
