# 安全问题反馈

涉及签名或更新校验失效、未授权触控、账号信息泄露或敏感文件进入发布包时，请先私下联系维护者。

1. 打开[项目的安全页面](https://github.com/zyfcjtc/CourtyardCompanion/security)。若显示 **Report a vulnerability**，请按 [GitHub 私下报告流程](https://docs.github.com/en/code-security/how-tos/report-and-fix-vulnerabilities/report-privately)提交。
2. 若没有私下报告入口，可在[问题区](https://github.com/zyfcjtc/CourtyardCompanion/issues/new)仅请求维护者提供私下联系方式。等双方确认渠道后再发送细节。
3. 私下提供受影响的助手版本、资源版本、系统环境、触发条件、最小复现和可能的影响。请使用测试账号和虚构数据，移除令牌、个人路径、设备标识、原始画面和完整日志。

请勿向维护者发送你的密码、验证码、签名私钥、密钥库或恢复码。若怀疑凭据已泄露，请尽快撤销或更换相关凭据。发生异常触控时请停止任务，必要时撤销助手的 Shizuku 授权。资源更新后出现异常时，可在检查前回退资源并暂停自动更新。

## 更新与贡献

官方 APK 签名和资源包签名分开管理。仓库里的资源公钥用于验签。普通贡献、测试与调试构建都无需官方私钥。不要把正式凭据放入 PR、工作流或自动化日志。

针对更新校验、签名配置、公开文件清单及工作流的改动，维护者应逐项审查差异，在可信环境重新验证正式发布输入。PR 自动检查只生成本地调试产物。工作流采用[最小权限及固定版本引用](https://docs.github.com/en/actions/reference/security/secure-use)。
