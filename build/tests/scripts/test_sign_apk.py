# SPDX-FileCopyrightText: 2026 Euro-Office contributors
# SPDX-License-Identifier: AGPL-3.0-only

"""Tests of build/scripts/sign-apk.sh, with a stand-in for Android's apksigner."""

import os
import stat
import subprocess
import tempfile
import unittest

SCRIPT = os.path.join(os.path.dirname(__file__), "..", "..", "scripts", "sign-apk.sh")
# Only for these tests: it signs nothing that is published
PASSWORD = "only for the tests: not a secret"
CERTIFICATE = "0d6a7bd85babd5fd581b61dd874486f2f85be69d9ea0e73cc68aab5fab466a67"

# Notes how it was called; signing appends the certificate to the APK, verifying prints its digest
APKSIGNER = """#!/usr/bin/env bash
echo "$*" >> "$CALLS"
apk="${!#}"
if [ "$1" = sign ]; then
    while [ $# -gt 1 ]; do
        [ "$1" = --cert ] && cat "$2" >> "$apk"
        [ "$1" = --key ] && test -s "$2"
        shift
    done
else
    digest=$(sed -n '/BEGIN/,$p' "$apk" | openssl x509 -outform DER | sha256sum | cut -d' ' -f1)
    echo "Signer #1 certificate SHA-256 digest: $digest"
fi
"""


class SignApkTest(unittest.TestCase):

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.folder = folder.name
        self.apk = self.file("androffice-1-arm64-v8a-debug.apk", "an app\n")
        self.signer = self.file("apksigner", APKSIGNER)
        os.chmod(self.signer, stat.S_IRWXU)
        self.expected = os.path.join(self.folder, "expected")
        self.temporary = os.path.join(self.folder, "tmp")
        os.mkdir(self.temporary)

    def file(self, name, content):
        path = os.path.join(self.folder, name)
        with open(path, "w") as file:
            file.write(content)
        return path

    def read(self, name):
        with open(os.path.join(self.folder, name)) as file:
            return file.read()

    def run_script(self, *apks, password=None):
        environment = {
            "PATH": os.environ["PATH"], "HOME": self.folder, "TMPDIR": self.temporary, "APKSIGNER": self.signer,
            "CALLS": os.path.join(self.folder, "calls"), "SIGNING_CERTIFICATE": self.expected,
            "GITHUB_ACTIONS": "true", "GITHUB_STEP_SUMMARY": os.path.join(self.folder, "summary"),
        }
        if password is not None:
            environment["ANDROFFICE_SIGNING_PASSWORD"] = password
        result = subprocess.run(
            ["bash", SCRIPT, *apks], env=environment, stdin=subprocess.DEVNULL, capture_output=True, text=True)
        # Whatever happens, the key doesn't stay and the password isn't told
        self.assertEqual(os.listdir(self.temporary), [])
        if password:
            self.assertNotIn(password, result.stdout + result.stderr)
        return result

    def test_signs(self):
        result = self.run_script(self.apk, password=PASSWORD)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("BEGIN CERTIFICATE", self.read(os.path.basename(self.apk)))
        self.assertIn(CERTIFICATE, self.read("summary"))
        self.assertNotIn("::warning", result.stdout)
        # Nor on a command line, which others on the machine can see
        self.assertNotIn(PASSWORD, self.read("calls"))

    def test_without_a_password_it_says_so(self):
        for password in (None, ""):
            with self.subTest(password=password):
                apk = self.file("androffice-2-arm64-v8a-debug.apk", "an app\n")
                result = self.run_script(apk, password=password)
                self.assertEqual(result.returncode, 0, result.stderr)
                self.assertIn("::warning", result.stdout)
                self.assertIn("SIN la firma fija", self.read("summary"))
                # The file's name tells it too
                self.assertFalse(os.path.exists(apk))
                self.assertEqual(self.read("androffice-2-arm64-v8a-debug-sin-firma-fija.apk"), "an app\n")

    def test_a_weak_password_stops_it(self):
        result = self.run_script(self.apk, password="androffice")
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("::error", result.stdout)
        self.assertIn("20 caracteres", result.stdout)
        self.assertEqual(self.read(os.path.basename(self.apk)), "an app\n")

    def test_another_password_than_before_stops_it(self):
        self.file("expected", "0" * 64 + "\n")
        result = self.run_script(self.apk, password=PASSWORD)
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("::error", result.stdout)
        self.assertEqual(self.read(os.path.basename(self.apk)), "an app\n")
        self.file("expected", CERTIFICATE + "\n")
        self.assertEqual(self.run_script(self.apk, password=PASSWORD).returncode, 0)

    def test_without_apks_it_only_checks_the_password(self):
        self.assertEqual(self.run_script(password=PASSWORD).returncode, 0)
        self.assertNotEqual(self.run_script(password="androffice").returncode, 0)
        self.assertEqual(self.run_script().returncode, 0)
        self.assertFalse(os.path.exists(os.path.join(self.folder, "calls")))


if __name__ == "__main__":
    unittest.main()
