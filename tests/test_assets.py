"""Offline checks for versioned recognition assets and source export."""
import os
from pathlib import Path
import shutil
import sys
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "scripts"))
import assets
import export_source
import verify_apk
import verify_realm


class DistributionTest(unittest.TestCase):
    def test_asset_directory_alias(self):
        for current, legacy, expected in (("new", "", "new"), ("", "old", "old"), ("new", "old", "new")):
            with self.subTest(current=current, legacy=legacy), \
                    patch.dict(os.environ, CC_ASSETS=current, DUAL_ASSETS=legacy), \
                    patch.object(assets, "custom_assets") as custom:
                assets.collect()
                custom.assert_called_once_with(Path(expected))

    def test_contributor_files(self):
        # Keep the public instructions, templates and their links usable in source exports.
        expected = {"CONTRIBUTING.md", "SECURITY.md", "docs/contributing-assets.md",
                    ".github/ISSUE_TEMPLATE/bug.md", ".github/ISSUE_TEMPLATE/feature.md",
                    ".github/ISSUE_TEMPLATE/config.yml", ".github/pull_request_template.md",
                    ".github/workflows/pr.yml"}
        self.assertFalse(expected.difference(export_source.FILES))
        for name in expected:
            self.assertTrue(export_source.read_source(ROOT / name))

    def test_gradle_sources(self):
        required = {"gradlew", "gradlew.bat", "settings.gradle", "build.gradle", "gradle.properties",
                    "gradle/wrapper/gradle-wrapper.properties", "docs/compose-plan.md", "src/Courtyard.kt",
                    "src/Home.kt", "src/PlanEditor.kt", "src/Records.kt", "src/PlanDraft.java",
                    "tests/PlanDraftTest.java"}
        self.assertFalse(required.difference(export_source.FILES))
        self.assertNotIn(export_source.WRAPPER, export_source.FILES)
        self.assertTrue(export_source.read_pinned(export_source.WRAPPER, export_source.WRAPPER_SHA256))
        with tempfile.TemporaryDirectory() as tmp, patch.object(export_source, "ROOT", Path(tmp).resolve()):
            wrapper = export_source.ROOT / export_source.WRAPPER
            wrapper.parent.mkdir(parents=True)
            wrapper.write_bytes(b"tampered")
            with self.assertRaisesRegex(SystemExit, "gradle-wrapper.jar"):
                export_source.read_pinned(export_source.WRAPPER, export_source.WRAPPER_SHA256)

    def test_realm_sources(self):
        required = {"src/RealmOptions.java", "src/RealmDue.java", "src/RealmReminders.java",
                    "src/RealmVision.java", "src/RealmEngine.java", "src/RealmFlow.java",
                    "tests/RealmDueTest.java", "tests/RealmOptionsTest.java", "tests/RealmEngineTest.java",
                    "tests/RealmVisionReplay.java", "tests/replay_realm.py", "tests/RealmFlowRegression.java",
                    "tests/check_realm.py", "scripts/verify_realm.py"}
        self.assertFalse(required.difference(export_source.FILES))
        self.assertNotIn("scripts/realm.sha256", export_source.FILES)
        allow = {line[2:] for line in (ROOT / ".gitignore").read_text().splitlines() if line.startswith("!/")}
        self.assertFalse((required | {"scripts/realm.sha256"}).difference(allow))
        if (ROOT / "scripts/realm.sha256").exists():
            pinned = set(verify_realm.collect(ROOT))
            self.assertEqual({name for name in allow if name.startswith(verify_realm.PREFIX)
                              and name != verify_realm.PREFIX}, pinned)

    def test_preview_disables_realm_receiver(self):
        with tempfile.TemporaryDirectory() as tmp, patch.object(verify_apk, "ROOT", Path(tmp).resolve()):
            scratch = verify_apk.ROOT
            apk = scratch / "preview.apk"
            with ZipFile(apk, "w"):
                pass
            badging = "package: name='dev.y700.duallab.preview' versionCode='7' versionName='0.4.0'"
            manifest = "".join(f'E: {tag} (line=1)\nA: android:name(0x01010003)="{name}"\n'
                               'A: android:enabled(0x0101000e)=false\n'
                               for tag, name in (("provider", "rikka.shizuku.ShizukuProvider"),
                                                 ("service", "dev.y700.duallab.Keep"),
                                                 ("receiver", "dev.y700.duallab.RealmReminders")))
            enabled = manifest.rsplit("false", 1)[0] + "true"
            with patch("builtins.print"), patch.object(verify_apk.subprocess, "run"), \
                    patch.object(verify_apk.subprocess, "check_output",
                                 side_effect=[badging, manifest, badging, enabled]):
                verify_apk.check_apk("preview", scratch, apk)
                with self.assertRaisesRegex(SystemExit, "RealmReminders"):
                    verify_apk.check_apk("preview", scratch, apk)

    def test_base_without_realm(self):
        with tempfile.TemporaryDirectory() as tmp, patch.object(verify_apk, "ROOT", Path(tmp).resolve()):
            scratch = verify_apk.ROOT
            verify_apk.stage_realm(scratch)
            self.assertFalse((scratch / "realm").exists())
            # An absent realm directory is valid only for source without bundled assets.
            (scratch / "scripts").mkdir()
            (scratch / "scripts/assets.sha256").touch()
            with self.assertRaises(SystemExit):
                verify_apk.stage_realm(scratch)

    @unittest.skipUnless((ROOT / "scripts/realm.sha256").exists(), "source without realm assets")
    def test_realm_staging_and_apk(self):
        files = verify_realm.collect(ROOT)
        expected = {"assets/realm/" + Path(name).name: data for name, data in files.items()}
        with tempfile.TemporaryDirectory() as tmp, patch.object(verify_apk, "ROOT", Path(tmp).resolve()):
            scratch = verify_apk.ROOT
            for name in (*files, "scripts/realm.sha256"):
                dest = scratch / name
                dest.parent.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(ROOT / name, dest)
            stage = scratch / "assets"
            stage.mkdir()
            verify_apk.stage_realm(stage)
            self.assertEqual({p.relative_to(scratch).as_posix(): p.read_bytes()
                              for p in (stage / "realm").iterdir()}, expected)
            apk = scratch / "check.apk"
            image = next(key for key in expected if key.endswith(".png"))
            for change in ("none", "missing", "extra", "replaced"):
                entries = dict(expected)
                if change == "missing":
                    del entries[image]
                elif change == "extra":
                    entries["assets/realm/personal.png"] = b"not a template"
                elif change == "replaced":
                    entries[image] = b"unverified"
                with ZipFile(apk, "w") as archive:
                    for name, data in entries.items():
                        archive.writestr(name, data)
                # Only the external Android SDK tools are simulated. Run the actual APK gate.
                badging = "package: name='dev.y700.duallab' versionCode='7' versionName='0.4.0'"
                with patch("builtins.print"), patch.object(verify_apk.subprocess, "run"), \
                        patch.object(verify_apk.subprocess, "check_output", side_effect=[badging, ""]):
                    if change == "none":
                        verify_apk.check_apk("debug", scratch, apk)
                        with self.assertRaises(ValueError):
                            verify_realm.verify_apk(apk, {})
                    else:
                        with self.assertRaisesRegex(SystemExit, "结界"):
                            verify_apk.check_apk("debug", scratch, apk)

            extra = scratch / "realm-assets/realm/personal.png"
            extra.write_bytes(b"do not stage")
            with self.assertRaises(SystemExit):
                verify_apk.check_inputs_realm()
            extra.unlink()
            item = scratch / next(key for key in files if key.endswith(".png"))
            item.write_bytes(b"tampered")
            with self.assertRaises(SystemExit):
                verify_apk.check_inputs_realm()
            item.unlink()
            item.symlink_to(stage / "realm" / item.name)
            with self.assertRaises(SystemExit):
                verify_apk.check_inputs_realm()

    def test_required_notices(self):
        for name in ("LICENSE", "NOTICE", *assets.THIRD_PARTY):
            self.assertIn(name, export_source.FILES)
            self.assertTrue(export_source.read_source(ROOT / name))

    @unittest.skipUnless(assets.LOCK.exists() or (assets.ASSETS / "templates.txt").exists(), "source without recognition pack")
    def test_package(self):
        pack = assets.bundled_assets()
        realm = verify_realm.collect(ROOT)
        with patch.dict(os.environ, CC_ASSETS=str(assets.ASSETS), DUAL_ASSETS=""):
            self.assertEqual(assets.collect(), pack)
        self.assertIn("OROCHI.png", assets.custom_assets(assets.ASSETS))
        for name, data in {**pack, **realm}.items():
            if not name.endswith(".png"):
                continue
            self.assertGreater(len(data), 8, name)
            self.assertEqual(data[:8], b"\x89PNG\r\n\x1a\n")
            offset = 8
            while offset < len(data):
                size = int.from_bytes(data[offset:offset+4], "big")
                kind = data[offset+4:offset+8]
                self.assertNotIn(kind, (b"eXIf", b"tEXt", b"iTXt", b"zTXt"), name)
                offset += 12 + size
                if kind == b"IEND":
                    break
            self.assertEqual(kind, b"IEND", name)
            self.assertEqual(offset, len(data), name)

        with tempfile.TemporaryDirectory() as tmp:
            scratch = Path(tmp).resolve()
            folder = scratch / "assets"
            folder.mkdir()
            for name, data in pack.items():
                (folder / name).write_bytes(data)
            (folder / "unrelated.png").write_bytes(b"do not export")
            for name in (*export_source.FILES, export_source.ICON, export_source.WRAPPER, "scripts/assets.sha256",
                         "scripts/realm.sha256", *realm):
                dest = scratch / name
                dest.parent.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(ROOT / name, dest)
            with patch.object(assets, "ASSETS", folder), patch.object(assets, "LOCK", scratch / "scripts/assets.sha256"), \
                    patch.object(export_source, "ROOT", scratch), patch.dict(os.environ, CC_ASSETS="never-read", DUAL_ASSETS="never-read"):
                files = set(export_source.FILES) | {export_source.ICON, export_source.WRAPPER}
                (scratch / "gradle/wrapper/unrelated.jar").write_bytes(b"do not export")
                for include, filename in [(True, "CourtyardCompanion-source.zip"), (False, "CourtyardCompanion-base-source.zip")]:
                    export_source.export(include)
                    with ZipFile(scratch / "dist" / filename) as z:
                        expected = files.copy()
                        if include:
                            expected.update(("scripts/assets.sha256", "scripts/realm.sha256", *realm))
                            for name, data in realm.items():
                                self.assertEqual(z.read(name), data)
                            expected.update("assets/" + key for key in pack)
                        self.assertEqual(set(z.namelist()), expected)
                        self.assertIsNone(z.testzip())
                        self.assertEqual(z.getinfo("gradlew").external_attr >> 16, 0o100755)
                        self.assertEqual(z.read(export_source.WRAPPER), (ROOT / export_source.WRAPPER).read_bytes())
                (scratch / "realm-assets/realm/personal.png").write_bytes(b"private")
                with self.assertRaises(SystemExit):
                    export_source.export(True)
                # A checkout with a manifest but no templates must never silently build a base APK.
                (folder / "templates.txt").unlink()
                with patch.dict(os.environ, CC_ASSETS="", DUAL_ASSETS=""), self.assertRaises(SystemExit):
                    assets.collect()
                (folder / "templates.txt").write_bytes(pack["templates.txt"])
                (folder / "OROCHI.png").write_bytes(b"tampered")
                with self.assertRaises(SystemExit):
                    assets.bundled_assets()


if __name__ == "__main__":
    unittest.main()
