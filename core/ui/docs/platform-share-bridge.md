# 跨平台剪贴板与系统分享桥（PlatformShareBridge）

## 能力定位

`PlatformShareBridge` 在 `:core:ui` 中提供纯跨平台的「文本写入系统剪贴板（带回读校验）」与「调起系统原生分享面板」门面，并通过 `rememberPlatformShareBridge()` 向 Compose UI 注入当前宿主实现，单测中可直接使用手写 Fake 替换。

- **输入职责**：只负责把调用方传入的 `label` / `title` / `text` 交给宿主系统；业务文案模板与深度链接拼装应保留在各自业务模块内。
- **确定性结果契约（非布尔值）**：
  - `copyTextToClipboard(label, text) -> PlatformClipboardResult`
    - `PlatformClipboardResult.Success`：非空文本已写入且回读校验一致。
    - `PlatformClipboardResult.Failure(reason)`：空文本、剪贴板服务不可用、系统拒绝或回读不一致。
  - `shareText(title, text) -> PlatformShareResult`
    - `PlatformShareResult.Launched`：已成功调起系统分享面板（Android `ACTION_SEND` Chooser / iOS `UIActivityViewController`）。
    - `PlatformShareResult.FallbackCopied(reason)`：无法调起系统分享面板时，已自动降级写入系统剪贴板且回读校验通过。
    - `PlatformShareResult.Unavailable(reason)`：输入为空或系统分享与降级复制均不可用（明确反馈失败原因，不静默吞错）。

## 已知双端平台行为差异（非缺陷）

- **iOS**：
  - 写入或回读 `UIPasteboard` 可能触发系统级剪贴板提示横幅。
  - App 处于后台时，剪贴板读取/回读受系统隐私策略限制。
  - 在 Modal 呈现或退场转场期间，若无可用顶层 `UIViewController`，系统分享会自动走 `FallbackCopied` 降级路径。
- **Android**：
  - Android 13+ 系统自带剪贴板预览提示浮层（业务层无需再叠加重复的成功 Snackbar/Toast），且后台剪贴板读取受限。
  - 在页面转场中或传入非 Activity `Context` 无法取得承载窗口、或设备无匹配分享接收应用时，会自动降级为剪贴板复制（`FallbackCopied`）；若剪贴板服务也不可用或写入失败，则返回 `Unavailable`。

## 安全提示

- **严禁将账号凭证、鉴权令牌（Token）、会话密钥、私钥或未脱敏的敏感日志直接写入系统剪贴板或传入系统分享面板**，防止被剪贴板监听应用或跨进程分享目标读取泄露。
