"""Read public inputs from one local release tag. Never execute code from that tag."""
from hashlib import sha256
from pathlib import Path
import re
import subprocess
import sys


def read_git(ref, path):
    return subprocess.check_output(["git", "show", f"{ref}:{path}"])


def prepare(tag, dest):
    if not re.fullmatch(r"v[0-9]+[.][0-9]+[.][0-9]+", tag):
        raise ValueError("请指定已发布应用的本地版本标签，例如 v0.3.2")
    ref = "refs/tags/" + tag
    gradle = read_git(ref, "build.gradle")
    codes = re.findall(rb"(?m)^\s*versionCode\s+([0-9]+)\s*$", gradle)
    if len(codes) != 1 or int(codes[0]) < 1:
        raise ValueError("目标版本没有唯一构建号")
    # Refuse cross-version assumptions when the client parser or validation rules change.
    for name in ("DataPack", "AssetCheck", "AssetSource", "DailyRules", "EntryAnchors", "EntryPatch"):
        path = f"src/{name}.java"
        if read_git(ref, path) != Path(path).read_bytes():
            raise ValueError(f"{name} 与客户端版本不同，请在对应源码版本上制作资源包")
    (dest / "scripts").mkdir()
    (dest / "assets").mkdir()
    (dest / "build.gradle").write_bytes(gradle)
    keys = "scripts/resource-keys.properties"
    (dest / keys).write_bytes(read_git(ref, keys))
    seen = set()
    for row in read_git(ref, "scripts/assets.sha256").decode("ascii").splitlines():
        digest, name = row.split()
        if not re.fullmatch(r"[A-Za-z0-9_-]+[.](?:png|dat|txt)", name) or name in seen:
            raise ValueError("目标版本素材清单不合法")
        seen.add(name)
        data = read_git(ref, "assets/" + name)
        if sha256(data).hexdigest() != digest:
            raise ValueError(f"目标版本素材校验失败 {name}")
        (dest / "assets" / name).write_bytes(data)
    # This is deliberately offline. Check all available local copies of the published index.
    shard = f"v1/b{int(codes[0])}/index.cc"
    for i, branch in enumerate(("refs/heads/updates", "refs/remotes/origin/updates")):
        if subprocess.run(["git", "show-ref", "--verify", "--quiet", branch]).returncode == 1:
            continue
        if subprocess.check_output(["git", "ls-tree", branch, "--", shard]):
            (dest / f"previous-{i}.cc").write_bytes(read_git(branch, shard))


if __name__ == "__main__":
    prepare(sys.argv[1], Path(sys.argv[2]))
