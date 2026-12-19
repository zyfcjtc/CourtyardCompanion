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


class DistributionTest(unittest.TestCase):
    def test_asset_directory_alias(self):
        for current, legacy, expected in (("new", "", "new"), ("", "old", "old"), ("new", "old", "new")):
            with self.subTest(current=current, legacy=legacy), \
                    patch.dict(os.environ, CC_ASSETS=current, DUAL_ASSETS=legacy), \
                    patch.object(assets, "custom_assets") as custom:
                assets.collect()
                custom.assert_called_once_with(Path(expected))

    def test_required_notices(self):
        for name in ("LICENSE", "NOTICE", *assets.THIRD_PARTY):
            self.assertIn(name, export_source.FILES)
            self.assertTrue(export_source.read_source(ROOT / name))

    @unittest.skipUnless(assets.LOCK.exists() or assets.ASSETS.exists(), "source without recognition pack")
    def test_package(self):
        pack = assets.bundled_assets()
        with patch.dict(os.environ, CC_ASSETS=str(assets.ASSETS), DUAL_ASSETS=""):
            self.assertEqual(assets.collect(), pack)
        self.assertIn("OROCHI.png", assets.custom_assets(assets.ASSETS))
        for name, data in pack.items():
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
            for name in (*export_source.FILES, export_source.ICON, "scripts/assets.sha256"):
                dest = scratch / name
                dest.parent.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(ROOT / name, dest)
            with patch.object(assets, "ASSETS", folder), patch.object(assets, "LOCK", scratch / "scripts/assets.sha256"), \
                    patch.object(export_source, "ROOT", scratch), patch.dict(os.environ, CC_ASSETS="never-read", DUAL_ASSETS="never-read"):
                files = set(export_source.FILES) | {export_source.ICON}
                for include, filename in [(True, "CourtyardCompanion-source.zip"), (False, "CourtyardCompanion-base-source.zip")]:
                    export_source.export(include)
                    with ZipFile(scratch / "dist" / filename) as z:
                        expected = files.copy()
                        if include:
                            expected.add("scripts/assets.sha256")
                            expected.update("assets/" + key for key in pack)
                        self.assertEqual(set(z.namelist()), expected)
                        self.assertIsNone(z.testzip())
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
