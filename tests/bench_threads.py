"""Compare OpenCV thread settings on the host after python3 tests/replay.py."""
import argparse
import hashlib
import os
from pathlib import Path
from statistics import median
import subprocess
import tempfile


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cycles", type=int, default=10, help="measured 12-frame cycles per JVM (1–100)")
    parser.add_argument("--repeats", type=int, default=3, help="trials per setting (1–6), rotating order")
    args = parser.parse_args()
    if not 1 <= args.cycles <= 100 or not 1 <= args.repeats <= 6:
        parser.error("expected 1–100 cycles and 1–6 repeats")

    os.chdir(Path(__file__).resolve().parents[1])
    host = Path("out/host")
    for source in map(Path, ("src/Vision.java", "src/Battle.java", "tests/Replay.java")):
        binary = host / "dev/y700/duallab" / (source.stem + ".class")
        if not binary.is_file() or binary.stat().st_mtime_ns < source.stat().st_mtime_ns:
            parser.error(f"Missing or stale {binary}. Run python3 tests/replay.py first.")
    ort = Path(os.environ.get("ORT_DESKTOP", "out/v098/onnxruntime-desktop.jar"))
    digest = hashlib.sha256()
    if ort.is_file():
        with ort.open("rb") as stream:
            for block in iter(lambda: stream.read(1024 * 1024), b""):
                digest.update(block)
    if digest.hexdigest() != "41bb3b51b6a2e489cd39f538d5a1c74e4333845ab1ccad63e752b6f19ebeee45":
        parser.error("Set ORT_DESKTOP to the verified onnxruntime-1.22.0.jar used for replay.")
    jdk = Path("tools/amazon-corretto-17.jdk/Contents/Home/bin")
    cp = os.pathsep.join(map(str, (host, "out/cv-test.jar", ort)))
    settings = ["default", "1", "2"]
    results = {s: [] for s in settings}
    print("Host only. Times are microseconds per frame. This does not measure device power.", flush=True)
    # Only compile the benchmark. Never overwrite a normal replay or another test run.
    with tempfile.TemporaryDirectory() as scratch:
        subprocess.run([jdk / "javac", "--release", "8", "-encoding", "UTF-8", "-cp", cp,
                        "-d", scratch, "tests/EnduranceReplay.java"], check=True)
        command = [jdk / "java", "-Xms24m", "-Xmx96m", "-XX:MaxDirectMemorySize=16m",
                   "-Djava.library.path=out/host", "-cp", scratch + os.pathsep + cp,
                   "dev.y700.duallab.EnduranceReplay", "--bench-threads"]
        for trial in range(args.repeats):
            for setting in settings:
                run = subprocess.run([*command, setting, str(args.cycles)], check=True,
                                     stdout=subprocess.PIPE, text=True)
                line = run.stdout.strip().splitlines()[-1]
                fields = dict(item.split("=", 1) for item in line.split()[1:])
                if (not line.startswith("PASS ") or fields["requested"] != setting
                        or int(fields["frames"]) != args.cycles * 12):
                    raise RuntimeError(f"Unexpected replay result: {line}")
                results[setting].append(fields)
                print(f"trial={trial+1} {line}", flush=True)
            settings = settings[1:] + settings[:1]
    if any(run["reported"] != s for s in ("1", "2") for run in results[s]):
        print("Warning: OpenCV reports a different thread count than requested. "
              "Actual worker counts are unverified.")
    for setting, trials in results.items():
        print("median", f"requested={setting}", *(f"{key}={median(int(t[key]) for t in trials)}"
                                                for key in ("mean_us", "p95_us", "cpu_us")))


if __name__ == "__main__":
    main()
