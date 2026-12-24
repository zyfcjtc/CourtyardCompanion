<div align="center">
  <img src="./res/drawable-nodpi/courtyard_bunny.png" width="152" alt="庭院小助手图标">
  <h1>庭院小助手 · Courtyard Companion</h1>
  <p>Android 版《阴阳师》助手，一键做日常、刷绘卷，支持单刷和双号自动组队。</p>
  <a href="https://github.com/zyfcjtc/CourtyardCompanion/releases/latest"><img alt="最新正式版" src="https://img.shields.io/github/v/release/zyfcjtc/CourtyardCompanion?label=APK&amp;color=167d70"></a>
  <a href="#下载安装"><img alt="Android 12L 及以上，arm64-v8a" src="https://img.shields.io/badge/Android-12L%2B%20%C2%B7%20arm64-286085?logo=android&amp;logoColor=white"></a>
  <a href="./LICENSE"><img alt="GPL-3.0-only" src="https://img.shields.io/badge/license-GPL--3.0--only-675b98"></a>
  <p>
    <a href="https://github.com/zyfcjtc/CourtyardCompanion/releases/latest/download/CourtyardCompanion-full.apk"><strong>下载完整版 APK</strong></a> ·
    <a href="https://github.com/zyfcjtc/CourtyardCompanion/releases">更新日志</a>
  </p>
  <p>
    <a href="./docs/guide.md">使用教程</a> ·
    <a href="#常见问题">常见问题</a> ·
    <a href="https://github.com/zyfcjtc/CourtyardCompanion/issues/new/choose">反馈问题</a> ·
    <a href="./CONTRIBUTING.md">参与贡献</a>
  </p>
  <p>如果庭院小助手对你有帮助，欢迎给项目点个 Star 🌟</p>
</div>

## 功能简介

- **一键日常**　沿用游戏当前区服和默认角色进入庭院，执行「庭院事务」。可按需领取每日红包和花合战奖励，也可在日常完成后自动关闭游戏。
- **刷绘卷**　选好副本、轮数和限时就能开始。支持单号单刷、两个号各自单刷，或本体和分身组队。
- **[结界管理](./docs/guide.md#结界管理)**　本体和分身可分别设置自动挂卡、寄养和到期提醒，按卡种、星级和收益筛选。旧卡已到期且仍占位时，助手会先核对并领取该卡收益，确认空位后再按方案续挂。**自家育成（实验）** 可补空位或替换满级式神。所有结界任务默认关闭。点任一到期通知，助手只检查该账号已开启的结界任务。日常中遇到结界异常时，助手会尝试回庭院继续日常，并通知处理结果。详见[实机验证范围](./docs/guide.md#验证范围)。
- **双号互邀**　进入庭院后读取双方昵称。首轮核对队友、副本和房间权限，战后尝试开启自动邀请和自动接受。同队自动续战时沿用首轮确认的设置。
- **阵容与御魂**　两个账号可以用不同的游戏内预设。例如 `2,3` 表示第 2 组第 3 队。是否套用预设御魂可单独选择。
- **后台运行**　游戏在独立虚拟屏中运行，切换到其他应用后仍可继续。打开预览即可分别触控，竖屏上下排列，横屏左右排列。
- **任务结果**　在首页点「查看结果」，按账号核对庭院事务、换装、战斗结算和花合战进度。只有确认 100 点宝箱已打开，花合战才算完成。进度未满 100 点时，若勾选了关闭游戏，助手会在确认分数并返回庭院后按设置关闭，保留实际进度。

### 刷绘卷支持的副本

- **八岐大蛇**（单刷、双号自动组队）<br>
  魂十、魂土（悲鸣）、神罚、虚无。
- **御灵**（仅单刷）<br>
  暗神龙、暗白藏主、暗黑豹、暗孔雀，各 1–3 层。
- **觉醒材料**（单刷、双号自动组队）<br>
  火、风、水、雷麒麟，各 1–10 层。

双号自动组队需要两个角色互为游戏好友。选择「组队 · 好友」时，邀请其他玩家和确认开战都需要手动操作。各副本的[实测范围](./docs/guide.md#验证范围)有所不同。

## 界面展示

界面采用和纸米白、墨蓝与朱砂配色，支持跟随系统切换深浅主题。窄窗口使用底部导航，宽窗口使用侧栏。平板横屏时，副本设置和每个账号的阵容并排显示。

<p align="center">
  <a href="./docs/preview-home.svg"><img width="250" src="./docs/preview-home.svg" alt="首页示例，双号日常方案已就绪，可查看上次任务结果"></a>
  <a href="./docs/preview-scrolls.svg"><img width="250" src="./docs/preview-scrolls.svg" alt="刷绘卷示例，本体带分身刷三轮魂土，按账号选择阵容与御魂"></a>
  <a href="./docs/preview-results.svg"><img width="250" src="./docs/preview-results.svg" alt="任务结果示例，按本体和分身对照换装、结算和花合战奖励"></a>
</p>

<p align="center"><sub>首页 · 刷绘卷 · 任务结果　｜　图中为 0.1.1 的模拟数据示意图，点图可放大。</sub></p>

## 注意事项

- **先在游戏里登录。** 助手沿用已有登录状态。首次登录、验证码、换区和换角色都在游戏内完成。画面和昵称在设备上识别。
- **首次使用建议先跑 1 轮。** 请核对游戏内「庭院事务」的勾选项和参与账号的队伍编号。识别到三选一的六星御魂时默认选最右侧，识别到满级式神经验提取提示时会确认。
- **每日红包会领取全部每日邮件奖励。** 开启红包和花合战领奖后，助手会在识别到「每日」红包时确认一键领取。
- **切后台时请保持设备解锁。** 锁屏、系统休眠或厂商省电策略可能中断任务。[关屏运行](./docs/guide.md#关屏运行)是实验功能，关闭内屏后设备仍处于解锁状态。
- 本项目与网易无隶属关系。使用自动化工具存在账号风险，请自行了解游戏规则。反馈问题时请隐去昵称、账号和聊天内容。

## 下载安装

需要 **Android 12L（API 32）及以上**、**arm64-v8a** 和包名为 `com.netease.onmyoji` 的《阴阳师》。仅安装游戏本体即可单人使用，双开需要设备已有可用的系统分身。使用 16 KB 内存页的设备请先查看[原生库兼容性说明](./docs/guide.md#验证范围)。

1. 按 [Shizuku 官方教程](https://shizuku.rikka.app/zh-hans/guide/setup/) 安装并启动 Shizuku。
2. 从 [Releases](https://github.com/zyfcjtc/CourtyardCompanion/releases/latest) 下载 `CourtyardCompanion-full.apk`，安装到游戏本体所在的系统用户下。首次打开会显示「开始前准备」，点「连接 Shizuku」并授权，也可跳过，稍后在「设置 → 开始前准备」重新查看。完整版已内置识图素材和中文识别模型。
3. 确认首页显示「仅本体」或「本体和分身」。第一次可先点「后台登录」或「双号后台登录」，再打开「游戏预览」核对角色。

### 更新已有的正式版

结束任务和游戏预览，在「设置 → 更新」中点「检查应用更新」（旧版叫「检查更新」），点「下载更新」。首次更新时，系统可能要求允许庭院小助手安装应用。按提示授权后回到助手，点「安装更新」，在系统界面确认。装好后可关闭这项权限。

**无需卸载旧版。** 同签名正式版覆盖安装可保留方案、设置和最近一次任务记录。联想 Y700（Android 17）已[实测从 0.1.0 升级到 0.1.1](./docs/guide.md#验证范围)，升级后 Shizuku 授权仍有效。其他机型的虚拟屏与分身支持情况可能不同。

**升级到 0.4.6**　双号同队自动续战时，助手沿用首轮确认的房间权限、副本和阵容，避免因回房时标记短暂消失而停刷。请点「检查应用更新」，单独更新资源无法获得这项修复。覆盖安装后打开一次助手，恢复仍有效的结界提醒。

**从 0.3.2 或更早版本升级**

- 自动挂卡可结算三星、四星和六星太鼓或斗鱼。五星旧卡和无法确认的收益请手动领取。激活新卡前请检查游戏内的自动邀请设置。
- 勾选日常结束后关闭游戏时，即使花合战未满 100 点，助手也会在确认进度并返回庭院后关闭游戏。想手动补分，请在启动前取消勾选。
- 保存启用结界管理的方案后，若保留数据退回 0.3.2，旧版会限制所有方案的新增、保存和单条删除。详见[应用更新](./docs/guide.md#应用更新)。

### 第一个方案

以「双号日常 + 3 轮魂土」为例。

1. 确认首页显示「本体和分身」。进入「任务 → 新建方案」，填写方案名，保留默认开启的「刷副本」。
2. 选择「八岐大蛇 → 魂土 → 组队 · 双号」，指定本体为队长，最多轮数填 `3`，打开「庭院一键完成」。
3. 在「阵容与御魂」分别核对两边的队伍。需要换队时，点「沿用当前」，选「按编号选择阵容」，填写游戏里的分组号和队伍号。需要同时换装再勾选「套用预设御魂」。
4. 展开「运行设置」，按需选择领取每日红包和花合战奖励、完成后关闭游戏。这些设置只对本次启动生效。点「保存并开始」。下次选中这份方案后，可在首页核对运行设置再点「开始」。

只做日常时，关闭「刷副本」。临时刷几轮可以直接点「任务 → 刷绘卷」，无需保存方案。

## 常见问题

<details>
<summary>没有系统分身能用吗？</summary>

可以。助手会进入单人模式，只显示本体。需要双开时，请先在系统设置中为《阴阳师》创建分身并登录，再到「设置 → 实例与登录」重新检测。检测到分身后，可在「设置 → 使用分身」切换模式。助手不会自行创建分身。

</details>

<details>
<summary>庭院事务显示「已领奖」，为什么还停在「每日一签」？</summary>

「已领奖」表示助手看到了游戏的「领取成功」回执。奖励可能还在逐行显示，签到弹窗也可能还没关。任务运行中请先等动画结束。若提示任务已停止，打开「游戏预览」检查弹窗，双号时两边都要看。重新运行前，在首页点「查看结果」确认已结算轮数，避免重复开战。详见[庭院事务与签到](./docs/guide.md#日常与收尾)。

</details>

<details>
<summary>为什么任务结果显示「待核对」？</summary>

助手没有看到足以确认完成的游戏画面。例如花合战已经达到 100 点，但没有确认宝箱开盖。请先打开游戏预览检查，避免重复开战。详见[任务结果](./docs/guide.md#最近一次任务摘要)和[日常收尾](./docs/guide.md#日常与收尾)。

</details>

<details>
<summary>助手会自动更新吗？游戏改版后识别不准怎么办？</summary>

应用本身只自动检查版本，下载安装需要你确认。没有任务或预览运行时，在前台打开首页或设置页即可触发检查，每 24 小时最多自动检查一次。下载支持断点续传，安装前会核对文件和签名。详见[应用更新](./docs/guide.md#应用更新)。

支持资源更新的完整版可在「设置 → 更新」自动或手动获取[签名资源包](./docs/hot-updates.md)。游戏改版后，可先检查资源，再检查应用版本。仍无法识别时，可附上机型、系统版本、助手版本和复现步骤[提交 Issue](https://github.com/zyfcjtc/CourtyardCompanion/issues)，或按[校准说明](./CALIBRATION.md)自行更新模板。

</details>

## 技术栈

助手为每个游戏实例创建独立的虚拟屏。识图模块从指定屏幕取帧，任务流程核对当前页面，再把点击或滑动发回同一块屏幕。

| 模块 | 技术与实现 |
| --- | --- |
| Android 客户端 | Kotlin、Jetpack Compose 和 Material 3 实现[主界面](./src/Courtyard.kt)、[方案编辑](./src/PlanEditor.kt)和[任务结果](./src/Records.kt)。Java 负责[启动校验](./src/PlanManager.java)、[预览与触控](./src/PreviewPanel.java)和[前台服务](./src/Keep.java)。 |
| 实例与触控 | [Shizuku API](https://github.com/RikkaApps/Shizuku-API) 13.1.5 通过 UserService 和 Binder 调用[设备端服务](./src/Bridge.java)。每个实例使用独立的 1280 × 720 `VirtualDisplay`，按屏幕 ID 分发输入。 |
| 画面采集 | [SurfaceTexture、EGL 和 OpenGL ES 2.0](./src/Preview.java) 共享渲染资源，为预览和本地识图提供画面。 |
| 图像识别 | [OpenCV](https://github.com/opencv/opencv) 4.10.0 在指定区域做[模板匹配](./src/Vision.java)，识别按钮、副本、房间和结算状态。 |
| 昵称识别 | [ONNX Runtime Android](https://github.com/microsoft/onnxruntime) 1.22.0 在设备上运行中文 PP-OCRv4 模型。[识别结果](./src/NameReader.java)用于显示角色名和核对组队对象。 |
| 任务与更新 | [任务流程](./src/Tasks.java)按游戏回执推进，[本地记录](./src/RunJournal.java)保存最近进度。[应用更新](./src/AppUpdates.java)通过 GitHub Releases 获取新版，校验 SHA-256 和 APK 签名。 |

## 从源码构建

准备 JDK 17、Python 3.9+、Android SDK 35 和 Build Tools 35.0.1。按[构建说明](./BUILDING.md)设置环境变量后运行以下命令。

```bash
git clone https://github.com/zyfcjtc/CourtyardCompanion.git
cd CourtyardCompanion
python3 scripts/prepare.py
bash gradlew --version
bash tests/run.sh
bash build.sh
```

首次构建时 Gradle Wrapper 会下载 Gradle 和界面依赖。本地调试包输出到 `CourtyardCompanion-debug.apk`。自行构建的签名通常与正式版不同，无法直接覆盖安装。Python 用于准备依赖、校准和离线回放，手机上无需安装 Python。

## 参与贡献

可以从[贡献指南](./CONTRIBUTING.md)开始。欢迎提交代码、文档和[识图素材修正](./docs/contributing-assets.md)。本地测试与调试构建无需官方密钥。遇到敏感信息泄露或更新安全问题，请按[安全说明](./SECURITY.md)私下反馈。

## 相关项目与致谢

感谢以下开源项目的作者和贡献者。

- [moesnow/March7thAssistant](https://github.com/moesnow/March7thAssistant)　参考了从首页一键执行任务、保存常用方案和 Android 后台虚拟屏的使用方式，以及本页的文档结构。
- [nearaura/OnmyojiAutoScript](https://github.com/nearaura/OnmyojiAutoScript/tree/a9732b93bc643705496fec3d7fbc354e5c6f8bc4)　参考了庭院、副本和结界的识别流程。常规识图的 71 张 PNG 中，69 张及其匹配区域、阈值来自该项目。另两张用于识别每日红包和邮件提示。结界识别另有 [105 张随 APK 分发的模板](./realm-assets/realm/NOTICE.txt)。详见[原始路径](./assets/templates.txt)、[素材变更说明](./assets/NOTICE.txt)和[上游许可](./assets/OAS-LICENSE.txt)。
- [RikkaApps/Shizuku](https://github.com/RikkaApps/Shizuku) 与 [Shizuku-API](https://github.com/RikkaApps/Shizuku-API)　为助手提供经用户授权的系统服务访问能力。
- [OpenCV](https://github.com/opencv/opencv) 与 [Microsoft ONNX Runtime](https://github.com/microsoft/onnxruntime)　分别用于图像匹配和本地模型推理。
- [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR) 与 [RapidOCR](https://github.com/RapidAI/RapidOCR)　中文识别模型来自 PaddleOCR，构建时从 `rapidocr-onnxruntime 1.4.4` 中提取 ONNX 模型。
- [chuccp/NestSpace](https://github.com/chuccp/NestSpace/tree/1738a675f0c834c1b2db9a5eba07b522b698dbdf) 与 [asLody/VirtualApp](https://github.com/asLody/VirtualApp)　早期调研多开方案时查阅过这两个仓库。正式版使用系统已有的分身，未集成这两个容器。

## 许可证

庭院小助手的原创代码采用 [GNU GPL 第 3 版](./LICENSE)（`GPL-3.0-only`）。第三方组件和模型适用各自的许可。游戏名称、商标与画面归各自权利人所有。项目许可不授予额外的游戏素材分发权。详见 [版权声明](./NOTICE) 和 [第三方许可](./third_party/README.md)。

<div align="center">
  <a href="https://github.com/zyfcjtc/CourtyardCompanion/graphs/contributors">贡献者</a>　·
  <a href="https://github.com/zyfcjtc/CourtyardCompanion/pulls">提交改进</a>　·
  <a href="https://github.com/zyfcjtc/CourtyardCompanion/releases">更新日志</a>
</div>
