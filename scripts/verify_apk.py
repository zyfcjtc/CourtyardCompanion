"""Guard Gradle inputs and verify T14 against the actual APK, including preview builds."""
from pathlib import Path
import re
import subprocess
import sys
from zipfile import ZipFile

from export_source import FILES, ICON, ROOT


def check_inputs():
    # Walk the filesystem, not Git. This covers ignored files and exported sources.
    allowed = set(FILES) | {ICON}
    for name in ("src", "res"):
        root = ROOT / name
        if root.is_symlink() or not root.is_dir():
            raise SystemExit(f"缺少目录或目录为符号链接 {name}")
        for path in root.rglob("*"):
            label = path.relative_to(ROOT).as_posix()
            if path.is_symlink() or (not path.is_dir() and path.name != ".DS_Store" and label not in allowed):
                raise SystemExit(f"不允许将未审核文件或符号链接打包 {label}")


def previous_code(version):
    # Source archives and shallow clones may omit tags. v0.1.1 shipped build 2.
    baseline = 2
    if not (ROOT / ".git").exists():
        return baseline

    def git(*args):
        return subprocess.check_output(["git", *args], cwd=ROOT, text=True)

    tags = git("tag", "--merged", "HEAD", "--sort=-version:refname")
    for tag in tags.splitlines():
        if tag != "v" + version and re.fullmatch(r"v\d+\.\d+\.\d+", tag):
            source = git("grep", "-h", "versionCode", tag, "--", "AndroidManifest.xml", "build.gradle")
            match = re.search(r'(?:android:versionCode="|^\s*versionCode\s+)(\d+)', source, re.M)
            if not match:
                raise SystemExit(f"无法读取 {tag} 的 versionCode")
            return max(baseline, int(match[1]))
    return baseline


def check_apk(mode, tools, apk):
    def dump(*args):
        return subprocess.check_output([tools / "aapt2", "dump", *args], text=True)

    subprocess.run([tools / "zipalign", "-c", "-P", "16", "4", apk], check=True)
    badging = dump("badging", apk)
    package = re.search(r"^package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", badging, re.M)
    preview = mode == "preview"
    if not package or package[1] != "dev.y700.duallab" + (".preview" if preview else ""):
        raise SystemExit(f"{mode} APK 包名不符")
    previous = previous_code(package[3])
    if int(package[2]) <= previous:
        raise SystemExit(f"versionCode {package[2]} 必须大于已发布版本 {previous}")
    tree = dump("xmltree", apk, "--file", "AndroidManifest.xml")
    if preview:
        elements = re.split(r"(?m)^\s*E: ", tree)
        for kind, name in (("provider", "rikka.shizuku.ShizukuProvider"), ("service", "dev.y700.duallab.Keep")):
            found = [e for e in elements if e.startswith(kind + " ") and f'android:name(0x01010003)="{name}"' in e]
            if len(found) != 1 or "android:enabled(0x0101000e)=false" not in found[0]:
                raise SystemExit(f"预览包必须禁用 {name}")
    elif "application-debuggable" in badging or "androidx.compose.ui.tooling.PreviewActivity" in tree:
        raise SystemExit(f"{mode} APK 可调试或包含 PreviewActivity")
    with ZipFile(apk) as archive:
        if "META-INF/version-control-info.textproto" in archive.namelist():
            raise SystemExit("APK 不应携带工作区版本控制信息")
    print(f"T14 {mode} 通过 · {package[1]} · versionCode {package[2]} > {previous} · zipalign 通过")


if __name__ == "__main__":
    if sys.argv[1:] == ["inputs"]:
        check_inputs()
    elif len(sys.argv) == 4 and sys.argv[1] in ("debug", "preview", "release"):
        check_apk(sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3]))
    else:
        raise SystemExit("verify_apk.py inputs | debug/preview/release BUILD_TOOLS APK")
