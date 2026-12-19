"""Stage verified recognition resources. Never glob personal captures or tools."""
import argparse
from hashlib import sha256
import os
from pathlib import Path
import re
import struct

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "assets"
LOCK = Path(__file__).with_suffix(".sha256")
THIRD_PARTY = (
    "third_party/README.md", "third_party/Apache-2.0.txt", "third_party/Shizuku-API-MIT.txt",
    "third_party/ONNX-Runtime-MIT.txt", "third_party/ONNX-Runtime-ThirdPartyNotices.txt",
    "third_party/OpenCV-ThirdPartyNotices.txt", "third_party/LLVM-Notices.txt",
)


def read_file(folder, name):
    path = folder / name
    if not path.is_file() or path.is_symlink() or path.stat().st_size > 1024 * 1024:
        raise SystemExit(f"素材缺失、过大或为符号链接 {name}")
    return path.read_bytes()


def bundled_assets():
    """Load only the files in the versioned manifest, never the entire folder."""
    if ASSETS.is_symlink() or not LOCK.is_file() or LOCK.is_symlink():
        raise SystemExit("内置素材校验清单缺失或目录无效，请检查 scripts/assets.sha256。")
    result = {}
    for line in LOCK.read_text("ascii").splitlines():
        digest, name = line.split()
        if not re.fullmatch(r"[A-Z0-9_-]+\.png|(?:controls|entry)\.dat|[a-zA-Z0-9_-]+\.txt", name) or name in result:
            raise SystemExit(f"素材清单不合法 {name}")
        data = read_file(ASSETS, name)
        if sha256(data).hexdigest() != digest:
            raise SystemExit(f"本地素材 {name} 校验失败")
        result[name] = data
    fixed = {"templates.txt", "controls.dat", "entry.dat", "OAS-LICENSE.txt", "NOTICE.txt"}
    if not fixed <= result.keys():
        raise SystemExit("完整版缺少模板、控件或来源声明")
    labels = [line.split()[0] for line in result["templates.txt"].decode("utf-8").splitlines() if line.strip()]
    expected = fixed | {key + ".png" for key in labels}
    if len(labels) != len(set(labels)) or expected != set(result):
        raise SystemExit("模板名重复或和校验清单不一致")
    from calibrate import required_keys, MAIL_TEMPLATES, validate_controls
    missing = (required_keys() | set(MAIL_TEMPLATES)) - set(labels)
    if missing:
        raise SystemExit("缺少识图模板 " + " ".join(sorted(missing)))
    validate_controls(result["controls.dat"])
    check_entry(result["entry.dat"])
    return result


def check_entry(entry):
    if len(entry) != 34054 or entry[:4] != b"EAN\x01":
        raise SystemExit("入口识别文件不匹配")


def custom_assets(folder):
    """Only stage the templates used by the app, never whole images used for calibration."""
    from calibrate import MAIL_TEMPLATES, required_keys, validate_controls
    if not folder.is_dir():
        raise SystemExit("找不到指定素材目录")
    keys = required_keys()
    records = {}
    for i, line in enumerate(read_file(folder, "templates.txt").decode("utf-8").splitlines(), 1):
        fields = line.split()
        if not fields or fields[0].startswith("#"):
            continue
        if fields[0] not in keys and fields[0] not in MAIL_TEMPLATES:
            continue
        try:
            key, rect, confidence = fields[:3]
            x, y, w, h = map(int, rect.split(","))
            score = float(confidence)
            if key in records or not (0 < score <= 1 and 0 <= x < x+w <= 1280 and 0 <= y < y+h <= 720):
                raise ValueError
        except ValueError as exc:
            raise SystemExit(f"templates.txt 第 {i} 行格式或范围错误，或键名重复") from exc
        records[key] = (x, y, w, h, score)

    if records.keys() & MAIL_TEMPLATES.keys():
        keys.update(MAIL_TEMPLATES)
    missing = sorted(keys - records.keys())
    files = sorted(k + ".png" for k in keys if not (folder / (k + ".png")).is_file())
    if not (folder / "controls.dat").is_file():
        files.append("controls.dat")
    if missing or files:
        raise SystemExit("识图素材不全\n缺少的清单项 " + " ".join(missing) + "\n缺少的文件 " + " ".join(files))

    controls = read_file(folder, "controls.dat")
    try:
        validate_controls(controls)
    except ValueError as exc:
        raise SystemExit(f"控件格式错误 {exc}") from exc
    result = {"controls.dat": controls}
    if (folder / "entry.dat").is_file():
        entry = read_file(folder, "entry.dat")
        check_entry(entry)
        result["entry.dat"] = entry
    rows = []
    for key, (x, y, w, h, score) in records.items():
        name = key + ".png"
        data = read_file(folder, name)
        if len(data) < 33 or not data.startswith(b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR"):
            raise SystemExit(f"PNG 文件头错误 {name}")
        width, height = struct.unpack_from(">II", data, 16)
        if key in MAIL_TEMPLATES and (width, height) != MAIL_TEMPLATES[key]:
            raise SystemExit(f"{name} 应为 {MAIL_TEMPLATES[key]} 的局部裁片")
        if (width, height) == (1280, 720):
            raise SystemExit(f"{name} 是整帧画面，请改为局部模板")
        if not (0 < width <= w and 0 < height <= h):
            raise SystemExit(f"{name} 尺寸超出识别区域 {w}×{h}")
        rows.append(f"{key} {x},{y},{w},{h} {score}\n")
        result[name] = data
    result["templates.txt"] = "".join(rows).encode("ascii")
    return result


def collect():
    directory = os.environ.get("CC_ASSETS") or os.environ.get("DUAL_ASSETS")
    if directory and Path(directory).resolve() != ASSETS.resolve():
        return custom_assets(Path(directory))
    if LOCK.exists() or (ASSETS / "templates.txt").exists():
        return bundled_assets()
    print("当前源码未包含识图素材，将构建基础版。")
    return {}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--stage", type=Path, help="复制允许打包进 APK 的素材")
    args = parser.parse_args()
    items = collect()
    if items:
        print(f"已检查 {len(items)} 个素材包文件")
    if args.stage:
        args.stage.mkdir()
        for name, data in items.items():
            (args.stage / name).write_bytes(data)
        for label in THIRD_PARTY:
            source = ROOT / label
            if source.resolve() != source or not source.is_file():
                raise SystemExit(f"第三方许可证缺失或路径不合法 {label}")
            dest = args.stage / "licenses" / label
            dest.parent.mkdir(exist_ok=True, parents=True)
            dest.write_bytes(source.read_bytes())
