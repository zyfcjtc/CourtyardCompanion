"""Run HotUpdates itself with deterministic JVM substitutes for the Android and storage boundaries."""
from pathlib import Path
import subprocess
import tempfile


ROOT = Path(__file__).resolve().parents[1]
with tempfile.TemporaryDirectory(prefix="hot-updates-") as build:
    out = Path(build)
    source = (ROOT / "src/HotUpdates.java").read_text(encoding="utf-8")
    local = out / "HotUpdates.java"
    local.write_text("\n".join(line for line in source.splitlines() if not line.startswith("import android.")),
                     encoding="utf-8")
    subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-d", out, local,
                    ROOT / "src/UpdateRelease.java", ROOT / "tests/HotUpdatesRegression.java"], check=True)
    subprocess.run(["java", "-cp", out, "dev.y700.duallab.HotUpdatesRegression"], check=True, timeout=15)
