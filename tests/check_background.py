"""Check an isolated Courtyard Companion log of the two-instance background login smoke test."""
import re
import sys
from pathlib import Path


def verify(log):
    lines = [m[1].strip() for m in re.finditer(r"\b(?:CourtyardCompanion|DualLab)\s*(?:\(\s*\d+\))?:\s+([^\n]+)", log)]
    steps = [s for s in lines if s.startswith("entry ")]
    if steps[:2] != ["entry start bg=false", "entry hidden bg=true"] or steps[-1] != "entry complete bg=true":
        raise ValueError("Expected one foreground start, background transition and background completion")
    sides = [[], []]
    for step in steps[2:-1]:
        match = re.fullmatch(r"entry side=([01]) (.+) bg=true", step)
        if not match:
            raise ValueError("Unexpected login step or interruption")
        sides[int(match[1])].append(match[2])

    # Each game can skip the system picker, movie or role screen independently.
    # Exclude legacy server selection and all manual confirmation paths.
    for side, events in enumerate(sides):
        # Either notice can appear first, but neither can be closed twice.
        notices = list(dict.fromkeys(e for e in events if e in ("关闭斗技公告", "关闭皮肤公告")))
        order = ("选择游戏实例", "跳过开场动画", "等待区服名称加载", "进入游戏",
                 "已核对默认角色，继续进入", *notices, "点树回庭院", "庭院已确认")
        expected = [name for name in order if name in ("进入游戏", "庭院已确认") or name in events]
        if events != expected:
            raise ValueError(f"Side {side} has missing, repeated, unexpected or out-of-order login steps")
    if any(re.search(r"prep side=| (FIRE|READY|FORMATION)$|发送邀请|已接邀|接受已核对的邀请", s) for s in lines):
        raise ValueError("Unexpected task during login-only verification")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("Usage: python3 tests/check_background.py path/to/login.log")
    verify(Path(sys.argv[1]).read_text(encoding="utf-8"))
    print("Both instances reached the yard in the background using the current game settings")
