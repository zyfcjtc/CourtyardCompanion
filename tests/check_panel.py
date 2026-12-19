"""Verify a single assistant self-test from logcat, tolerating overlapping sample windows."""
from datetime import datetime, timedelta
from pathlib import Path
import re
import sys


def validate(data, duration):
    if duration not in ("short","2m","30m"):
        raise ValueError("use short, 2m or 30m")
    signatures = set()
    verified = [0,0]
    started = ended = last = None
    maximum_gap = 0.0
    limit = 0
    for line in data.splitlines():
        if not re.search(r"\b(?:CourtyardCompanion|DualLab)\s*:\s*panel ",line):
            continue
        item = re.search(r"(\d\d:\d\d:\d\d\.\d{3}).*?\b(?:CourtyardCompanion|DualLab)\s*:\s*panel (.*)$",line)
        if not item:
            raise ValueError("use logcat with millisecond timestamps")
        raw, message = item.groups()
        if (raw,message) in signatures:
            continue
        signatures.add((raw,message))
        t = datetime.strptime(raw,"%H:%M:%S.%f")
        if started and t < started - timedelta(hours=12):
            t += timedelta(days=1)
        if ended:
            raise ValueError("scope the log to one test")
        if message=="off interactive=true test=true" and started is None:
            started=last=t
            continue
        if not started or t < last:
            raise ValueError("missing start or out-of-order observation")
        if message.startswith("limit samples="):
            limit = int(message.split("=")[1])
            if limit != sum(verified):
                raise ValueError("counter mismatch at timeout")
        elif message=="end displayOn=true test=true passed=true":
            ended=t
        else:
            p = re.fullmatch(r"verified side=([01]) frames=(\d+) counts=(\d+),(\d+) off=true",message)
            if not p:
                raise ValueError("unexpected event: "+message)
            i,frames,a,b=map(int,p.groups())
            if i!=sum(verified)%2 or frames<1:
                raise ValueError("wrong side or stale frame")
            verified[i]+=1
            if [a,b]!=verified:
                raise ValueError("missing or misrouted touches")
        maximum_gap=max(maximum_gap,(t-last).total_seconds())
        last=t
    if not ended:
        raise ValueError("no confirmed restoration")
    elapsed=(ended-started).total_seconds()
    if duration=="30m":
        if not 1795<=elapsed<=1810 or limit<240 or maximum_gap>16:
            raise ValueError("did not reach the 30 minute guard with fresh samples")
    elif sum(verified)!={"short":4,"2m":24}[duration] or limit:
        raise ValueError("unexpected sample count")
    return f"PASS {duration} {elapsed:.3f}s, {verified[0]} + {verified[1]} verified touches, largest gap {maximum_gap:.3f}s"


if __name__=="__main__":
    try:
        print(validate(Path(sys.argv[1]).read_text(),sys.argv[2]))
    except (IndexError,ValueError) as e:
        raise SystemExit(str(e))
