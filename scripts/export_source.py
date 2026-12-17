"""Export only source files selected here. No tools, signing keys or saved sessions."""
import argparse
from pathlib import Path
import re
import tempfile
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo
import assets

ROOT = assets.ROOT
FILES = (
    ".gitignore", "README.md", "BUILDING.md", "CALIBRATION.md", "AndroidManifest.xml", "build.sh",
    "scripts/assets.py", "scripts/export_source.py", "scripts/prepare.py",
    "scripts/calibrate.py", "tests/replay.py", "tests/run.sh",
    "src/Battle.java", "src/Bridge.java", "src/Dashboard.java", "src/EntryLogin.java",
    "src/Instances.java", "src/Keep.java", "src/LearnedButton.java", "src/Main.java",
    "src/Pad.java", "src/Preparation.java", "src/Preview.java", "src/Rosters.java",
    "src/Tasks.java", "src/TouchTargets.java", "src/Vision.java",
    "tests/BattleTest.java", "tests/InstancesTest.java", "tests/LearnedButtonTest.java",
    "tests/Replay.java", "tests/TouchTargetsTest.java",
)
PRIVATE = re.compile(
    r"/(?:Users|home)/[^/\s]+/|-----BEGIN [A-Z ]*PRIVATE KEY-----"
    r"|\b(?:github_pat_|gh[pousr]_)[A-Za-z0-9_]{20,}"
    r"|\badb\s+-s\s+[A-Za-z0-9_.-]{6,}"
)


def read_source(path):
    label = path.relative_to(ROOT).as_posix()
    if not path.is_file() or path.resolve() != path:
        raise SystemExit(f"白名单文件缺失或为符号链接 {label}")
    data = path.read_bytes()
    text = data.decode("utf-8")
    if "\x00" in text or PRIVATE.search(text):
        raise SystemExit(f"发现疑似敏感信息或二进制文件，停止导出 {label}")
    return data


def export(with_assets):
    files = {name: read_source(ROOT / name) for name in FILES}
    name = "DualLab-source.zip"
    if with_assets:
        name = "DualLab-local-source.zip"
        # Only include the locked local files; ignore DUAL_ASSETS and any extras.
        snapshot = assets.private_assets()
        files["scripts/assets.sha256"] = read_source(assets.LOCK)
        for label, data in snapshot.items():
            files["assets/" + label] = data
    dist = ROOT / "dist"
    if dist.is_symlink():
        raise SystemExit("请勿为 dist 使用符号链接")
    dist.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=dist) as tmp:
        output = Path(tmp) / name
        with ZipFile(output, "w") as archive:
            for label, data in sorted(files.items()):
                info = ZipInfo(label)
                info.create_system = 3
                info.external_attr = 0o100644 << 16
                archive.writestr(info, data, compress_type=ZIP_DEFLATED)
        output.replace(dist / name)
    print(f"已导出 {len(files)} 个文件到 dist/{name}")
    if with_assets:
        print("包含本地识图素材，仅用于私有备份。分享前请核实相关授权。")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--with-assets", action="store_true", help="额外包含校验过的模板，仅供本地备份")
    export(parser.parse_args().with_assets)
