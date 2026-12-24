import json
import re
import unittest
from scripts.prepare_obtainium import (
    APP, ROOT, VARIANTS, asset_name, engineering_tasks, fingerprint, obtainium_configs, verify_apk,
)


class ObtainiumTests(unittest.TestCase):
    def setUp(self):
        self.cert = "a" * 64
        self.signing = f"Signer #1 certificate SHA-256 digest: {self.cert}"

    def badging(self, flavor):
        suffix = VARIANTS[flavor][1]
        return (f"package: name='{APP}.{suffix}' versionCode='2' "
                f"versionName='0.1.0-rc.1-{suffix}'\nsdkVersion:'26'\ntargetSdkVersion:'37'\n")

    def test_task_set_matches_registered_ci(self):
        workflow = (ROOT / ".github/workflows/android.yml").read_text()
        checks, packages = engineering_tasks()
        self.assertEqual(len(checks), 10)
        self.assertEqual(len(packages), 5)
        self.assertEqual(len(set(checks + packages)), 15)
        for task in checks + packages:
            self.assertIn(task, workflow)
        self.assertTrue(all("Debug" in task for task in checks))
        self.assertTrue(all(task.endswith("ResearchRelease") for task in packages))

    def test_exact_five_filters(self):
        configs = obtainium_configs()
        names = [asset_name(flavor) for flavor in VARIANTS]
        self.assertEqual(len({entry["id"] for entry in configs}), 5)
        for config, name in zip(configs, names):
            settings = json.loads(config["additionalSettings"])
            self.assertTrue(settings["includePrereleases"])
            self.assertEqual([x for x in names if re.search(settings["apkFilterRegEx"], x)], [name])

    def test_all_variants_match(self):
        for flavor in VARIANTS:
            verify_apk(self.badging(flavor), self.signing, flavor, 2, "0.1.0-rc.1", self.cert)

    def test_reject_wrong_package_version_sdk_debug_and_signer(self):
        good = self.badging("core")
        for bad in (good.replace(".core", ".eeg"), good.replace("versionCode='2'", "versionCode='3'"),
                    good.replace("targetSdkVersion:'37'", "targetSdkVersion:'36'"),
                    good + "application-debuggable\n"):
            with self.assertRaises(ValueError):
                verify_apk(bad, self.signing, "core", 2, "0.1.0-rc.1", self.cert)
        for bad in ("", self.signing.replace(self.cert, "b" * 64), self.signing + "\n" + self.signing):
            with self.assertRaises(ValueError):
                verify_apk(good, bad, "core", 2, "0.1.0-rc.1", self.cert)

    def test_certificate_normalized(self):
        self.assertEqual(fingerprint(":".join(["AA"] * 32)), self.cert)
        with self.assertRaises(ValueError):
            fingerprint("bad")


if __name__ == "__main__":
    unittest.main()
