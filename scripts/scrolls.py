"""Append locally calibrated dungeon controls to an existing base controls.dat."""
import argparse
from pathlib import Path

# Only the control labels are sampled. No names, tickets, currencies or portraits.
SCROLLS = (
    ("explore", "SC_MAP1", 345, 637, 59, 63, 225, 8, .86),
    ("explore", "SC_MAP2", 63, 637, 64, 63, 130, 8, .86),
    ("spiritPick", "SC_MENU1", 153, 20, 130, 36, 3, 3, .89),
    ("evoPick", "SC_MENU2", 153, 20, 130, 36, 3, 3, .89),
    ("spirit0", "SC_HEADER1", 151, 19, 72, 36, 3, 3, .90),
    ("evo0", "SC_HEADER2", 151, 19, 132, 36, 3, 3, .90),
    ("spirit0", "SC_FIRE1", 1050, 600, 98, 42, 5, 5, .86),
    ("evo0", "SC_FIRE2", 1141, 592, 96, 51, 5, 5, .86),
    ("spirit0", "SC_PRESET", 743, 559, 65, 69, 6, 6, .86),
    ("groupTop", "SC_DEPLOY", 692, 488, 69, 34, 7, 4, .89),
    ("evoTeamCreate", "SC_CREATE_FIELDS", 363, 144, 548, 37, 3, 3, .91),
    ("spiritDeploy", "SC_APPLIED", 582, 227, 116, 27, 12, 92, .86),
    ("spiritGear", "SC_GEAR", 451, 299, 369, 29, 8, 5, .87),
    ("spiritGeared", "SC_CONTRACT", 481, 286, 268, 32, 4, 4, .89),
    ("spiritDone", "SC_REPLACED", 511, 224, 246, 31, 7, 70, .87),
    ("group4", "PRESET_NUM4", 572, 263, 9, 13, 2, 2, .87),
    ("groupTop", "PRESET_NUM5", 572, 203, 9, 13, 2, 2, .87),
    ("groupTop", "PRESET_NUM6", 572, 300, 9, 13, 2, 2, .87),
    ("groupTop", "PRESET_NUM7", 572, 396, 9, 13, 2, 2, .87),
) + tuple(
    (family+str(t), "SC_BOSS"+str(d)+str(t), 960, 105, 178, 62, 6, 4, .83)
    for d, family in ((1, "spirit"), (2, "evo")) for t in range(4)
) + tuple(
    (frame, "SC_ROW"+str(i), 132, y, 28, 30, 0, 0, .80)
    for i, (frame, y) in enumerate([
        ("spiritLv3",119), ("evo0",215), ("evo0",318), ("evo0",422),
        *(("evoBottom", y) for y in (116,220,323,427,530,634))
    ], 1)
)


def main():
    from calibrate import FIELDS, generate, validate_controls
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--frames", required=True, type=Path)
    parser.add_argument("--base", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    args = parser.parse_args()
    original = args.base.read_bytes()
    validate_controls(original)
    specs = {key: dict(frame=frame, **dict(zip(FIELDS, values)))
             for frame, key, *values in SCROLLS}
    new = original + generate(args.frames, False, specs, SCROLLS)
    validate_controls(new)
    with args.out.open("xb") as target:
        target.write(new)


if __name__ == "__main__":
    main()
