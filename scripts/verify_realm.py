"""Pinned, APK-only recognition assets. Never copy captures, symlinks or unlisted files."""
import argparse
from hashlib import sha256
from pathlib import Path
import re
import struct
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
PREFIX = "realm-assets/realm/"


def collect(root=ROOT):
    root = Path(root)
    lock = root / "scripts/realm.sha256"
    directory = root / PREFIX
    if not lock.is_file() or not directory.is_dir() or any(
            p.is_symlink() for p in (lock, directory, directory.parent)):
        raise ValueError("结界识别素材缺失或为符号链接")
    result = {}
    for line in lock.read_text("ascii").splitlines():
        digest, name = line.split()
        if not re.fullmatch(PREFIX + r"(?:[A-Z0-9_]+\.png|(?:templates|NOTICE|OAS-LICENSE)\.txt)", name):
            raise ValueError("结界素材文件名错误 " + name)
        path = root / name
        if name in result or not path.is_file() or path.is_symlink() or path.stat().st_size > 1024 * 1024:
            raise ValueError("结界素材缺失、重复、超限或为符号链接 " + name)
        data = path.read_bytes()
        if sha256(data).hexdigest() != digest:
            raise ValueError("结界素材校验失败 " + name)
        result[name] = data
    required = {PREFIX + name for name in ("templates.txt", "NOTICE.txt", "OAS-LICENSE.txt")}
    if not required <= result.keys():
        raise ValueError("缺少结界识别清单或来源说明")
    for line in result[PREFIX + "templates.txt"].decode("ascii").splitlines():
        key, rect, threshold, source = line.split()
        name = PREFIX + key + ".png"
        if name not in result or name in required or not re.fullmatch(r"tasks/(?:\w+/)+\w+\.png", source):
            raise ValueError("结界模板缺失、重复或来源不合法 " + name)
        required.add(name)
        data = result[name]
        if data[:8] != b"\x89PNG\r\n\x1a\n":
            raise ValueError("无效结界图片 " + name)
        w, h = struct.unpack(">II", data[16:24])
        x, y, width, height = map(int, rect.split(","))
        if not (0 <= x and 0 <= y and 0 < w <= width <= 1280 - x and
                0 < h <= height <= 720 - y and .78 <= float(threshold) <= 1):
            raise ValueError("结界模板范围错误 " + name)
    if (required != set(result) or any(p != directory for p in directory.parent.iterdir()) or
            {PREFIX + p.name for p in directory.iterdir()} != required):
        raise ValueError("结界目录包含未登记内容")
    return result


def verify_apk(apk, files):
    expected = {"assets/realm/" + Path(name).name: data for name, data in files.items()}
    with ZipFile(apk) as z:
        paths = [name for name in z.namelist() if name.startswith("assets/realm/")]
        if sorted(paths) != sorted(expected):
            raise ValueError("APK 结界素材清单不匹配")
        for name, data in expected.items():
            if z.getinfo(name).file_size != len(data) or z.read(name) != data:
                raise ValueError("APK 结界素材校验失败 " + name)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", type=Path)
    args = parser.parse_args()
    files = collect()
    if args.apk:
        verify_apk(args.apk, files)
    print("Verified %d fixed realm templates%s" % (len(files) - 3, " in APK" if args.apk else ""))
