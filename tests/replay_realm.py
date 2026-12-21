"""Offline crops + synthetic scenes. No account screenshots, OCR model or Android device required."""
import hashlib
import os
from pathlib import Path
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[1]
host = Path(os.environ.get("CC_TEST_ROOT", root))
jdk = host / "tools/amazon-corretto-17.jdk/Contents/Home/bin"
ort = Path(os.environ.get("ORT_DESKTOP", host / "out/v098/onnxruntime-desktop.jar"))
if not ort.is_file() or hashlib.sha256(ort.read_bytes()).hexdigest() != "41bb3b51b6a2e489cd39f538d5a1c74e4333845ab1ccad63e752b6f19ebeee45":
    raise SystemExit("请指定 ORT_DESKTOP 指向已校验的 onnxruntime-1.22.0.jar")
cp = os.pathsep.join(map(str, (host / "out/cv-test.jar", ort, host / "tools/android-35/android.jar")))
subprocess.run([sys.executable, "scripts/verify_realm.py"], cwd=root, check=True)
with tempfile.TemporaryDirectory() as temp:
    # The platform Point constructor throws on a desktop JVM. All recognition is production Java.
    source = Path(temp) / "RealmVision.java"
    source.write_text((root / "src/RealmVision.java").read_text(encoding="utf-8").replace(
        "import android.graphics.Point;", "import java.awt.Point;"), encoding="utf-8")
    subprocess.run([jdk / "javac", "--release", "8", "-encoding", "UTF-8", "-cp", cp,
                    "-d", temp, source, "src/NameReader.java", "src/NameGlyph.java",
                    "tests/RealmVisionReplay.java"], cwd=root, check=True)
    subprocess.run([jdk / "java", "-Djava.library.path=" + str(host / "out/host"),
                    "-cp", cp + os.pathsep + temp, "dev.y700.duallab.RealmVisionReplay"],
                   cwd=root, check=True)
