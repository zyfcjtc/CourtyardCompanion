"""Host-only checks. Never invokes adb or reads real process files."""
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import measure_device as device


class DeviceMeasurementTest(unittest.TestCase):
    def test_same_instance_weighted_cpu(self):
        report = device.Report()

        def load(pid, born, uptime, ticks):
            return report.add(f"epoch 200\npid {pid}\nuptime {uptime}\nhz 100\ncpu {ticks} 20 {born}\n")

        self.assertIsNone(load(5, 2, 1, 1)["cpu_pct"])
        self.assertEqual(load(5, 2, 3, 301)["cpu_pct"], 150)
        self.assertEqual(load(5, 2, 4, 301)["cpu_pct"], 0)
        self.assertIsNone(load(6, 2, 5, 501)["cpu_pct"])
        self.assertIsNone(load(6, 8, 6, 701)["cpu_pct"])
        self.assertEqual(report.summary()["mean_cpu_pct"], 100)

    def test_log_boundaries(self):
        report = device.Report()
        entries = ("time 9.99999 ocr 1\ntime 10.00000 input op=3 8000\n"
                   "time 10.50000 input op=3 9000\ntime 11.00000 ocr 700\n"
                   "time 11.50000 input op=5 400000\ntime 12.00000 ocr 500\n")
        for stamp in (10, 11, 10, 12):
            report.add(f"epoch {stamp}\n" + entries)
        data = report.summary()
        self.assertEqual(data["tap_ms"], {"n": 2, "p50": 8.0, "p95": 9.0})
        self.assertEqual(data["ocr_ms"], {"n": 1, "p50": 0.7, "p95": 0.7})
        self.assertEqual(data["swipe_ms"]["n"], 1)

    def test_missing_values(self):
        report = device.Report()
        row = report.add("epoch 50\nassistants 0\ngames 0\npower false\nscale 0\n")
        self.assertFalse(row["plugged"])
        for key in ("pss_mib", "cpu_pct", "battery_pct", "battery_c"):
            self.assertIsNone(row[key])
        self.assertEqual(row["display_hz"], [None, None])
        self.assertIsNone(report.summary()["tap_ms"]["p50"])
        with self.assertRaises(ValueError):
            report.add("")

    def test_explicit_serial(self):
        with patch.object(device.subprocess, "run") as run:
            device.sample("sample", 1234.15)
            args = run.call_args.args[0]
            self.assertEqual(args[:4], ["adb", "-s", "sample", "shell"])
            self.assertIn("-T 1234.000", args[4])
            self.assertIn('--pid="$pid"', args[4])
            self.assertNotIn("logcat -c", args[4])

    def test_on_device_filters(self):
        for tag in ("CourtyardCompanion", "DualLab"):
            with self.subTest(tag=tag):
                self.check_device_filters(tag)

    def check_device_filters(self, tag):
        fixture = r"""
date() { echo 1000.123456789; }
pidof() { case "$1" in dev.y700.duallab) echo 8;; *) echo 77 88;; esac; }
getconf() { echo 100; }
dumpsys() {
  case "$1" in
    battery) printf '  AC powered: false\n  USB powered: true\n  level: 3\n  scale: 4\n  temperature: 331\n  Charge counter: 2200000\n';;
    meminfo) echo '  TOTAL PSS:  102400        TOTAL RSS: 232144';;
    display)
      echo '  DisplayDeviceInfo{"CourtyardCompanion-0": details, renderFrameRate 60.0, private}'
      echo '  DisplayDeviceInfo{"CourtyardCompanion-1": details, renderFrameRate 30.0, private}'
      echo '  DisplayDeviceInfo{"private": details, renderFrameRate 120.0}';;
  esac
}
logcat() {
  echo '1000.100000  8  33 I CourtyardCompanion : input op=3 us=800'
  echo '1000.100001  8  33 I CourtyardCompanion : ocr us=1200'
  echo '1000.100002  8  33 I CourtyardCompanion : private'
  echo '1000.100004  8  33 I CourtyardCompanion : ocr us=2500 private'
}
"""
        fixture = fixture.replace("CourtyardCompanion", tag)
        self.assertIn(tag + ":I", device.TIMING)
        with tempfile.TemporaryDirectory() as tmp:
            files = Path(tmp)
            (files / "uptime").write_text("7.00 0.00\n")
            (files / "8").mkdir()
            (files / "8/stat").write_text("8 (name here) R " + " ".join(map(str, range(4, 31))) + "\n")
            cmd = fixture + device.SAMPLE.replace("/proc/", "./") + device.TIMING.replace("START_TIME", "999.000")
            data = subprocess.run(["sh", "-c", cmd], check=True, text=True, cwd=tmp,
                                  stdout=subprocess.PIPE).stdout
        self.assertNotIn("private", data)
        report = device.Report()
        report.add("epoch 999")
        row = report.add(data)
        self.assertEqual(report.last, ((8, 22), 7., .29))
        self.assertEqual(row["games"], 2)
        self.assertEqual(row["display_hz"], [60, 30])
        self.assertEqual(row["battery_pct"], 75)
        self.assertEqual(row["battery_c"], 33.1)
        self.assertTrue(row["plugged"])
        self.assertEqual(report.summary()["peak_pss_mib"], 100)
        self.assertEqual(report.summary()["ocr_ms"]["n"], 1)
        self.assertEqual(report.summary()["tap_ms"]["p95"], .8)


if __name__ == "__main__":
    unittest.main()
