# 参与庭院小助手

欢迎报告识别失败、补充机型适配结果、修改代码或改进文档。没有平板、游戏账号或官方签名密钥也能贡献。

| 我想做什么 | 从这里开始 |
| --- | --- |
| 反馈问题、提出建议 | [新建 Issue](https://github.com/zyfcjtc/CourtyardCompanion/issues/new/choose)，写明版本和最短复现步骤 |
| 改识图素材或日常规则 | [素材贡献指南](docs/contributing-assets.md) |
| 修改代码或界面 | [构建说明](BUILDING.md)及下方验证步骤 |
| 反馈安全问题 | [私下报告](SECURITY.md) |

## 从分支到 PR

1. Fork 仓库，基于最新的 `main` 新建分支。一次 PR 聚焦一个问题。改动任务默认行为、存储格式或权限前，建议先在 Issue 里讨论。
2. 修复问题时，先用生产代码复现，再补充回归测试。涉及触控时同时检查正确操作、弹窗遮挡、过期画面和避免重复点击。保留已保存方案的兼容性。
3. 新增源码、文档或测试时，按路径更新 [Git 白名单](.gitignore) 和 [源码导出清单](scripts/export_source.py)。新增素材另见素材指南。不要扩大到整个目录。
4. 检查 `git status --short` 和 `git diff --cached`，只提交相关文件。向上游 `main` 发起 PR，说明改动、风险和已验证的场景。纯文档修改可仅说明核对过的链接与指令。

## 本地验证

在项目根目录准备 JDK 17、Bash 和 Python 3.9+。首次运行 `bash gradlew --version` 获取固定版本的 Gradle，测试会使用其中的 Kotlin 编译器。完整仓库可执行以下命令。

```bash
bash gradlew --version
python3 scripts/assets.py
CC_REQUIRE_ASSETS=1 bash tests/run.sh
bash scripts/pack_data.sh --check
```

开发应用时再按[构建说明](BUILDING.md)安装 Android SDK 35 和 Build Tools 35.0.1，执行 `python3 scripts/prepare.py` 及 `bash build.sh`。只看界面可用独立的[预览版](BUILDING.md#仅检查界面)。自行编译的调试包通常不能覆盖官方版，请保留正式版数据。

[PR 检查](.github/workflows/pr.yml)运行上述测试、资源校验及普通调试构建。依赖个人截图的回放和真机测试留在本地，不要求贡献者提供原始画面。提交时注明哪些步骤尚未验证。

## 发布边界

测试使用一次性内存密钥。请保留官方公钥配置，个人渠道实验留在本地。PR 不会自动签发正式资源、创建版本或发布 APK。合并后由维护者检查签名、对应源码、素材来源及版本兼容性，再独立发布。

项目原创代码采用 [GPL-3.0-only](LICENSE)。请确认有权提交所贡献的内容，保留第三方版权、许可和修改说明。
