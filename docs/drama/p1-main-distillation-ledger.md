# P1 技术沉淀回 main 台账与冲突处理约定（2026-12-08）

> 本文件发生在 P1 封版之后，仅做技术沉淀台账记录与后续合并约束固化；不改变 `drama-p1` 标签指向，也不修改任何源码、构建脚本或 CI 工作流。

---

## 一、main 基线变更与 PR 合并记录

第一批两条纯跨平台通用基础设施能力已按 **先 PR #7、后 PR #8** 的顺序分别独立合入 `main`（均采用 Merge Commit 保留可追溯合并节点，且两条远端 feature 分支均已保留便于回溯）：

- **`main` 起始基线**：`375b6bbdf3b20c0c180d3768fa34b2ca97c7d68d`（`375b6bb`）
- **`main` 最新 HEAD**：`ae9d4cc846f6e7d4d91b643f2042d045dfd6caa9`（`ae9d4cc`）

| 批次项 | 能力名称 | PR 编号与链接 | 来源分支与提交 | `main` 合并提交（Merge Commit） |
| :--- | :--- | :--- | :--- | :--- |
| **M-01** | 跨页面返回结果通道 | `#7`（https://github.com/e-hai/Architecture/pull/7 ） | `feat/nav-result-channel`（`61e8b6f`） | `78f8c97c3f404cc72d286ff0f51f85ba33f5721c`（`78f8c97`） |
| **M-02** | 跨平台剪贴板与系统分享桥 | `#8`（https://github.com/e-hai/Architecture/pull/8 ） | `feat/platform-share-bridge`（原提交 `5daead6`，按 `main` 分支保护同步 `78f8c97` 后为 `36659b2`） | `ae9d4cc846f6e7d4d91b643f2042d045dfd6caa9`（`ae9d4cc`） |

---

## 二、沉淀能力清单、代码落点与验收结论

### 1. M-01：跨页面返回结果通道（`:core:navigation`）

- **解决什么问题**：为全局架构提供通用的「二级页带参返回」通道，解决多 Tab 并存同款二级页面串台、预测性返回或中间压栈页面提前误消费、重组/旋转重复回调、配置变更或进程重建丢失、以及 Android R8 混淆后恢复失效的问题。
- **核心契约与机制**：`NavResultKey<T>`（显式 `id: String` + `KSerializer<T>`，不依赖 `::class.qualifiedName`）、`NavResultStore`（按一级 `NavKey` 作用域隔离 + `SavedState` 扁平持久化）、`NavResultEffect`（仅当 `ownerKey == currentKey` 回到栈顶时消费即清除）、`Navigator.goBackWithResult` / `setResult` / `hasResult` / `consumeResult` 与 `NavigationState.resultStore`。
- **代码落点（`main` 上 `core/navigation/`，12 个文件）**：
  - `core/navigation/build.gradle.kts`（仅在 `androidHostTest` 新增 1 条测试期依赖 `implementation(libs.robolectric)`）
  - `core/navigation/src/commonMain/kotlin/.../core/navigation/{NavResultKey,NavResultStore,NavResultEffect,NavigationState,Navigator}.kt`
  - `core/navigation/src/commonTest/kotlin/.../core/navigation/{NavResultStoreTest,NavigatorTest,NavResultEffectTest,NavigationComposeTest}.kt`
  - `core/navigation/src/{androidHostTest,iosTest}/kotlin/.../core/navigation/NavigationComposeTest.{android,ios}.kt`
- **验收结论**：
  - PR #7 CI（`KMP Architecture CI`，Run `48021741621`）：3/3 Job 全部 `success`（`Fast Static Checks (Ubuntu)`、`Android Unit Tests, Lint & Prod R8 (Ubuntu)`、`iOS Unit Tests, SwiftLint & Prod Build (macOS)`）。
  - 分支本地 `./kmp check --full` 退出码 `0`：`:core:navigation` Android HostTest `14/14`、iOS Simulator `14/14` 通过（`NavResultStoreTest` 5、`NavigatorTest` 7、`NavResultEffectTest` 2），Python 脚本单测 `24/24` 通过，SwiftLint 0 违规，Android Lint/ProdRelease R8 与 iOS Prod 构建全部通过。

### 2. M-02：跨平台剪贴板与系统分享桥（`:core:ui`）

- **解决什么问题**：为跨端页面提供统一的「写入系统剪贴板并回读校验 / 调起系统原生分享面板」基础设施；以确定性密封契约（`PlatformShareResult.Launched` / `FallbackCopied` / `Unavailable` 与 `PlatformClipboardResult.Success` / `Failure`）取代布尔值返回值，避免系统能力受限时的假阳性反馈或静默吞错。
- **双端平台差异与安全边界**（已写入 KDoc 与 `core/ui/docs/platform-share-bridge.md`）：
  - **iOS**：系统剪贴板写入/回读可能弹出系统剪贴板提示横幅；后台状态剪贴板回读受系统策略限制；Modal 转场无可用顶层 `UIViewController` 时自动降级为 `FallbackCopied`。
  - **Android**：Android 13+ 系统自带剪贴板预览浮层且后台回读受限；页面转场无 Activity 窗口或无匹配分享目标时自动降级为 `FallbackCopied`，剪贴板亦不可用时返回 `Unavailable`。
  - **安全红线**：严禁将账号凭证、鉴权令牌（Token）、私钥或未脱敏敏感日志写入系统剪贴板或系统分享面板。
- **代码落点（`main` 上 `core/ui/`，6 个文件，`core/ui/build.gradle.kts` 零改动）**：
  - `core/ui/src/commonMain/kotlin/.../core/ui/PlatformShareBridge.kt`
  - `core/ui/src/androidMain/kotlin/.../core/ui/PlatformShareBridge.android.kt`（保留 `AndroidPlatformShareBridge` 原实现并新增包内测试工厂 `createAndroidPlatformShareBridge`）
  - `core/ui/src/iosMain/kotlin/.../core/ui/PlatformShareBridge.ios.kt`
  - `core/ui/docs/platform-share-bridge.md`
  - `core/ui/src/commonTest/kotlin/.../core/ui/PlatformShareBridgeContractTest.kt`（4 条契约测试）
  - `core/ui/src/androidHostTest/kotlin/.../core/ui/AndroidPlatformShareBridgeTest.kt`（4 条 Robolectric SDK 34 真实宿主测试）
- **验收结论**：
  - PR #8 CI（Runs `48021750107` 与 `update-branch` 后 `48030815078`）：3/3 Job 全部 `success`；分支本地 `./kmp check --full` 退出码 `0`（`:core:ui` Android HostTest `18/18`、iOS Simulator `14/14`，活跃模块 `allTests` `133/133`）。
  - 合入后 `main` HEAD（`ae9d4cc`）实测：
    - 本地 `./kmp check --full` 退出码 `0`：活跃模块 `allTests` `155/155`（`:core:navigation` `14+14`，`:core:ui` `18+14`），`:shared:testAndroidHostTest` `7/7`，Python 脚本单测 `24/24`，SwiftLint 0 违规，Android Dev/ProdRelease R8 与 iOS Dev Test/Prod Build 全通过。
    - 远端 `main` CI（Run `48040284672`）：`Fast Static Checks (Ubuntu)`（58s）、`Android Unit Tests, Lint & Prod R8 (Ubuntu)`（13m38s）、`iOS Unit Tests, SwiftLint & Prod Build (macOS)`（48m47s）3/3 Job 全部 `success`。（注：PR #7 触发的中间 Run `48030663386` 通过静态与 Android Job 后，iOS Job 因 PR #8 随后合入被并发策略正常取消，由 `48040284672` 完整收口。）

---

## 三、`main` 共享层红线审计结论

在 `main` HEAD（`ae9d4cc`）上实测确认：

1. **零业务语义**：执行 `git diff 375b6bb..ae9d4cc -- core shared | grep -iE "^\+" | grep -iE "drama|episode|series|feed|player|剧|选集|短剧"` 输出为空（`0` 条命中）。
2. **零新增 `features:*` 依赖**：
   - `core/*` 模块全部 `build.gradle.kts` 与源码零 `features:*` 依赖（仅 `NavResultKey.kt:8` KDoc 用法示例在注释文字中提及业务模块可将具体 Key 定义在各自 `features:*:api`，无任何代码依赖）；
   - `shared/` 本次零文件改动，`shared/build.gradle.kts` 仅保持 `375b6bb` 基线原有的 `:features:home:*` 与 `:features:debug:*` 装配。
3. **构建脚本最小化改动**：仅 `core/navigation/build.gradle.kts` 在 `androidHostTest` 测试源集新增 1 条 `implementation(libs.robolectric)`，无任何生产依赖、Compose 运行时依赖或版本库变更。

---

## 四、后续 `app/drama` 并入 `main` 的可执行冲突处理规范

当未来将 `app/drama` 回并或变基到 `main`（`ae9d4cc` 及之后基线）时，必须按以下路径与层级规则逐条裁决，**严禁在共享层保留任何双份副本**：

| 模块/路径范围 | 冲突裁决标准 | 具体执行做法 |
| :--- | :--- | :--- |
| **`core/navigation/**`**（`NavResultKey.kt`、`NavResultStore.kt`、`NavResultEffect.kt`、`NavigationState.kt`、`Navigator.kt`、`NavResultStoreTest.kt`、`NavigatorTest.kt`、`NavResultEffectTest.kt`、`NavigationComposeTest*`、`core/navigation/build.gradle.kts`） | **一律以 `main` 为准** | 使用 `main` 版本覆盖 `app/drama` 同路径文件；彻底丢弃 `app/drama` 上残留的 `"drama.pick_episode"` 注释示例及 `episodeIndex`、`ep_03` 测试固件，保留 `main` 的 `"search.select_item"` 与 `NavResultEffectTest` / Robolectric 测试Runner。 |
| **`core/ui/**` 中的 `PlatformShareBridge*`、`core/ui/docs/platform-share-bridge.md`、及 `PlatformShareBridgeContractTest` / `AndroidPlatformShareBridgeTest`** | **一律以 `main` 为准** | 保留 `main` 版本的双端差异说明、安全提示、文档和 8 条单测；`app/drama` 侧不保留另版 `PlatformShareBridge`。 |
| **`core/ui/**` 与 `core/video/**` 其他未进第一批的原型文件**（如 `DramaDesignTokens.kt`、`ErrorView.kt`/`LoadingView.kt` 改版、`SystemBarsImmersiveEffect*`、`DramaFeedPlayer*`、`DramaFeedMicroProgressBar*`） | **不得借冲突顺手带入 `main`** | 第一批未收口这些文件；若尚未完成后续批次抽象或 VideoKit 上收，并入 `main` 时需保持 `main` 上原有 `core/ui` 与 `core/video` 状态，另案处理。 |
| **`features:drama:api` 与 `features:drama:impl`**（短剧业务代码） | **以 `app/drama` 业务侧为准，且只能留在这里** | 1. 短剧分享文案拼装、深链 URL 格式化（`buildDramaSharePayload`、`performCopyDramaLink`、`performShareDramaToFriends` 等）**必须留在** `features/drama/impl/.../{DramaShareLinkBuilder,DramaActionSheets}.kt` 与 `DramaShareTest.kt`，统一调用 `core.ui.PlatformShareBridge`。<br>2. 若短剧页面接入选集/搜索回传，具体的 `@Serializable` 载荷与 `NavResultKey<T>` 实例**必须定义在** `features/drama/api` 或 `features/drama/impl`，消费端写在短剧 Composable 自身的 `NavResultEffect(...)` 内。<br>3. 如需让 `features:drama` 对接 `main` 的共享通道，只改 `features:drama:*` 内部调用方，**禁止**修改 `core/navigation` / `core/ui` 契约或在 `core/*`、`shared` 另建短剧专用副本。 |

**合入后必跑核验命令**（均须为空且全绿）：

```bash
# 1. 确认共享层增量不含短剧业务词汇与 features:* 依赖
git diff ae9d4cc..<merged-main-head> -- core shared | grep -iE "^\+" | grep -iE "drama|episode|series|feed|player|剧|选集|短剧"
git grep -nE "features:" -- core

# 2. 在合并后运行全量门禁
env -u http_proxy -u https_proxy NO_PROXY="127.0.0.1,localhost" ./kmp check --full
```

---

## 五、封版点声明

- `drama-p0`（Tag 对象 `89ba719`）仍指向封版提交 **`047cf81`**（`047cf811800c87fd4c8ce9dff30eed613fc60220`）；
- `drama-p1`（Tag 对象 `90bebaa`）仍指向封版提交 **`9539513`**（`95395137bbc4fcecaebe3d7fda179a99147b053e`）；
- 本次 M-01 / M-02 向 `main` 的技术沉淀以及本台账文档的新增提交均未修改 `drama-p0` / `drama-p1` 标签本身，也未更改任何已封版作用域内的实现代码。
