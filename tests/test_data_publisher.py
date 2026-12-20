"""Verify the tagged public baseline and run the real offline packager with in-memory test keys."""
from pathlib import Path
import os
import re
import shutil
import subprocess as sp
import sys
from tempfile import TemporaryDirectory
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "scripts"))
import data_baseline


def run(root):
    for name in ["build.gradle", "LICENSE", "NOTICE", "assets/daily.rules", "scripts/assets.sha256",
                 "scripts/resource-keys.properties", "src/EntryPatch.java", "src/EntryAnchors.java",
                 "src/AssetCheck.java", "src/AssetSource.java", "src/DataPack.java", "src/DailyRules.java"]:
        (root/name).parent.mkdir(exist_ok=True)
        shutil.copyfile(ROOT/name, root/name)
    for line in (root/"scripts/assets.sha256").read_text().splitlines():
        filename = line.split()[1]
        shutil.copyfile(ROOT/"assets"/filename, root/"assets"/filename)
    gradle = root/"build.gradle"
    gradle.write_text(re.sub(r"versionCode +[0-9]+", "versionCode 108", gradle.read_text()))
    # Supply only a local snapshot behind git commands. All parsing and file checks are production code.
    tag = root/"baseline"
    tag.mkdir()
    with patch.object(data_baseline,"read_git",side_effect=lambda ref,name:(root/name).read_bytes()), \
         patch.object(data_baseline.subprocess,"run",return_value=sp.CompletedProcess([],0)), \
         patch.object(data_baseline.subprocess,"check_output",return_value=b"") as tree:
        data_baseline.prepare("v0.3.2",tag)
        assert tree.call_args.args[0][-1] == "v1/b108/index.cc"
    assert (tag/"assets/templates.txt").read_bytes()==(root/"assets/templates.txt").read_bytes()
    sp.run(["java", "-cp", str(ROOT/"out/tests"), "dev.y700.duallab.ResourceKeysTest", "publisher"],
           cwd=root, env={"PATH":os.environ["PATH"]}, check=True, stdin=sp.DEVNULL)
    for prefix, revision, shard in (("stable",10,"v1/b108"),("test",9,"v1/test/b108")):
        dest = root/f"dist/data-{prefix}-b108-{revision}"
        for path in ("LICENSE","NOTICE",f"{shard}/NOTICE.txt",f"{shard}/OAS-LICENSE.txt",
                     f"{shard}/{revision}.ccdata",f"{shard}/index.cc"):
            assert (dest/path).is_file(), path
    assert not (root/"dist/data-stable-b108-11").exists()
    print("Offline resource publisher, public baseline, channel, revision and notices passed")


if __name__=="__main__":
    with TemporaryDirectory() as tmp:
        run(Path(tmp))
