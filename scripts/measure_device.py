"""Read-only ADB sampling of the assistant. JSON lines on stdout, no screenshots or raw logs.

CPU is relative to one core. Battery temperature is in Celsius. Display Hz is a
mode, not rendered FPS. Latencies cover available log entries during sampling;
a single snapshot cannot measure CPU deltas or latency. Missing data is null.
"""
import argparse
import json
import math
import re
import subprocess
import time


# Accept the original 0.1.0 tag/display names as well as the current ones.
# Reduce on the device. Only counters and numeric timing entries cross ADB.
SAMPLE = r"""
echo epoch $(date +%s.%N)
set -- $(pidof com.netease.onmyoji)
echo games $#
set -- $(pidof dev.y700.duallab)
echo assistants $#
if [ "$#" = 1 ]; then
  pid=$1
  echo pid "$pid"
  echo uptime $(cut -d ' ' -f1 /proc/uptime)
  echo hz $(getconf CLK_TCK)
  sed -E 's/^.*[)] //' /proc/"$pid"/stat | cut -d ' ' -f12,13,20 | sed 's/^/cpu /'
  dumpsys meminfo "$pid" | sed -nE 's/.*TOTAL PSS:[[:space:]]*([0-9]+).*/pss \1/p'
fi
dumpsys battery | sed -nE '
  s/^[[:space:]]*(level|scale|temperature|Charge counter):[[:space:]]*(-?[0-9]+)$/\1 \2/p
  s/^[[:space:]]*(AC|USB|Wireless|Dock) powered:[[:space:]]*(true|false)$/power \2/p'
dumpsys display | sed -nE 's/.*DisplayDeviceInfo[{]"(CourtyardCompanion|DualLab)-([01])".*renderFrameRate ([0-9.]+).*/display\2 \3/p'
"""
TIMING = r"""
if [ -n "$pid" ]; then
  logcat -d -b main --pid="$pid" -v epoch -v usec -T START_TIME -e '^(input op=[35]|ocr) us=[0-9]+$' -s CourtyardCompanion:I DualLab:I |
    sed -nE 's/^[[:space:]]*([0-9]+\.[0-9]+)[[:space:]].* I +(CourtyardCompanion|DualLab) *: *(input op=[35]|ocr) us=([0-9]+)$/time \1 \3 \4/p'
fi
"""


def sample(serial, since):
    command = SAMPLE
    if since is not None:
        # Read from the previous second and apply the exact half-open interval locally.
        command += TIMING.replace("START_TIME", f"{int(since)}.000")
    return subprocess.run(["adb", "-s", serial, "shell", command], check=True, timeout=20,
                          text=True, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL).stdout


def parse(data):
    fields = {}
    for line in data.splitlines():
        match = re.fullmatch(r"([a-z0-9]+|Charge counter) (-?[0-9]+(?:\.[0-9]+)?)", line)
        if match:
            fields[match[1]] = float(match[2])
    epoch = fields.get("epoch")
    if not epoch or not math.isfinite(epoch):
        raise ValueError("Missing device timestamp")
    power = re.findall(r"^power (true|false)$", data, re.M)
    row = {"assistants": fields.get("assistants"), "games": fields.get("games"),
           "plugged": "true" in power if power else None,
           "charge_uah": fields.get("Charge counter"),
           "battery_pct": round(100 * fields["level"] / fields["scale"], 2)
           if "level" in fields and fields.get("scale", 0) > 0 else None,
           "battery_c": fields["temperature"] / 10 if "temperature" in fields else None,
           "display_hz": [fields.get("display0"), fields.get("display1")],
           "pss_mib": round(fields["pss"] / 1024, 2) if "pss" in fields else None,
           "cpu_pct": None}
    cpu = re.search(r"^cpu (\d+) (\d+) (\d+)$", data, re.M)
    counters = None
    if cpu and fields.get("pid") and fields.get("hz", 0) > 0 and "uptime" in fields:
        user, system, started = map(int, cpu.groups())
        counters = ((fields["pid"], started), fields["uptime"], (user + system) / fields["hz"])
    return epoch, row, counters


def distribution(us):
    us.sort()
    def percentile(fraction):
        return us[math.ceil(len(us) * fraction) - 1] / 1000 if us else None
    return {"n": len(us), "p50": percentile(.50), "p95": percentile(.95)}


class Report:
    def __init__(self):
        self.since = self.last = self.peak = None
        self.samples = self.wall = self.busy = 0
        self.times = {"input op=3": [], "input op=5": [], "ocr": []}

    def add(self, data):
        epoch, row, counters = parse(data)
        self.samples += 1
        if counters and self.last and self.last[0] == counters[0]:
            wall, busy = counters[1] - self.last[1], counters[2] - self.last[2]
            if wall > 0 and busy >= 0:
                self.wall += wall
                self.busy += busy
                row["cpu_pct"] = round(100 * busy / wall, 2)
        self.last = counters
        if row["pss_mib"] is not None:
            self.peak = max(self.peak or 0, row["pss_mib"])
        if self.since is not None:
            for timestamp, kind, us in re.findall(r"^time (\d+\.\d+) (input op=[35]|ocr) (\d+)$", data, re.M):
                if self.since <= float(timestamp) < epoch:
                    self.times[kind].append(int(us))
        self.since = max(epoch, self.since or 0)
        return row

    def summary(self):
        return {"samples": self.samples, "peak_pss_mib": self.peak,
                "mean_cpu_pct": round(100 * self.busy / self.wall, 2) if self.wall else None,
                "tap_ms": distribution(self.times["input op=3"]),
                "swipe_ms": distribution(self.times["input op=5"]),
                "ocr_ms": distribution(self.times["ocr"])}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="ADB device serial")
    parser.add_argument("--duration", type=int, default=0, help="seconds (0 for one snapshot)")
    parser.add_argument("--interval", type=int, default=30, help="seconds between samples")
    args = parser.parse_args()
    if not args.serial.strip() or not 0 <= args.duration <= 86400 or args.interval < 1:
        parser.error("Specify a serial, duration 0–86400 and interval >= 1.")
    report = Report()
    start = time.monotonic()
    try:
        while True:
            elapsed = time.monotonic() - start
            row = report.add(sample(args.serial, report.since))
            print(json.dumps({"elapsed_s": round(elapsed, 2), **row}), flush=True)
            if elapsed >= args.duration:
                break
            due = min(elapsed + args.interval, args.duration)
            time.sleep(max(0, start + due - time.monotonic()))
    except (OSError, subprocess.SubprocessError, ValueError):
        parser.exit(1, "ADB sampling failed. Check the device connection and permissions.\n")
    print(json.dumps(report.summary()))


if __name__ == "__main__":
    main()
