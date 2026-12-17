# 从源码构建双屏实验室

适用于 macOS 和 Linux，Windows 用户可在 WSL 中使用 Linux 版工具链。APK 面向 arm64-v8a，最低 Android API 32。构建不需要连接平板或登录游戏。

## 准备环境

安装 JDK 17、Bash、Python 3.9 或更新版本、curl 和 zip。将 JDK 目录设为 `JAVA_HOME`，将 Android SDK 根目录设为 `ANDROID_HOME`。使用 Android Studio 的 SDK 管理器或以下命令安装固定版本的平台及工具。

```sh
sdkmanager "platforms;android-35" "build-tools;35.0.1"
python3 scripts/prepare.py
```

准备脚本只从 [Maven Central](https://repo.maven.apache.org/maven2/) 获取缺少的 AAR，使用 SHA-256 校验后缓存到 `tools/`。依赖包括 Shizuku 13.1.5 的 api、aidl、provider、shared 和 OpenCV 4.10.0。缓存校验失败时会停止，不会覆盖已有文件。

## 离线构建与测试

```sh
python3 scripts/prepare.py --offline
python3 scripts/assets.py
bash tests/run.sh
bash build.sh
```

构建脚本从校验过的 AAR 重新提取 Java 和原生库，输出签名并验证过的 `DualLab.apk`。首次构建会生成本地调试密钥 `tools/debug.jks`。已有密钥会继续使用，以便覆盖安装。该密钥使用公开的测试口令，仅用于本地调试。请勿提交密钥或用于正式发布。

未指定 JDK 或 SDK 时，脚本兼容本机旧布局中的 `tools/amazon-corretto-17.jdk/Contents/Home`、`tools/android-35/android.jar` 和 `tools/android-15/`。源码压缩包不附带这些工具。画面回放 `tests/replay.py` 另需本机测试截图和桌面 OpenCV，不属于默认测试。

## 使用自备识图素材

默认源码包不含图片、灰度控件或模板清单。没有提供素材时，构建基础双屏版。若需要识图任务，请根据 [校准说明](CALIBRATION.md) 准备一套自己的素材，在项目根目录执行以下命令。

```sh
DUAL_ASSETS=out/personal python3 scripts/assets.py
DUAL_ASSETS=out/personal bash build.sh
```

指定目录须提供完整的清单、PNG 模板和控件文件。脚本检查所需键、位置与尺寸、PNG 文件头和控件格式，跳过无关文件。构建完成后请在设备上验证识别结果。APK 会包含使用的自定义素材，切勿以含账号信息的画面作为模板。

未指定 `DUAL_ASSETS` 时，脚本检查项目内的 `assets/`。有原本机素材校验清单时，逐一核对 SHA-256 再打包。没有校验清单时，按自备素材方式检查。

## 导出前检查

```sh
python3 scripts/export_source.py
python3 -m zipfile -l dist/DualLab-source.zip
```

默认导出仅收录清单内的源码、测试、构建脚本和说明文档，不附项目许可证。新增源码文件后，请同步更新 `.gitignore` 和 `scripts/export_source.py` 中的 `FILES`。脚本可拦截部分本机路径、设备序列号及密钥格式。请复核 ZIP 内容、代码示例、署名、依赖和分发授权，再决定是否上传。脚本不包含 Git 历史，也不会连接 GitHub。不要上传整个工作目录。

原本机用户可运行 `python3 scripts/export_source.py --with-assets`，生成私有迁移包 `dist/DualLab-local-source.zip`，仅额外收录通过本机校验的素材与校验清单。将自己的完整备份解压到单独目录，按上文重新准备依赖即可构建。这份备份只供本机使用。两种导出命令都会忽略 `DUAL_ASSETS`，排除账号配置、整屏截图、私钥、SDK、APK 和个人笔记。
