# 本地校准识图素材

基础双屏版可直接按 [构建说明](BUILDING.md) 编译。需要识图时，请用自己有权使用的画面准备两组素材。灰度控件保存在 `controls.dat`，彩色模板使用独立 PNG 和 `templates.txt`。公开源码不附游戏图片、识别数据或第三方模板清单。

所有命令在项目根目录执行。校准工具不联网，不控制设备。读取 PNG 需要本地 Python 环境装有 Pillow。只查看坐标、列出模板名或构建已校准的素材包无需 Pillow。

```sh
python3 -m venv out/calibration-env
. out/calibration-env/bin/activate
python3 -m pip install Pillow
mkdir -p out/raw
python3 scripts/calibrate.py --print-layout
```

如果在离线电脑操作，请事先准备与 Python 版本匹配的 Pillow 安装包并从本地安装。建议不要使用包含个人资料、通知、聊天、账号昵称或二维码的区域。校准会丢弃原始 PNG 元数据，裁片中可见的文字和图像仍会保留。生成的灰度数据也可还原为小图。请将原图、配置、输出和带素材的 APK 留在本地。

## 第一步 · 灰度控件

准备横向、正向、无边框的单个游戏画面，每张 1280×720。将以下 21 张静态 PNG 放在 `out/raw/`。不应包含平板状态栏、助手工具栏或另一侧预览。不要把双屏截图整体缩小到这个尺寸。

| 文件名 | 画面要求 |
| --- | --- |
| `home.png`、`list.png` | 庭院探索灯笼、探索地图的御魂入口 |
| `nine.png` | 八岐大蛇层数列表，能同时看到第十至十三层 |
| `ten.png`、`eleven.png`、`twelve.png`、`thirteen.png` | 分别选中相应层级，显示标题，十一层还要有队伍预设、组队和挑战按钮 |
| `preset.png`、`short.png` | 预设列表能看到出战和换装按钮、预设人数不足时的提示 |
| `room.png`、`unlock.png` | 十一层队长房间显示锁定标记和挑战按钮、解锁后的同一位置 |
| `team.png`、`private.png` | 组队面板的创建入口、创建房间时的仅邀请选项和创建按钮 |
| `team2.png`、`prebattle.png` | 战斗预设的分组高亮、阵容选择确认按钮 |
| `ready.png`、`win.png` | 开战准备画面的阵容入口和准备按钮、胜利结算 |
| `treasure.png`、`repeat.png` | 发现宝藏、继续邀请及确认和取消选项 |
| `gear.png`、`geared.png` | 换装确认提示、换装成功提示 |

仅有剪裁好的控件也可使用。运行 `--print-layout` 查看键名和固定宽高，按 `键名.png` 命名，例如 `LANTERN.png`。以下两条命令选一种。

```sh
python3 scripts/calibrate.py --frames out/raw
python3 scripts/calibrate.py --crops out/controls
```

若控件位置有差异，可将需要修改的键写入 `out/layout.json`，再给上述命令加上 `--layout out/layout.json`。下例只改一个控件的左上角和阈值。

```json
{
  "SWAP": {"x": 876, "y": 164, "threshold": 0.82}
}
```

原点在左上角，坐标单位为像素。`dx` 和 `dy` 为水平、垂直搜索容差，`threshold` 在 0.75 到 1 之间。控件名、来源文件名和宽高固定。脚本会检查边界、尺寸、纯色和透明区域。成功后在 `out/personal/controls.dat` 写入 37 个控件，共 234375 字节。

## 第二步 · 彩色模板

从当前项目的识别逻辑生成一个空白配置。下面的重定向仅在第一次创建时执行，避免覆盖已填写的文件。

```sh
python3 scripts/calibrate.py --print-templates > out/raw/plan.json
```

为每个键填写自己量出的矩形。`frame` 是配置文件同目录的 PNG 文件名，不含扩展名，只允许英文字母、数字、下划线和连字符。多个模板可以使用同一个画面。下例仅展示一个键的填写方式，坐标纯属示例，请在实际画面上测量。

```json
{
  "UI_CONFIRM": {"frame": "dialog", "x": 600, "y": 400, "w": 80, "h": 32, "threshold": 0.85}
}
```

- 若 `dialog.png` 是 1280×720 的完整画面，脚本从 `x,y` 开始裁出宽 `w`、高 `h` 的模板。只保留稳定、能与其他按钮区分开的内容。
- 若 `dialog.png` 已裁好，尺寸必须恰好为 `w×h`，仍需填写它在游戏画面中的左上角位置。
- 每张输入 PNG 上限 8 MiB。彩色裁片必须为不透明且非纯色的静态图，重新编码后不超过 1 MiB。彩色匹配阈值范围为 0.78 到 1。
- 保存全部键，保持原有大小写。更换源码版本后重新运行 `--print-templates` 核对新增或删除的键。

```sh
python3 scripts/calibrate.py --templates out/raw/plan.json
```

此命令在同一输出目录生成彩色 PNG 和 `templates.txt`。清单每行按空格分隔为键名、`x,y,w,h` 和阈值。若自行维护清单，彩色 PNG 可小于清单里的搜索区域。请手动检查原始裁片中没有敏感内容。

## 第三步 · 校验与构建

```sh
DUAL_ASSETS=out/personal python3 scripts/assets.py
DUAL_ASSETS=out/personal bash build.sh
```

生成工具默认不覆盖已有文件，不写入项目的 `assets/`。重新校准时可在第一步和第二步都加上相同的 `--out-dir out/personal-v2`，并同步修改 `DUAL_ASSETS`。源码导出不包含这些本地素材，带素材的 APK 会包含校准结果。请勿将个人 APK 当作无素材源码发布。

校验能发现尺寸、文件和格式问题，无法确认裁片含义或识别准确率。部分界面还有固定的搜索区域和颜色判断。首次测试请使用任务中心的只识别模式，先核对画面判断是否正确。
