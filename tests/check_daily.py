"""Verify a single Courtyard Companion log from a paired daily run with Hana and shutdown."""
import re
import sys
from pathlib import Path


def verify(log, rounds):
    if not 1 <= rounds <= 999:
        raise ValueError("Invalid expected round count")
    lines = [m[1] for m in re.finditer(r"\b(?:CourtyardCompanion|DualLab)\s*(?:\(\s*\d+\))?:\s+([^\n]+)", log)]

    def unique(event):
        if lines.count(event) != 1:
            raise ValueError(f"Expected one {event!r}, found {lines.count(event)}")
        return lines.index(event)

    def one_prefix(prefix):
        matches = [i for i, s in enumerate(lines) if s.startswith(prefix)]
        if len(matches) != 1:
            raise ValueError(f"Expected one {prefix!r}, found {len(matches)}")
        return matches[0]

    def ordered(*indices):
        if any(a >= b for a, b in zip(indices, indices[1:])):
            raise ValueError("Unexpected event order: " + ", ".join(lines[i] for i in indices))

    # Reject retries and extra rounds even when the last reported total looks correct.
    actual = [s for s in lines if s.startswith(("start round=", "result round=", "complete round="))
              or s.endswith(" FIRE")]
    # Releases through 0.4.5 rechecked privacy on each automatic return.
    renewed = "carried" if any(" private=carried " in s for s in actual) else "true"

    def start_event(i):
        access = "true" if i == 1 else renewed
        return f"start round={i}/{rounds} private={access} native={str(i > 1).lower()}"

    expected = []
    for i in range(1, rounds + 1):
        n = f"{i}/{rounds}"
        expected.extend(["本体 FIRE", start_event(i),
                         f"result round={n}", f"complete round={n}"])
    if actual != expected:
        raise ValueError(f"Unexpected battle trace: {actual}")
    created = unique("room created private=true")
    login = one_prefix("entry complete bg=")
    ordered(one_prefix("entry start bg="), login, created)
    ordered(created, unique("本体 向已核对队员发送邀请"), unique("分身 接受已核对的邀请"),
            lines.index("本体 FIRE"))
    for i in range(1, rounds + 1):
        start = unique(start_event(i))
        end = unique(f"complete round={i}/{rounds}")
        for side in ("本体", "分身"):
            if not any(f"{side} {event}" in lines[start:end] for event in ("胜利", "结算")):
                raise ValueError(f"Missing result for {side} in round {i}")
    if rounds > 1:
        ordered(unique(f"result round=1/{rounds}"), unique("default invite checked"),
                unique("分身 选择默认接受邀请"), unique(start_event(2)))
    left = unique("both left room")
    shutdown = unique("daily shutdown mask=3 已关闭本体和分身")
    ordered(end, left, shutdown)
    off, hana = [], []
    for idx, side in enumerate(("本体", "分身")):
        bonus = one_prefix(f"prep side={idx} bonus gold ")
        ordered(login, unique(f"{side} YARD_NOTE"), bonus, created)
        off.append(unique(f"{side} 御魂计时加成已关闭，收起面板"))
        hana.append(unique(f"{side} 打开花合战"))
        chest = one_prefix(f"{side} 花合战 progress=")
        if lines[chest] != f"{side} 花合战 progress=100 opened=true":
            raise ValueError(f"Missing open 100-point chest for {side}")
        ordered(left, off[-1], hana[-1], chest, unique(f"{side} 退出花合战"), shutdown)
    ordered(max(off), min(hana))


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("Usage: python3 tests/check_daily.py LOG ROUNDS")
    verify(Path(sys.argv[1]).read_text(encoding="utf-8"), int(sys.argv[2]))
    print(f"Verified {sys.argv[2]} private rounds, both accounts, bonus off, Hana and shutdown")
