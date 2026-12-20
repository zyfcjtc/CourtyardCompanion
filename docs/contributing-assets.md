# 贡献识图素材与日常规则

如果只想反馈漏判，可以在 [Issue](https://github.com/zyfcjtc/CourtyardCompanion/issues/new/choose) 写明助手版本、资源编号、游戏版本、当前页面、遮挡情况、预期按钮和实际表现。缺少可公开分发的图片时，提供坐标或文字描述即可。

## 先在本机校准

按[校准说明](../CALIBRATION.md)准备个人工作目录。原始画面与导出结果留在 `out/` 下。以下两条命令仅查看键名和布局。

```bash
python3 scripts/calibrate.py --print-layout
python3 scripts/calibrate.py --print-templates
```

按校准说明生成个人目录后，可用 `CC_ASSETS=out/personal python3 scripts/assets.py` 检查文件。个人生成的模板清单可能缺少每日红包和邮件提示，也没有公共清单中的上游路径列。请逐项移植变动，保留其他条目。

## 哪些文件可以提交

- 只提交有权分发、完成脱敏且识别所需的最小裁片。在 `assets/NOTICE.txt` 说明来源、许可、版本和修改。去掉图片元数据，检查昵称、头像、UID、区服、通知和二维码。灰度控件文件也能还原图像，请同样逐项检查。
- 彩色模板使用现有键名，联动核对 `assets/templates.txt` 的区域、阈值和来源。新增键或改变动作需要应用代码配合。新增文件还需在 `.gitignore` 中按完整路径放行。
- 仅更新 `scripts/assets.sha256` 内实际变动的项目。比如同时调整确认模板、清单和来源说明时，在仓库根目录执行 `(cd assets && shasum -a 256 UI_CONFIRM.png templates.txt NOTICE.txt)`，把输出替换到对应行。请勿扫描整个个人素材目录。
- `assets/daily.rules` 单独解析，不加入图片校验清单。允许的帧数、动作和重试范围见[资源更新说明](hot-updates.md)。无需修改签名公钥。

## 验证与交付

```bash
unset CC_ASSETS DUAL_ASSETS
bash gradlew --version
python3 scripts/assets.py
CC_REQUIRE_ASSETS=1 bash tests/run.sh
bash scripts/pack_data.sh --check
```

本地自检用当前素材验证格式和签名流程。正式资源发布还要与目标 APK 的内置素材比较。关键按钮受 8 像素边界限制，开战按钮禁止扩大搜索半径。如果游戏改版超出范围，请说明需要更新 APK。

更新内置模板的位置或尺寸时，请同步核对 `AssetCheckTest`、`ResourceKeysTest`、`DataStoreTest` 和回放中的基准坐标，保留 8 像素允许、9 像素拒绝的边界测试。

有本地回放环境时，再运行 `python3 tests/replay.py`、`python3 tests/replay.py --scrolls out/v013`，可加 `--data-pack` 检查签名资源路径。写明验证过的正常画面、遮挡、相似按钮和失效画面，以及修改前后的结果。PR 中只需给出脱敏摘要。
