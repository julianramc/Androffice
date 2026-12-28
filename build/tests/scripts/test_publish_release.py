# SPDX-FileCopyrightText: 2026 Euro-Office contributors
# SPDX-License-Identifier: AGPL-3.0-only

"""Tests of build/scripts/publish-release.sh, with a stand-in for GitHub's gh: nothing is published."""

import hashlib
import os
import stat
import subprocess
import tempfile
import unittest

SCRIPT = os.path.join(os.path.dirname(__file__), "..", "..", "scripts", "publish-release.sh")

# Notes how it was called; $RELEASE is the release that is already there, with its files
GH = """#!/usr/bin/env bash
if [ "$1 $2" = "release view" ]; then
    [ "$3" = "${RELEASE%%:*}" ] || exit 1
    echo "${RELEASE#*:}"
    exit
fi
echo "$*" >> "$CALLS"
while [ $# -gt 1 ]; do [ "$1" = --notes-file ] && cat "$2" > "$CALLS.notes"; shift; done
"""


class PublishReleaseTest(unittest.TestCase):

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.folder = folder.name
        self.apks = os.path.join(self.folder, "apk")
        os.mkdir(self.apks)
        self.add("androffice-1.2.0-arm64-v8a-release.apk")
        self.add("androffice-1.2.0-x86_64-release.apk")
        gh = os.path.join(self.folder, "gh")
        with open(gh, "w") as file:
            file.write(GH)
        os.chmod(gh, stat.S_IRWXU)

    def add(self, name):
        with open(os.path.join(self.apks, name), "w") as file:
            file.write("the app of " + name)

    def run_script(self, *arguments, version="1.2.0", release="", **more):
        self.out = os.path.join(self.folder, "release")
        environment = {
            "PATH": self.folder + os.pathsep + os.environ["PATH"], "HOME": self.folder, "VERSION_NAME": version, "VERSION_CODE": "1020099",
            "CALLS": os.path.join(self.folder, "calls"), "RELEASE": release, "GITHUB_SHA": "abc123", **more,
        }
        return subprocess.run(["bash", SCRIPT, *arguments], env=environment, cwd=self.folder, capture_output=True, text=True)

    def calls(self, name="calls"):
        path = os.path.join(self.folder, name)
        if not os.path.exists(path):
            return ""
        with open(path) as file:
            return file.read()

    def test_publishes_the_apk_for_phones(self):
        result = self.run_script(self.apks)
        self.assertEqual(0, result.returncode, result.stderr)
        call = self.calls()
        self.assertIn("release create v1.2.0", call)
        self.assertIn("--target abc123", call)
        self.assertNotIn("--draft", call)
        self.assertNotIn("--prerelease", call)
        self.assertEqual(["SHA256SUMS", "androffice-1.2.0-arm64-v8a.apk"], sorted(os.listdir(self.out)))
        with open(os.path.join(self.out, "SHA256SUMS")) as file:
            digest = hashlib.sha256(b"the app of androffice-1.2.0-arm64-v8a-release.apk").hexdigest()
            self.assertEqual(digest + "  androffice-1.2.0-arm64-v8a.apk\n", file.read())
        self.assertIn("1020099", self.calls("calls.notes"))

    def test_versions_that_are_not_final_say_so(self):
        os.rename(os.path.join(self.apks, "androffice-1.2.0-arm64-v8a-release.apk"), os.path.join(self.apks, "androffice-1.3.0-beta.1-arm64-v8a-release.apk"))
        self.assertEqual(0, self.run_script(self.apks, version="1.3.0-beta.1").returncode)
        self.assertIn("--prerelease", self.calls())

    def test_a_draft_is_only_seen_by_its_author(self):
        self.assertEqual(0, self.run_script(self.apks, DRAFT="true").returncode)
        self.assertIn("--draft", self.calls())

    def test_a_release_made_by_hand_gets_the_files(self):
        self.assertEqual(0, self.run_script(self.apks, release="v1.2.0:").returncode)
        self.assertIn("release upload v1.2.0", self.calls())
        self.assertNotIn("create", self.calls())

    def test_a_published_version_is_not_replaced(self):
        result = self.run_script(self.apks, release="v1.2.0:androffice-1.2.0-arm64-v8a.apk")
        self.assertNotEqual(0, result.returncode)
        self.assertIn("VERSION", result.stderr + result.stdout)
        self.assertEqual("", self.calls())

    def test_without_apks_it_only_checks(self):
        self.assertEqual(0, self.run_script().returncode)
        self.assertNotEqual(0, self.run_script(release="v1.2.0:androffice-1.2.0-arm64-v8a.apk").returncode)
        self.assertEqual("", self.calls())

    def test_the_tag_has_to_be_the_one_of_the_version(self):
        result = self.run_script(GITHUB_REF_TYPE="tag", GITHUB_REF_NAME="v1.1.0")
        self.assertNotEqual(0, result.returncode)
        self.assertEqual(0, self.run_script(GITHUB_REF_TYPE="tag", GITHUB_REF_NAME="v1.2.0").returncode)

    def test_an_apk_without_the_fixed_signature_is_not_published(self):
        os.rename(os.path.join(self.apks, "androffice-1.2.0-arm64-v8a-release.apk"), os.path.join(self.apks, "androffice-1.2.0-arm64-v8a-release-sin-firma-fija.apk"))
        self.assertNotEqual(0, self.run_script(self.apks).returncode)
        self.assertEqual("", self.calls())


if __name__ == "__main__":
    unittest.main()
