# P1 技术沉淀回 main 台账与单向提炼硬约束（2026-12-08）

> 本文件发生在 P1 封版之后，仅做技术沉淀台账记录与单向提炼硬约束固化；不改变 `drama-p1` 标签指向，也不修改任何源码、构建脚本或 CI 工作流。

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

## 四、单向提炼沉淀与双线独立演进硬约束

> 本节全部条款均为仓库级硬约束，非建议性指引，任何后续维护与技术提取必须无条件遵守。

1. **分支定位声明（不合并铁律）**：`app/drama` 的长期定位是**原型与真实项目条件下的测试场**，**永远不向 `main` 做整枝合入、不做回并、不做变基同步、不做谁覆盖谁**。`main` 只接收从 `app/drama` 实践中被验证可通用的单点能力，每项能力必须单独起分支、单独开 PR、单独验收合入。
2. **双线独立并存约束**：同一能力在 `main` 与 `app/drama` 上各自保留一份实现，属于两条独立演进线的正常双态并存——**不视为重复代码，不需要双向同步**；严禁以「消除重复」为由删除、覆盖或强行统一任意一条分支上的既有实现。
3. **能力提炼准入条件（必须同时满足）**：任何拟进入 `main` 的能力必须全部满足以下硬性条件（第一批 M-01、M-02 均已按此标准验收通过）：
   - **业务无关性**：脱离短剧与具体业务场景后依然独立成立；
   - **依赖边界**：共享层（`core:*`、`shared`）不引入或引用任何新增 `features:*` 依赖；
   - **零业务语义**：共享层代码中不含剧集、选集、推荐流、播放器、角色、剧名、短剧等任何业务命名与示例；
   - **独立测试完备**：具备手写 Fake 驱动的独立单测（禁止引入动态运行时 Mock 框架）；
   - **全量门禁全绿**：在目标分支与 `main` 上运行 `./kmp check --full` 退出码必须为 `0`，且远端 CI 全部 Job 通过。
4. **单向提炼标准流程（禁止夹带历史）**：
   - 固定流程：`从 main 最新基线起独立分支` → `仅提取该单点通用能力，剥离全部业务命名与示例并补齐注释/文档与单测` → `发起以 main 为 base 的独立 PR` → `本地与 CI 全部通过后再合入 main`。
   - **严禁将 `app/drama` 整条分支拉入 `main`，也严禁将 `app/drama` 的提交历史带入 `main`**。
5. **业务归属与契约演进硬边界**：
   - 短剧专属的分享文案模板、分享链接格式、选集回传 Key 与载荷定义、剧集目录与播放状态数据、播放器胶水逻辑，**必须永久留在 `features:drama`（及短剧实验分支对应宿主实现中），永远不得进入 `main`**。
   - 若未来 `main` 需要支持更丰富的业务诉求，只允许在 `core:*` 侧重构或扩展**纯通用契约接口**，严禁向共享层反向引入任何业务概念。
6. **第一批已落地能力在 `app/drama` 上的保留策略**：已在 `main` 落地的 **M-01（跨页面返回结果通道）** 与 **M-02（跨平台剪贴板与系统分享桥）** 在 `app/drama` 上现有的同名实现，严格按第 2 条执行——**原样保留在 `app/drama` 上继续服务短剧业务，不做删除、不做改写、不与 `main` 版本比对合并或同步覆盖**。

---

## 五、封版点声明

- `drama-p0`（Tag 对象 `89ba719`）仍指向封版提交 **`047cf81`**（`047cf811800c87fd4c8ce9dff30eed613fc60220`）；
- `drama-p1`（Tag 对象 `90bebaa`）仍指向封版提交 **`9539513`**（`95395137bbc4fcecaebe3d7fda179a99147b053e`）；
- 本次 M-01 / M-02 向 `main` 的技术沉淀以及本台账文档的新增提交均未修改 `drama-p0` / `drama-p1` 标签本身，也未更改任何已封版作用域内的实现代码。
