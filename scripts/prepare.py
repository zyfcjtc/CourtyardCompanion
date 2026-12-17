"""Get pinned Maven Central AARs. A build always uses offline verification."""
import argparse
import hashlib
from pathlib import Path
import shutil
import subprocess
import tempfile
from zipfile import ZipFile

TOOLS = Path(__file__).resolve().parents[1] / "tools"
AARS = {
    "api": "4def9bde498ef8626614c2fc5db9af4749c86f16f6c33e3f5658d35e70bab59b",
    "aidl": "33fe7191cdd69fcb66d649264f3b0c47acb2f3d6343afc05b98dbbff6f221963",
    "shared": "4659642c9339be0a26e9c65bb8648f7ad6d8f4a465f557993ccbc78802381635",
    "provider": "b0f18cd9812464ec171c53cac93a819fe411718a3965c311f01eb4de265381b3",
    "opencv": "eb2bdae229c761769d459bd42c991bdcecb4da04f7b54dcb2aa9e2cb1dc68ec0",
}


def verify(path, expected):
    digest = hashlib.sha256()
    with path.open("rb") as f:
        for block in iter(lambda: f.read(1024 * 1024), b""):
            digest.update(block)
    if digest.hexdigest() != expected:
        raise SystemExit(f"{path.name} 的 SHA-256 不匹配，已停止。请先核对依赖来源。")


def dependency(name, expected, offline):
    cached = TOOLS / (name + ".aar")
    if cached.is_file():
        verify(cached, expected)
        return cached
    if offline:
        raise SystemExit(f"缺少 {cached.name}。请先运行 python3 scripts/prepare.py")
    group, version = ("org/opencv", "4.10.0") if name == "opencv" else ("dev/rikka/shizuku", "13.1.5")
    url = f"https://repo.maven.apache.org/maven2/{group}/{name}/{version}/{name}-{version}.aar"
    TOOLS.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=TOOLS) as tmp:
        target = Path(tmp) / cached.name
        subprocess.run(["curl", "--fail", "--proto", "=https", "--retry", "2",
                        "--connect-timeout", "15", "--output", str(target), url], check=True)
        verify(target, expected)
        target.replace(cached)
    return cached


def extract(path, stage):
    with ZipFile(path) as aar:
        jars = stage / "jars"
        jars.mkdir(exist_ok=True)
        (jars / (path.stem + ".jar")).write_bytes(aar.read("classes.jar"))
        if path.stem == "opencv":
            native = stage / "lib" / "arm64-v8a"
            native.mkdir(parents=True, exist_ok=True)
            for lib in ("libopencv_java4.so", "libc++_shared.so"):
                with aar.open("jni/arm64-v8a/" + lib) as src, (native / lib).open("wb") as dst:
                    shutil.copyfileobj(src, dst)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--offline", action="store_true", help="只校验已缓存的依赖")
    parser.add_argument("--stage", type=Path, help="从已校验的 AAR 提取离线构建所需的库")
    args = parser.parse_args()
    for artifact, checksum in AARS.items():
        path = dependency(artifact, checksum, args.offline or args.stage is not None)
        if args.stage:
            extract(path, args.stage)
    print(f"{len(AARS)} 个依赖的 SHA-256 校验通过")
