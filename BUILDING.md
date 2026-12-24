# 从源码构建庭院小助手 · Courtyard Companion

适用于 macOS 和 Linux，Windows 用户可在 WSL 中使用 Linux 版工具链。APK 面向 arm64-v8a，最低 Android API 32。构建不需要连接平板或登录游戏。

## 准备环境

安装 JDK 17、Bash、Python 3.9 或更新版本、curl 和 zip。将 JDK 目录设为 `JAVA_HOME`，将 Android SDK 根目录设为 `ANDROID_HOME`。使用 Android Studio 的 SDK 管理器或以下命令安装固定版本的平台及工具。

```sh
sdkmanager "platforms;android-35" "build-tools;35.0.1"
python3 scripts/prepare.py
```

准备脚本从 [Maven Central](https://repo.maven.apache.org/maven2/) 获取缺少的 AAR，使用 SHA-256 校验后缓存到 `tools/`。依赖包括 Shizuku 13.1.5 的 api、aidl、provider、shared 、OpenCV 4.10.0 和 ONNX Runtime Android 1.22.0。脚本还会从 PyPI 获取 rapidocr-onnxruntime 1.4.4 的固定 wheel，只提取中文 PP-OCRv4 识别模型。依次检查 wheel、模型和内嵌字典的 SHA-256，无需安装 Python OCR 运行库。缓存校验失败时会停止，不会覆盖已有文件。

## 构建与测试

使用随仓库提供的 Gradle Wrapper。首次克隆后先运行 `bash gradlew --version`，编辑器测试会使用其中的 Kotlin 编译器。参与开发请看[贡献指南](CONTRIBUTING.md)。第一次运行 `bash build.sh` 会下载 Gradle 8.11.1、Android Gradle Plugin 8.9.2、Kotlin 2.1.20 和 AndroidX 依赖。版本见 [build.gradle](build.gradle)。已有依赖缓存时可使用 `CC_GRADLE_OFFLINE=1 bash build.sh` 离线构建。

```sh
python3 scripts/prepare.py --offline
bash gradlew --version
python3 scripts/assets.py
bash tests/run.sh
bash build.sh
```

构建脚本从校验过的 AAR 重新提取 Java 和原生库，输出签名并验证过的 `CourtyardCompanion-debug.apk`。已存在的 `tools/debug.jks` 会继续使用。新环境默认使用 Android 标准调试密钥 `~/.android/debug.keystore`。该密钥使用公开的测试口令，仅用于本地调试。请勿提交密钥。个人编译的安装包通常与 GitHub 下载版签名不同，不能互相覆盖安装。

### 仅检查界面

将 `JAVA_HOME` 指向 JDK 17、`ANDROID_HOME` 指向已安装 Android 35 的 SDK 后运行 `bash gradlew -PuiPreview=true assembleDebug`。生成的 `build/outputs/apk/debug/CourtyardCompanion-debug.apk` 使用独立包名 `dev.y700.duallab.preview` 和名称「庭院预览版」，模拟一组本体与分身。该包不会连接 Shizuku、启动游戏、检查更新或使用正式版的存储。预览包和普通调试包共用 Gradle 输出路径，安装前请核对 `output-metadata.json` 中的包名。

打开预览版默认跟随系统主题。在该包启动时可传入字符串参数 `layout`，用 `phone` 在平板中查看 360 × 800 dp 浅色窗口，用 `landscape` 请求横屏浅色界面。参数仅对独立预览包有效。Android Studio 的 Compose Preview 也提供横景和任务结果示例。

### 检查资源更新

完整版源码可用 `bash scripts/pack_data.sh --check` 离线检验资源的生成、签名与读取。该模式使用一次性测试密钥，不产生可发布的资源。调试包和正式包分别使用 `v1/test/b<构建号>/` 和 `v1/b<构建号>/`，未填资源公钥时仅使用内置素材。格式、兼容范围与单独的资源发布步骤见[资源更新说明](docs/hot-updates.md)。

完整验收使用 `CC_REQUIRE_ASSETS=1 bash tests/run.sh`，此时缺少素材会直接失败。签名测试只在内存生成一次性密钥。使用 `python3 tests/replay.py --data-pack --scrolls out/v013` 可额外用签名解码后的素材回放。默认测试、打包检查和回放均不读取正式资源密钥。

### 发布完整 APK

发布前请审查并提交拟发布的代码、构建配置与公钥。脚本会拒绝 Git 工作区中未提交的 `src/`、`res/`、`AndroidManifest.xml`、`build.gradle` 和 `scripts/resource-keys.properties` 变动。需要启用在线资源时，先确认正式资源公钥已填入 `stable=`。调试渠道应留空或使用另一把测试公钥。

在准备好仓库内置素材和现有签名的环境中运行 `bash build.sh --release`。通过环境变量提供 `CC_KEYSTORE`（密钥库文件路径）、`CC_STORE_PASSWORD`（由本机安全注入的口令）和 `CC_CERT_SHA256`（可信旧版的签名证书 SHA-256，64 位小写十六进制）。不要把口令写入仓库或构建日志。此模式拒绝个人素材目录，不自动创建签名密钥，核对证书后才输出 `dist/CourtyardCompanion-full.apk`。

后续版本同时递增 `build.gradle` 中的 `versionName`（三段数字）和 `versionCode`，保持包名和签名不变。备份正式签名密钥和口令，避免把它们放进仓库或构建产物。使用与清单一致的 `vX.Y.Z` 标签发布到 `zyfcjtc/CourtyardCompanion`。在正式发布前，核对草稿中的 `CourtyardCompanion-full.apk`、对应源码及其校验值。发布说明使用纯文本，开头写清主要变化。

助手从 [GitHub 最新正式版](https://api.github.com/repos/zyfcjtc/CourtyardCompanion/releases/latest) 读取信息。APK 文件名固定，附件需为 `uploaded` 状态且包含 `sha256:` 开头的 `digest`。改名、迁移仓库或更换签名前，需先考虑已安装版本的更新路径。

未指定 JDK 或 SDK 时，脚本兼容本机旧布局中的 `tools/amazon-corretto-17.jdk/Contents/Home`、`tools/android-35/android.jar` 和 `tools/android-15/`。源码压缩包不附带这些工具。画面回放 `tests/replay.py` 另需本机测试截图和桌面 OpenCV 和 Maven Central 的 `com.microsoft.onnxruntime:onnxruntime:1.22.0` 桌面 JAR。用环境变量 `ORT_DESKTOP` 指定该文件的路径，回放脚本会校验哈希。回放不属于默认测试。

本机备齐截图、识图依赖和 `out/v013` 素材后，完整回归按以下顺序执行。全部通过后再构建并验证设备。

```sh
bash tests/run.sh
python3 tests/replay.py
python3 tests/replay.py --scrolls out/v013
python3 tests/replay_realm.py
```

可选的「每日一签」回放使用双号各三张 1280 × 720 原始截图。将本体截图命名为 `main1.png` 至 `main3.png`，分身截图命名为 `clone1.png` 至 `clone3.png`，放在本机同一目录。运行 `CC_FORTUNE_FRAMES=目录路径 python3 tests/replay.py`，核对签文遮住部分领奖标题时的关闭按钮，并验证有其他确认弹窗时不会点击。截图只留在本机。

用 `CC_PLATE_FRAMES` 指定昵称底纹复核的本机截图目录。`yardpre0.png` 与 `gatefail0.png` 是同一本体使用红色和深色底纹时的庭院，`gatefail1.png` 是分身庭院。需要与历史邀请画面中的角色一致。两个环境变量可同时设置。

### 计时、同队及关屏验证

`bash tests/run.sh` 包含 `python3 tests/check_time_limit.py`。该测试在独立 JVM 中执行生产版 Tasks、进度写入、排队启动、登录与挑战派发逻辑。系统时钟、Android 服务、游戏画面、邀请和输入由测试代码模拟。覆盖战斗中到时、手动收尾、回房后到时、写盘及服务调用延迟、写入失败、结果不明、取消排队和登录画面过期等情况。它不会连接设备。

准备好历史截图和桌面识图库后，`python3 tests/replay.py --endurance-seconds 10800` 会先跑识图回放，再进行 3 小时双号画面交替取样。每秒约两帧，每 1200 帧重新加载识图库。该数据用于检查电脑端图像识别和资源释放，不代表平板帧率、游戏性能或续航。

另可用 `python3 tests/replay.py --identity-cycles 121` 做约两小时的昵称识别压力测试。每分钟新建一次识别会话，检查庭院昵称、重复或变更的好友名、队长与副本标记，并关闭模型与图像资源。只输出计数与资源观测值，不写入昵称。两种持续测试选择一种运行，另开测试时请使用独立的编译目录。

关屏自检不依赖游戏素材。单独保存一次自检的带毫秒时间戳的助手日志，在电脑上运行 `python3 tests/check_panel.py out/panel.log 30m`。短测和两分钟测试分别使用 `short` 和 `2m`。日志必须包含从关屏确认到恢复显示的完整序列，若有重复采样的行会去重。系统显示状态和虚拟屏是否释放需另行核对。

### 检查双号后台登录日志

此检查用于两个实例都从标题页点击「进入游戏」的完整后台登录。先在游戏内确认两个实例各自的登录状态、当前区服和默认角色。自动登录不绑定账号、不加载旧绑定，也不保存选区或选角小图。若游戏打开区服列表，请在游戏里手动选区后重新测试。

在项目根目录用 `adb logcat -T 1 -s CourtyardCompanion > out/login.log` 单独记录一次首页「后台登录」。保持亮屏解锁，等两个庭院都确认后按 Ctrl+C 停止记录，再运行 `python3 tests/check_background.py out/login.log`。日志只需保存在本机。采集已发布的 0.1.0 日志时，请将标签换成 `DualLab`。检查脚本兼容两种标签。

脚本检查助手从前台转入后台，随后两侧各执行一次「进入游戏」并确认庭院。若出现选角页，允许在这两步之间核对一次游戏默认勾选的角色。两侧可以独立跳过选角。该脚本只检查无重试的完整路径。若发生自动重试或实例原本就在庭院，请单独核对日志和画面。

## 结界识别校验

完整源码单独校验 `scripts/realm.sha256` 中的 105 张结界模板和清单、来源、许可。执行 `python3 scripts/verify_realm.py` 可检查源文件，加 `--apk CourtyardCompanion-debug.apk` 可同时校验 APK。固定目录只包含审核过的裁片，不放整屏截图。基础版源码不附带这些图像。结界专用模板不经个人校准目录或在线素材包替换。

`bash tests/run.sh` 包括方案、提醒和结界流程回归。旧方案保留 RPL1–RPL5 原编码，RPL5 的全局提醒仅对原来开启挂卡或寄养的账号生效。需要新字段时使用 RPL6。0.3.2 只识别 RPL1–RPL4。保留数据降级时，任一 RPL5 或 RPL6 方案都会使旧版暂停整个列表的新增、保存和单条删除。

提醒按账号设置，核对整份方案及角色昵称的摘要。若方案指定或优先寄养到另一账号，挂卡和寄养提醒都必须含对方昵称摘要，缺少该摘要的旧提醒失效。登录前的检查未通过时，应验证新通知可重试、旧点击凭据失效，且有效期仍从原定到期时间起算 6 小时。两条通知接连点击时，第二条应保留，第一项检查应继续。

完整源码的 `python3 tests/replay_realm.py` 使用上文的桌面依赖，以固定裁片、合成画面和预设文字输出测试识别逻辑，无需私人截图。

## 使用自备识图素材

默认构建包含随版本维护的 PNG、模板索引、控件和登录样本。无需从设备提取截图。游戏界面变化时可以参照[校准说明](CALIBRATION.md)，用自己的目录临时替换整套模板。

```sh
CC_ASSETS=out/personal python3 scripts/assets.py
CC_ASSETS=out/personal bash build.sh
```

指定目录须提供完整的 `templates.txt`、PNG 模板和 `controls.dat`。自动登录、刷绘卷、已保存方案及首页的本体或双号日常还需要通用入口控件 `entry.dat`。御灵、觉醒材料、单刷按编号出战及副本页和战斗页的第 4–7 队识别需先用 [scripts/scrolls.py](scripts/scrolls.py) 生成扩展版 `controls.dat`。请用包含 `evoTeamCreate.png` 的个人样本重新生成扩展控件。觉醒材料组队的房间标题和邀请内容由本机 OCR 核对。详见[刷绘卷扩展控件](CALIBRATION.md#刷绘卷扩展控件)。

脚本检查所需键、位置与尺寸、PNG 文件头和控件格式，跳过无关文件。构建完成后请在设备上验证识别结果。APK 会包含使用的自定义素材，切勿以含账号信息的画面作为模板。

旧脚本仍可使用 `DUAL_ASSETS`，同时指定时优先使用 `CC_ASSETS`。不指定个人素材目录时，脚本只打包 [scripts/assets.sha256](scripts/assets.sha256) 列出的内置文件，并校验哈希、模板名、控件格式与来源声明。更新裁片时先检查画面与元数据，更新对应哈希和 [来源说明](assets/NOTICE.txt)，随后运行回归测试。模板索引、PNG 和控件应随使用它们的代码一起提交。

## 导出前检查

```sh
python3 scripts/export_source.py
python3 -m zipfile -l dist/CourtyardCompanion-source.zip
```

默认导出包含清单内的源码、测试、构建脚本、说明文档、桌面图标、内置识图素材、[第三方声明](third_party/README.md)以及 [LICENSE](LICENSE) 和 [NOTICE](NOTICE)。构建脚本也会将这两份文件打包到 APK 的 `assets/licenses/CourtyardCompanion/` 目录。

发布 APK 时，请在同一下载页提供与该版本匹配的完整对应源码和构建脚本，并核对第三方依赖、模型与素材的分发条件。

新增源码文件后，请同步更新 `.gitignore` 和 `scripts/export_source.py` 中的 `FILES`。桌面图标 PNG 与 Gradle Wrapper JAR 按路径和 SHA-256 分别校验。替换图标后请核对图片并更新 `ICON_SHA256`。脚本可拦截部分本机路径、设备序列号及密钥格式。请复核 ZIP 内容、代码示例、署名、依赖和分发授权，再决定是否上传。脚本不包含 Git 历史，也不会连接 GitHub。不要上传整个工作目录。

默认的 `dist/CourtyardCompanion-source.zip` 可构建完整版。运行 `python3 scripts/export_source.py --without-assets` 可额外生成 `dist/CourtyardCompanion-base-source.zip`，仅用于构建不含识图数据的基础版。源码导出不读取 `CC_ASSETS` 指向的个人目录，也不包含整屏截图、私钥、SDK、APK 或个人笔记。

### 检查双号日常实测日志

对单次完整的本体带分身魂土测试，传入仅含该次运行的助手日志和预期战斗次数。例如下面的命令检查 2 次。

```sh
python3 tests/check_daily.py out/daily.log 2
```

仅用于「八岐大蛇 → 魂土 → 组队 · 双号」的完整日常流程。请在「任务 → 新建方案」勾选庭院一键完成，本次还需启用花合战和结束后关闭游戏。「任务 → 刷绘卷」的快捷入口只做副本挑战。日志应包含进入庭院、私密组队与战后续邀。检查开战和双方结算顺序、加成关闭、两号的花合战 100 点宝箱开启记录、退出及助手返回的关闭结果。0.13.1 以前的日志缺少宝箱证据，不能通过这项检查。它仅读取本地日志。要验证资源释放，还需在设备上核对进程和虚拟屏。

### OpenCV 线程对照

先运行 `python3 tests/replay.py` 生成主机识图库，再单独运行 `python3 tests/bench_threads.py`。脚本轮换默认、1 和 2 线程设置，为每组启动独立 JVM，预热后用同一批画面测量每帧耗时、P95 和进程 CPU 时间。可用 `--cycles 10 --repeats 3` 指定每次采样的循环数和每组的测试次数。

请核对输出的 `reported`。有些桌面后端对三种设置报告相同的线程数，此时无法证明实际线程数不同。主机测试无法测量平板功耗，也不能据此更改游戏刷新率。

### 真机采样

已授权 ADB 后，把目标设备编号放在本机环境变量 `ANDROID_SERIAL`。先启动要观察的场景，再运行只读采样。脚本不会启动游戏、点击屏幕或截屏。

```sh
python3 scripts/measure_device.py --serial "$ANDROID_SERIAL" --duration 300 --interval 30
```

`--serial` 必填。`--duration` 为 0–86400 整秒，默认 0，只取一次快照。`--interval` 为至少 1 整秒，默认 30。每行输出一条 JSON，末行汇总。单次快照没有 CPU 差值和耗时分布，缺失值为 `null`。

- 助手 CPU 以单核为 100%，可能超过 100%。峰值内存取采样到的最大 PSS（MiB）。电池温度用 °C，电量计读数用 µAh。虚拟屏 Hz 只反映显示模式。
- 点按、滑动耗时统计已回执的服务调用，OCR 统计有计时日志的识别调用。请同时看样本数 `n` 和以毫秒计的 P50、P95。游戏响应时间、实际帧率和节电效果需另行验证。

### 新机型验证清单

1. 核对系统版本、架构、Shizuku 授权和游戏包名。检查本体和已有分身的检测结果及系统选择器顺序。无分身时验证单人模式。
2. 先用触控测试检查横竖屏、独立点击和释放。再验证游戏预览、切后台、返回及结束确认。
3. 用本机素材核对默认区服加载、选角、庭院识别和昵称。双号时确认两侧身份，再验证邀请、结算与停止。单独检查锁屏能否中止自动操作。
4. 支持双号且需要关屏时，先做关屏短测，核对内屏恢复及测试屏释放。比较不同版本时保持相同场景、时长、供电和游戏帧率设置。
