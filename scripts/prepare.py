"""Get pinned Maven Central AARs. A build always uses offline verification."""
import argparse
import hashlib
from pathlib import Path
import shutil
import subprocess
import tempfile
from zipfile import ZipFile

TOOLS = Path(__file__).resolve().parents[1] / "tools"
OCR_WHEEL = "rapidocr_onnxruntime-1.4.4-py3-none-any.whl"
OCR_MODEL = "48fc40f24f6d2a207a2b1091d3437eb3cc3eb6b676dc3ef9c37384005483683b"
OCR_URL = "https://files.pythonhosted.org/packages/ba/12/1e5497183bdbe782dbb91bad1d0d2297dba4d2831b2652657f7517bfc6df/" + OCR_WHEEL
ORT_URL = "https://repo.maven.apache.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/1.22.0/onnxruntime-android-1.22.0.aar"
AARS = {
    "onnxruntime-android": "04a4617a9c797cf49225595e45b5546081cb34c86ac817581141577d3b7dbfe2",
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


def fetch(filename, url, expected, offline):
    cached = TOOLS / filename
    if cached.is_file():
        verify(cached, expected)
        return cached
    if offline:
        raise SystemExit(f"缺少 {cached.name}。请先运行 python3 scripts/prepare.py")
    TOOLS.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=TOOLS) as tmp:
        target = Path(tmp) / cached.name
        subprocess.run(["curl", "--fail", "--proto", "=https", "--retry", "2",
                        "--connect-timeout", "15", "--output", str(target), url], check=True)
        verify(target, expected)
        target.replace(cached)
    return cached


def dependency(name, expected, offline):
    group, version = ("org/opencv", "4.10.0") if name == "opencv" else ("dev/rikka/shizuku", "13.1.5")
    url = f"https://repo.maven.apache.org/maven2/{group}/{name}/{version}/{name}-{version}.aar"
    return fetch(name + ".aar", ORT_URL if name == "onnxruntime-android" else url, expected, offline)


def recognition_model(offline):
    path = TOOLS / "names.onnx"
    if not path.exists():
        wheel = fetch(OCR_WHEEL, OCR_URL, "971d7d5f223a7a808662229df1ef69893809d8457d834e6373d3854bc1782cbf", offline)
        with ZipFile(wheel) as z, tempfile.TemporaryDirectory(dir=TOOLS) as tmp:
            model = Path(tmp) / path.name
            model.write_bytes(z.read("rapidocr_onnxruntime/models/ch_PP-OCRv4_rec_infer.onnx"))
            verify(model, OCR_MODEL)
            model.replace(path)
    verify(path, OCR_MODEL)
    alphabet = path.read_bytes()[-26249:]
    if hashlib.sha256(alphabet).hexdigest() != "28b2362ad4ab2dc38769aa72feb535e3a9ddb3fd2a7585a05920e6393b1dc7f7":
        raise SystemExit("昵称模型字典损坏")
    return path


def extract(path, stage):
    with ZipFile(path) as aar:
        jars = stage / "jars"
        jars.mkdir(exist_ok=True)
        (jars / (path.stem + ".jar")).write_bytes(aar.read("classes.jar"))
        if path.stem in ("opencv", "onnxruntime-android"):
            native = stage / "lib" / "arm64-v8a"
            native.mkdir(parents=True, exist_ok=True)
            libs = (("libopencv_java4.so", "libc++_shared.so") if path.stem == "opencv" else
                    ("libonnxruntime.so", "libonnxruntime4j_jni.so"))
            for lib in libs:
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
    recognition_model(args.offline or args.stage is not None)
    print(f"{len(AARS)} 个依赖和昵称模型的 SHA-256 校验通过")
