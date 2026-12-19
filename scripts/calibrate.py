"""Generate controls.dat locally from user-owned PNG frames or cropped controls."""
import argparse
from io import BytesIO
import json
from pathlib import Path
import re
import struct

ROOT = Path(__file__).resolve().parents[1]
FRAME = (1280, 720)
# Frame stem, control key, crop x/y/w/h, search tolerance dx/dy, match threshold.
# These entries describe geometry only. The source images are never distributed.
CONTROLS = (
    ("home", "LANTERN", 655, 96, 49, 76, 125, 58, .79),
    ("list", "SOUL_MAP", 156, 631, 58, 54, 115, 25, .81),
    ("eleven", "BATTLE_LIST", 744, 561, 63, 62, 18, 14, .81),
    ("eleven", "TEAM_BTN", 964, 599, 88, 58, 15, 12, .81),
    ("eleven", "FIGHT_BTN", 1147, 596, 92, 47, 15, 14, .83),
    ("preset", "DEPLOY", 676, 488, 108, 34, 10, 10, .80),
    ("preset", "SWAP", 878, 164, 24, 25, 13, 285, .75),
    ("nine", "TEN", 132, 322, 60, 30, 8, 240, .78),
    ("nine", "ELEVEN", 132, 427, 60, 30, 8, 224, .78),
    ("nine", "TWELVE", 132, 529, 60, 31, 8, 142, .78),
    ("nine", "THIRTEEN", 132, 632, 60, 29, 8, 50, .78),
    ("ten", "TITLE_10", 926, 110, 217, 53, 14, 13, .81),
    ("eleven", "TITLE_11", 926, 110, 217, 53, 14, 13, .81),
    ("twelve", "TITLE_12", 926, 110, 104, 53, 14, 13, .81),
    ("thirteen", "TITLE_13", 926, 110, 217, 53, 14, 13, .81),
    ("short", "SHORT", 575, 495, 313, 24, 15, 13, .82),
    ("room", "COOP", 88, 29, 122, 30, 20, 10, .80),
    ("room", "CAPTAIN", 101, 204, 26, 59, 20, 25, .85),
    ("team2", "GROUP_GOLD", 32, 312, 20, 29, 8, 300, .90),
    ("room", "ROOM11", 913, 656, 107, 20, 180, 12, .81),
    ("room", "GO", 1172, 597, 97, 72, 13, 12, .80),
    ("room", "LOCKED", 28, 641, 83, 40, 10, 13, .89),
    ("unlock", "UNLOCKED", 28, 641, 83, 40, 10, 13, .89),
    ("prebattle", "FORMATION", 365, 648, 119, 37, 20, 15, .82),
    ("ready", "PREP_ICON", 41, 642, 42, 53, 16, 12, .81),
    ("ready", "READY", 1135, 565, 80, 56, 22, 20, .80),
    ("win", "VICTORY", 716, 47, 269, 134, 28, 20, .80),
    ("treasure", "TREASURE", 480, 135, 318, 78, 36, 26, .81),
    ("repeat", "AGAIN", 471, 289, 313, 31, 30, 50, .85),
    ("repeat", "CANCEL_BUTTON", 453, 414, 147, 50, 26, 35, .84),
    ("repeat", "YES_BUTTON", 687, 414, 150, 50, 24, 35, .84),
    ("private", "PRIVATE", 744, 487, 235, 39, 15, 10, .88),
    ("private", "ROOM_CREATE", 822, 564, 109, 51, 12, 12, .83),
    ("private", "CREATE_TITLE", 579, 91, 126, 32, 12, 12, .80),
    ("team", "ROOM_DIALOG", 1005, 604, 129, 45, 12, 12, .86),
    ("gear", "GEAR_PROMPT", 465, 300, 156, 31, 94, 34, .86),
    ("geared", "GEAR_SUCCESS", 553, 224, 177, 35, 20, 65, .79),
    ("equipped", "GEAR_CURRENT", 468, 174, 345, 30, 15, 78, .80),
    ("equipped", "SPIRIT_SUCCESS", 518, 225, 245, 29, 15, 78, .80),
    ("worn", "SOUL_CURRENT", 503, 225, 275, 30, 15, 78, .80),
    ("room", "ROOM_PRIVATE", 429, 643, 192, 29, 55, 4, .95),
    ("defaultGroup", "PRESET_TOP", 443, 172, 46, 24, 2, 2, .91),
    ("defaultGroup", "PRESET_NUM1", 574, 170, 9, 13, 2, 2, .87),
    ("defaultGroup", "PRESET_NUM2", 574, 266, 9, 13, 2, 2, .87),
    ("defaultGroup", "PRESET_NUM3", 574, 362, 9, 13, 2, 2, .87),
    ("prebattle", "BATTLE_NUM1", 232, 248, 11, 17, 2, 2, .87),
    ("prebattle", "BATTLE_NUM2", 232, 368, 11, 17, 2, 2, .87),
    ("prebattle", "BATTLE_NUM3", 232, 488, 11, 17, 2, 2, .87),
    ("map", "YARD_TREE", 96, 17, 40, 40, 2, 2, .94),
    ("leave", "ROOM_LEAVE", 511, 300, 260, 31, 2, 2, .96),
    ("yardMenu", "HANA_ENTRY", 761, 660, 66, 22, 28, 4, .86),
    ("hanaToday", "HANA_TITLE", 99, 24, 98, 34, 3, 3, .88),
    ("hanaToday", "HANA_TASK", 1197, 326, 39, 73, 3, 3, .88),
    ("hanaToday", "HANA_TODAY", 509, 174, 66, 35, 3, 3, .88),
    ("hanaToday", "HANA_CLAIM", 911, 606, 54, 55, 8, 5, .88),
    ("hanaAfter", "HANA_FIRST_GO", 1008, 255, 56, 29, 3, 3, .88),
    ("yardMenu", "YARD_BONUS", 365, 35, 25, 41, 24, 5, .86),
    ("soulBonus", "SOUL_TALISMAN", 377, 131, 45, 45, 3, 530, .88),
    ("soulBonus", "SOUL_BONUS_LABEL", 428, 140, 325, 27, 2, 2, .92),
    ("yardComplete", "YARD_DONE_STAMP", 987, 139, 107, 71, 6, 390, .86),
    ("sixStar", "SIX_PROMPT", 433, 127, 410, 45, 2, 2, .93),
    ("sixStar", "SIX_LEFT", 214, 572, 64, 32, 2, 2, .90),
    ("sixStar", "SIX_CENTER", 608, 572, 64, 32, 2, 2, .90),
    ("sixStar", "SIX_RIGHT", 1001, 572, 64, 32, 2, 2, .90),
    ("autoReady", "AUTO_READY_PROMPT", 545, 306, 215, 30, 3, 3, .94),
    ("autoReady", "AUTO_READY_SKIP", 611, 353, 102, 27, 3, 3, .94),
    ("maxLevel", "MAX_PROMPT", 450, 283, 378, 68, 2, 2, .96),
    ("maxLevel", "MAX_CANCEL", 498, 405, 76, 36, 2, 2, .92),
    ("maxLevel", "MAX_CONFIRM", 703, 405, 76, 36, 2, 2, .92),
    ("cardOpen", "CARD_OPEN_TITLE", 505, 32, 270, 58, 3, 3, .91),
    ("cardResult", "CARD_RESULT_TITLE", 505, 32, 270, 58, 3, 3, .91),
    ("hanaRewards", "HANA_REWARDS", 1194, 193, 39, 73, 3, 3, .90),
    ("hanaRewards", "HANA_TASK_DARK", 1197, 326, 39, 73, 3, 3, .90),
    ("inviteSoul", "INVITE_SOUL11", 231, 256, 109, 29, 2, 2, .85),
)
FIELDS = ("x", "y", "w", "h", "dx", "dy", "threshold")
HEADER = struct.Struct(">6id")


# Optional as a pair. With older packs the daily finish skips daily mail.
MAIL_TEMPLATES = {"DAILY_PACKET": (30, 32), "MAIL_PROMPT": (378, 68)}


def required_keys():
    """Infer PNG keys from this checkout's recognition code, including numbered floors."""
    keys = set()
    for filename in ("Vision.java", "Tasks.java", "Battle.java", "Preparation.java", "Pairing.java"):
        code = (ROOT / "src" / filename).read_text("utf-8")
        for key in re.findall(r'"([A-Z][A-Z0-9_]{2,})"', code):
            if key == "PRESET_NUM":  # Dynamic prefix for numbered controls in controls.dat.
                continue
            if key in MAIL_TEMPLATES or key.startswith("SC_"):
                continue  # Optional controls.
            if key.endswith("_"):
                keys.update(key + str(i) for i in range(10, 14))
            else:
                keys.add(key)
    return keys.difference(row[1] for row in CONTROLS)


def template_plan():
    return {key: dict(frame=key, x=None, y=None, w=None, h=None, threshold=.85)
            for key in sorted(required_keys())}


def check(key, values, expected):
    x, y, w, h, dx, dy, threshold = values
    if any(type(v) is not int for v in values[:6]) or (w, h) != expected:
        raise ValueError(f"{key} 坐标与尺寸必须是整数，模板尺寸必须为 {expected}")
    if not (0 <= x <= FRAME[0]-w and 0 <= y <= FRAME[1]-h):
        raise ValueError(f"{key} 裁剪区域超出 1280×720 画面")
    if not (0 <= dx <= FRAME[0] and 0 <= dy <= FRAME[1]):
        raise ValueError(f"{key} 搜索范围无效")
    if type(threshold) not in (int, float) or not .75 <= threshold <= 1:
        raise ValueError(f"{key} 阈值必须介于 0.75 与 1 之间")


def validate_controls(data: bytes, controls=CONTROLS) -> None:
    """Validate the Java DataInputStream records without needing Pillow."""
    stream = BytesIO(data)
    for _, key, _, _, w, h, *_ in controls:
        name = key.encode("ascii")
        # ASCII keys have the same byte representation in Java modified UTF-8.
        if stream.read(2 + len(name)) != struct.pack(">H", len(name)) + name:
            raise ValueError(f"controls.dat 在 {key} 缺少正确的模板键")
        header = stream.read(HEADER.size)
        if len(header) != HEADER.size:
            raise ValueError(f"{key} 缺少模板参数")
        check(key, HEADER.unpack(header), (w, h))
        pixels = stream.read(w*h)
        if len(pixels) != w*h or min(pixels) == max(pixels):
            raise ValueError(f"{key} 像素缺失或为纯色，无法匹配")
    extra = stream.read()
    if extra:
        if controls is not CONTROLS:
            raise ValueError("控件数据尾部有多余数据")
        from scrolls import SCROLLS
        validate_controls(extra, SCROLLS)


def layout(overrides):
    base = {key: dict(frame=frame, **dict(zip(FIELDS, values)))
            for frame, key, *values in CONTROLS}
    if not isinstance(overrides, dict) or overrides.keys() - base.keys():
        raise ValueError("校准文件必须是已知控件名到参数的 JSON 对象")
    for key, changes in overrides.items():
        spec = base[key]
        if not isinstance(changes, dict) or changes.keys() - spec.keys():
            raise ValueError(f"{key} 的参数名无效")
        expected = spec["w"], spec["h"]
        if changes.get("frame", spec["frame"]) != spec["frame"]:
            raise ValueError(f"{key} 不能更改输入文件名")
        spec.update(changes)
        check(key, tuple(spec[k] for k in FIELDS), expected)
    return base


def load_png(path, sizes):
    try:
        from PIL import Image
    except ImportError:
        raise ValueError("请先在本地 Python 环境安装 Pillow，参见 CALIBRATION.md") from None
    if path.is_symlink() or not path.is_file() or path.stat().st_size > 8 * 1024 * 1024:
        raise ValueError(f"{path.name} 缺失、为符号链接或超过 8 MiB")
    try:
        with Image.open(path, formats=["PNG"]) as image:
            if image.size not in sizes or image.n_frames != 1:
                raise ValueError(f"{path.name} 应为静态 PNG，可用尺寸为 {sizes}")
            return image.convert("RGBA")
    except (Image.DecompressionBombError, SyntaxError, OSError) as exc:
        raise ValueError(f"{path.name} 不是有效的 PNG") from exc


def opaque(patch, key):
    if patch.getchannel("A").getextrema()[0] != 255:
        raise ValueError(f"{key} 含透明像素，请使用不透明的游戏画面")
    rgb = patch.convert("RGB")
    rgb.info.clear()  # Do not copy EXIF, text chunks or color profiles.
    return rgb


def templates(plan_file):
    """Build a fresh three-field manifest from manually chosen, local rectangles."""
    plan = json.loads(plan_file.read_text("utf-8"))
    expected = template_plan()
    if not isinstance(plan, dict) or plan.keys() != expected.keys():
        raise ValueError("模板清单键名不完整或有多余键，请对照 --print-templates")
    files, lines = {}, []
    for key, defaults in expected.items():
        custom = plan[key]
        if not isinstance(custom, dict) or custom.keys() - defaults.keys():
            raise ValueError(f"{key} 模板参数名无效")
        spec = dict(defaults, **custom)
        name = spec["frame"]
        if not isinstance(name, str) or not re.fullmatch("[a-zA-Z0-9_-]{1,80}", name):
            raise ValueError(f"{key} 的 frame 只能填写文件名，不含目录和扩展名")
        x, y, w, h, t = (spec[k] for k in ("x", "y", "w", "h", "threshold"))
        if any(type(v) is not int for v in (x, y, w, h)) or w <= 0 or h <= 0:
            raise ValueError(f"{key} 缺少有效的整数坐标和正数宽高")
        check(key, (x, y, w, h, 0, 0, t), (w, h))
        if t < .78 or (w, h) == FRAME:
            raise ValueError(f"{key} 请设置至少 0.78 的阈值并只截取局部控件")
        image = load_png(plan_file.parent / (name + ".png"), [FRAME, (w, h)])
        patch = image.crop((x, y, x+w, y+h)) if image.size == FRAME else image
        rgb = opaque(patch, key)
        if all(low == high for low, high in rgb.getextrema()):
            raise ValueError(f"{key} 为纯色区域，无法匹配")
        data = BytesIO()
        rgb.save(data, format="PNG")
        if data.tell() > 1024 * 1024:
            raise ValueError(f"{key} 超过 1 MiB，请缩小裁剪范围")
        files[key + ".png"] = data.getvalue()
        lines.append(f"{key} {x},{y},{w},{h} {t}\n")
    files["templates.txt"] = "".join(lines).encode("ascii")
    return files


def generate(folder, crops, specs, controls=CONTROLS):
    result = BytesIO()
    frame_name = None
    for key, spec in specs.items():
        values = tuple(spec[k] for k in FIELDS)
        x, y, w, h = values[:4]
        name = (key if crops else spec["frame"]) + ".png"
        if frame_name != name:
            frame = load_png(folder / name, [(w, h) if crops else FRAME])
            frame_name = name
        patch = frame if crops else frame.crop((x, y, x+w, y+h))
        encoded = key.encode("ascii")
        result.write(struct.pack(">H", len(encoded)) + encoded)
        result.write(HEADER.pack(*values))
        rgb = opaque(patch, key).tobytes()
        result.write(bytes((30*r + 59*g + 11*b) // 100
                           for r, g, b in zip(rgb[::3], rgb[1::3], rgb[2::3])))
    data = result.getvalue()
    validate_controls(data, controls)
    return data


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    source = parser.add_mutually_exclusive_group(required=True)
    source.add_argument("--frames", type=Path, help="1280×720 PNG 画面目录")
    source.add_argument("--crops", type=Path, help="按控件名命名的 PNG 裁片目录")
    source.add_argument("--print-layout", action="store_true", help="输出默认坐标 JSON")
    source.add_argument("--print-templates", action="store_true", help="输出待填写的彩色模板配置")
    source.add_argument("--templates", type=Path, help="从自有彩色模板配置 JSON 生成 PNG 和清单")
    parser.add_argument("--layout", type=Path, help="局部覆盖坐标、搜索范围、阈值的 JSON")
    parser.add_argument("--out-dir", type=Path, default=ROOT / "out/personal",
                        help="生成素材的目录，默认 out/personal")
    args = parser.parse_args()
    if args.layout and not (args.frames or args.crops):
        parser.error("--layout 只能搭配 --frames 或 --crops")
    if args.print_layout or args.print_templates:
        print(json.dumps(layout({}) if args.print_layout else template_plan(), indent=2))
        return
    dest = args.out_dir.resolve()
    assets = (ROOT / "assets").resolve()
    if dest == assets or assets in dest.parents:
        parser.error("请选择项目 assets 以外的私有目录")
    try:
        if args.templates:
            files = templates(args.templates)
        else:
            specs = layout(json.loads(args.layout.read_text("utf-8")) if args.layout else {})
            files = {"controls.dat": generate(args.frames or args.crops, args.crops is not None, specs)}
        for name in files:
            output = dest / name
            if output.exists() or output.is_symlink():
                parser.error(f"{name} 已存在，请用 --out-dir 指定新的目录")
        dest.mkdir(parents=True, exist_ok=True)
        for name, data in files.items():
            with (dest / name).open("xb") as stream:
                stream.write(data)
    except (OSError, ValueError) as exc:
        parser.error(str(exc))
    print(f"已校验并生成 {len(files)} 个文件，保存到 {dest}")


if __name__ == "__main__":
    main()
