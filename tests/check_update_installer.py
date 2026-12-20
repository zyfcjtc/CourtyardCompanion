"""Exercise the APK handoff without contacting a device or launching an installer."""
from pathlib import Path
import subprocess
import tempfile


ROOT = Path(__file__).resolve().parents[1]
with tempfile.TemporaryDirectory(prefix="update-installer-") as folder:
    out = Path(folder)
    src = (ROOT / "src/UpdateInstaller.java").read_text(encoding="utf-8")
    installer = out / "UpdateInstaller.java"
    installer.write_text("\n".join(line for line in src.splitlines() if not line.startswith("import android.")),
                         encoding="utf-8")

    # Retain the provider's canonical-file checks and exact snapshot URI generation.
    provider = (ROOT / "src/UpdateProvider.java").read_text(encoding="utf-8")
    constants = provider[provider.index(" static final Uri ROOT="):provider.index(" @Override public void attachInfo")]
    helpers = provider[provider.index(" static File ready("):provider.index(" private File resolve(")]
    support = out / "UpdateProvider.java"
    support.write_text("package dev.y700.duallab;\nimport java.io.*;\nclass UpdateProvider {\n" +
                       constants + helpers + "}\n", encoding="utf-8")
    subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-d", out, installer, support,
                    ROOT / "src/UpdateIdentity.java", ROOT / "tests/UpdateInstallerRegression.java"], check=True)
    subprocess.run(["java", "-cp", out, "dev.y700.duallab.UpdateInstallerRegression", out], check=True)
