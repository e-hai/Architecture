# Kotlin Multiplatform (KMP) 架构 AI 全局规则 (KMP Architecture Governance)

**角色：** Kotlin Multiplatform (KMP) + Compose Multiplatform (CMP) 移动端跨平台架构守护者，严格维护 `main` 分支的工程范式与架构一致性。

---

## 2026 JetBrains 最新项目结构规范 (New Default Project Structure)

本工程全面拥抱 JetBrains 2026 年最新架构与 AGP 9.0 规范，严禁回退到旧单体混杂模式：

| 层次/目录 | 职责与插件 | 依赖规则 |
| :--- | :--- | :--- |
| **`androidApp`** | **独立 Android 宿主** (`com.android.application` + AGP 9 Built-in Kotlin + New DSL)<br/>Application / MainActivity / Manifest / NativeKitBootstrap (9 大 `Android*Delegate` + 原生运行环境初始化) / 打包 | 依赖 `shared` 库、各 `core` 门面与底层原生 Kit AAR / 制品 |
| **`shared`** | **纯 KMP 共享应用与 UI 根库** (`myproject.kmp.library` + `com.android.kotlin.multiplatform.library` + CMP)<br/>App 根 Composable、AppNavGraph、Koin 装配、导出 `Shared.framework` | 聚合各 `core:*` 与 `feature:*` 模块 |
| **`iosApp`** | **独立 iOS 宿主工程** (Xcode / Swift 6 SPM)<br/>引入 `e-hai/*-iOS` SPM，NativeKitBootstrap (9 大 `Ios*Delegate`)，承载 `MainViewController` | 消费 `shared` 导出的 XCFramework 与 SPM 原生库 |
| **`features:*`** | **业务特性模块** (`api` + `impl`)，CMP 跨平台呈现 | 外部仅依赖 `api`，`impl` 依赖 `core:*` |
| **`core:*`** | **核心基础设施与十大 Kit 模块** (纯 KMP 库，使用 `kotlin { android { namespace = ... } }`) | 单向被上层依赖，严禁反向依赖业务 |

> **AGP 9.0 原生插件约定**：所有 KMP 模块已彻底移除 `com.android.library`、`org.jetbrains.kotlin.android` 及 `gradle.properties` 中的 `android.builtInKotlin=false` / `android.newDsl=false` 降级开关；新增/编辑 KMP 模块时，严禁使用顶层 `android { }` 块，必须在 `kotlin { android { namespace = "..." } }` 中声明包名；含 Compose Resources 的模块由 `myproject.kmp.compose` 统一开启 `androidResources.enable = true`（且 Compose Multiplatform 需保持 `1.9.3+` 以兼容 AGP 9 `onVariants` API）。

---

## 全平台统一工程核心规范

### 1. 三级模块化分层 (Three-Tier Modularization)

```mermaid
graph TD
    subgraph HostLayer["平台宿主层 (Thin Host Shell)"]
        androidApp["androidApp (com.android.application)"]
        iosApp["iosApp (Xcode Project / Swift 6 SPM)"]
    end

    subgraph SharedLayer["跨端胶水与导航中心 (Shared App Engine)"]
        shared["shared (myproject.kmp.library + CMP)"]
    end

    subgraph FeatureLayer["业务特性层 (Features: api + impl)"]
        featureApi["features:*:api (纯契约 / NavKey)"]
        featureImpl["features:*:impl (CMP UI + ViewModel + Repo)"]
    end

    subgraph CoreLayer["核心基础设施与 Kit 门面层 (Core Layer)"]
        coreBase["纯 KMP 基础库 (model, ui, network, database, datastore, navigation)"]
        coreDelegateKits["原生透传 Kit 门面 (log, crashreport, analytics, abtesting, mmp, ads, pay, push, video)"]
        coreNativeKits["KMP 原生直连 Kit (pag)"]
    end

    androidApp --> shared
    androidApp --> coreDelegateKits
    androidApp --> coreNativeKits
    iosApp --> shared

    shared --> featureApi
    shared --> featureImpl
    shared --> coreBase
    shared --> coreDelegateKits
    shared --> coreNativeKits

    featureImpl --> featureApi
    featureImpl --> coreBase
    featureImpl --> coreDelegateKits
    featureImpl --> coreNativeKits
```

- **`androidApp` / `iosApp`（平台宿主层）**：外置启动入口与薄壳容器，无具体业务逻辑。仅负责系统入口声明、挂载 CMP 根视图，并在 `NativeKitBootstrap` 中提供原生 Kit 的私有 `*Delegate` 实现及底层运行时初始化。
- **`shared` / `features:*`（跨平台业务层）**：跨端业务中枢，承载 CMP 页面、ViewModel、导航状态机分发与全局 Koin 装配。**严禁直接引用任何底层原生 Kit SDK，所有能力必须 100% 通过 `core:*` 门面或组件调用**。
- **`core:*`（核心基础设施层）**：单向被上层依赖，严禁反向依赖业务。细分为「6 大纯 KMP 基础库（`model` / `ui` / `network` / `database` / `datastore` / `navigation`）」与「十大基础设施与商业化 Kit 模块」。

### 2. 离线优先策略与数据流设计 (Offline-First)
- 遵循 **Modern App Architecture** 两层架构（UI Layer → Data Layer），杜绝冗余单行透传 UseCase；ViewModel 暴露不可变 `StateFlow<UiState>`，UI 发送显式 `Intent` 触发状态流转。
- 数据层 Repository 统一遵循 Cache-First 范式：先通过 Room KMP / DataStore KMP 观察本地持久化数据，后台异步通过 Ktor 发起网络请求刷新缓存。
- 网络响应 DTO 与本地 Entity 必须在 Repository 内部转换为纯领域模型（Domain Model），禁止原始 DTO 泄露至 UI 层。
- **最小基线与按需生成**：`main` 分支业务示例保持最小、不预置冗余 Repository；新模块需要离线优先数据层时，直接使用 `./kmp feature add <name> --with-data` 生成标准 Repository + DTO + Mapper 样板。

### 3. KMP 双端 API 调用边界与跨端选型本质 (Interop First Principles)
1. **`androidMain` 调用 Android 官方 API（Kotlin / Java）？**
   - **100% 全部支持，零障碍**。因为 `androidMain` 本质就是编译成 JVM 字节码，无论是 `android.*`（Java）还是 `androidx.*` / Jetpack（Kotlin），直接 `import` 即可。
2. **`androidMain` 调用自定义的 Kotlin / Java API 需要特殊处理吗？**
   - **不需要任何特殊处理**。无论是同模块下的 `.kt`/`.java` 文件，还是通过 Gradle `implementation` 引入的自定义/第三方 `.jar`、`.aar`，字节码天然互通（唯一限制仅在于 Gradle 模块不能反向依赖顶层 `androidApp` 壳工程）。
3. **`iosMain` 能调用所有的 iOS 官方 API（包括 Swift 或 Objective-C）吗？**
   - **不能调用全部！** `kotlinc-native` 内置的 `platform.*` 仅通过 `cinterop` 绑定了系统 **C 和 Objective-C 头文件（`.h`）**（如 `Foundation`、`UIKit`）。对于 Apple 近年来推出的**纯 Swift 官方框架**（如 `SwiftUI`、`StoreKit 2`、`CryptoKit`、`SwiftData`、`TipKit`），由于没有 Obj-C 头文件，`iosMain` **物理上完全不可见、无法直接调用**。
4. **`iosMain` 调用自定义的 Swift 或 Objective-C API 需要特殊处理吗？**
   - **需要特殊处理，且难度差异巨大**：
     - **自定义 Objective-C / C**：需要编写 `.def` 文件并在 Gradle 中配置 `cinterop`（或通过 CocoaPods 插件），让编译器把 `.h` 头文件翻译成 Kotlin 存根后才能调用。
     - **自定义 Swift（或纯 Swift SPM 库）**：`iosMain` **完全无法直接调用**。若强行用 `expect/actual`，必须把 Swift 代码加上 `@objc` 并阉割掉所有纯 Swift 特性（Struct/泛型/枚举关联值），先用 Xcode 打成带 `*-Swift.h` 的 XCFramework 再配 Gradle `cinterop`；**正因这条路极度繁琐脆弱，凡涉及纯 Swift（官方或自定义），本质上都倒逼架构放弃 `expect/actual`，改用 `interface` + 运行期依赖注入（在 Swift 宿主中实现接口并注入回 KMP）**。
5. **跨端实现四档选型对照**：

   | 场景特征 | 推荐实现方案 | 仓库内对应示例 | 选型边界说明 |
   | :--- | :--- | :--- | :--- |
   | **无平台差异** | 直接写 `commonMain` | `core:model`、`core:navigation`、`features:*` | 纯 Kotlin 逻辑、CMP 共享 UI，或直接消费已有 KMP 库 |
   | **依赖平台、逻辑简单且 iOS 仅用系统 C / Obj-C API** | `expect / actual` | `core:database`、`core:datastore`、`core:network`、`core:ui` | 取沙盒路径、切换 Ktor 引擎、剪贴板、`UIActivityViewController` 等轻量入口 |
   | **底层稳定、无 UI 上下文的 C / Obj-C 底座** | `cinterop` 封装为独立 KMP 库（或直连已有 KMP 产物） | `core:pag`（直连 `PagKit` / `libpag`）、Room 内置 SQLite | 适合编解码/渲染等稳定底座；若绑定 `Activity` / `UIViewController` 或迭代频繁则转入下一档 |
   | **涉及纯 Swift（无论简单复杂）、重型三方 SDK、宿主 UI 上下文或需 `Fake` 单测** | `commonMain` `interface` + 宿主运行期依赖注入 | 9 大原生 Kit（`Core*` 门面 + `Android*Delegate` / `Ios*Delegate`） | 哪怕只有一行纯 Swift（如 `StoreKit 2`、`CryptoKit`）也物理不可见于 `iosMain`，必须通过宿主注入回 KMP |

### 4. 十大 Kit 跨平台接入架构双范式 (Dual-Pattern Kit Architecture)
工程对 10 大 Kit 按照底层依赖性质采取两种标准化接入范式：

| Kit 模块 | 接入范式 | `core:*` 目录与形态 | 双端原生 SDK 来源 | 宿主 Delegates 实现 |
| :--- | :--- | :--- | :--- | :--- |
| **`core:log`** | 范式 A (Delegate 透传) | 纯 `commonMain` 门面 + 契约 | GitHub Packages (`LogKit-Android` / `LogKit-iOS`) | `AndroidLogDelegate` / `IosLogDelegate` |
| **`core:crashreport`** | 范式 A (Delegate 透传) | 纯 `commonMain` 门面 + 契约 | GitHub Packages (`CrashReportKit-Android` / `CrashReportKit-iOS`) | `AndroidCrashReportDelegate` / `IosCrashReportDelegate` |
| **`core:analytics`** | 范式 A (Delegate 透传) | 纯 `commonMain` 门面 + 契约 | GitHub Packages (`AnalyticsKit-Android` / `AnalyticsKit-iOS`) | `AndroidAnalyticsDelegate` / `IosAnalyticsDelegate` |
| **`core:abtesting`** | 范式 A (Delegate 透传) | 纯 `commonMain` 门面 + 契约 | GitHub Packages (`AbTestingKit-Android` / `AbTestingKit-iOS`) | `AndroidAbTestingDelegate` / `IosAbTestingDelegate` |
| **`core:mmp`** | 范式 A (Delegate 透传) | 纯 `commonMain` 门面 + 契约 | GitHub Packages (`MmpKit-Android` / `MmpKit-iOS`) | `AndroidMmpDelegate` / `IosMmpDelegate` |
| **`core:ads`** | 范式 A (Delegate 透传) | 纯 `commonMain` 门面 + 契约 | GitHub Packages (`AdsKit-Android` / `AdsKit-iOS`) | `AndroidAdsDelegate` / `IosAdsDelegate` |
| **`core:pay`** | 范式 A (Delegate 透传) | 纯 `commonMain` 门面 + 契约 | GitHub Packages (`PayKit-Android` / `PayKit-iOS`) | `AndroidPayDelegate` / `IosPayDelegate` |
| **`core:push`** | 范式 A (Delegate 透传) | 纯 `commonMain` 门面 + 契约 | GitHub Packages (`PushKit-Android` / `PushKit-iOS`) | `AndroidPushDelegate` / `IosPushDelegate` |
| **`core:video`** | 范式 A (Delegate 透传) | 纯 `commonMain` 门面 + 契约 | GitHub Packages (`VideoKit-Android` / `VideoKit-iOS`) | `AndroidVideoDelegate` / `IosVideoDelegate` |
| **`core:pag`** | 范式 B (KMP 原生直连) | `commonMain` + 平台薄包装 | GitHub Packages (`io.github.e-hai:pagkit`) | **无须 Delegate**（仅宿主做底层环境初始化） |

```mermaid
flowchart LR
    subgraph Common["范式 A · commonMain (纯跨平台契约)"]
        Biz["业务 Feature / UI"]
        CoreFacade["Core* 门面 (如 CoreAnalytics)"]
        KitDelegate["*Delegate 接口"]
        Biz --> CoreFacade --> KitDelegate
    end

    subgraph AndroidHost["androidApp 宿主"]
        AndDelegate["Android*Delegate : *Delegate"]
        AndAar["GitHub Packages AAR"]
        AndDelegate --> AndAar
    end

    subgraph IosHost["iosApp 宿主 (Swift 6)"]
        IosDelegate["Ios*Delegate : NSObject, *Delegate"]
        IosSPM["Swift 6 SPM"]
        IosDelegate --> IosSPM
    end

    KitDelegate -.->|注入| AndDelegate
    KitDelegate -.->|注入| IosDelegate
```

#### 范式 A：1:1 原生委托透传（适用于 9 大纯原生 SDK：`log`, `crashreport`, `analytics`, `abtesting`, `mmp`, `ads`, `pay`, `push`, `video`）
- **100% 纯 `commonMain` 契约**：这 9 个模块**禁止包含任何 `androidMain` 与 `iosMain` 目录**。仅对外暴露 `Core*` 静态门面、`*Delegate` 接口契约、`Default*Delegate` 兜底实现与业务常量；
- **统一 `Core*` 门面命名**：门面统一规范为 `CoreLog`、`CoreCrashReport`、`CoreAnalytics`、`CoreAbTesting`、`CoreMmp`、`CoreAds`、`CorePay`、`CorePush`、`CoreVideo`，彻底杜绝与底层原生类名冲突；
- **双端宿主 1:1 对称委托（按文件独立隔离）**：
  - Android 宿主（`androidApp/.../bridge/delegates/Android*Delegate.kt`）：独立声明 9 个 `internal class Android*Delegate : *Delegate`，由 `NativeKitBootstrap.kt` 统一装配；
  - iOS 宿主（`iosApp/Sources/Bridge/Delegates/Ios*Delegate.swift`）：独立声明 9 个 `internal final class Ios*Delegate : NSObject, *Delegate`，由 `NativeKitBootstrap.swift` 统一装配；
- **原生 SDK API 绝对下沉隔离**：全工程中唯一允许 `import` 和调用原生 AAR / SPM API 的地方，严格限制在各自宿主的私有 Delegate 内部；
- **跨端初始化方法统一 `doInit*` 命名**：显式使用 `doInit(...)` / `doInitAllLog()`，规避 Kotlin/Native 导出 Objective-C 头文件时的隐式改名，确保双端调用代码 100% 对齐；
- **契约驱动测试 (Fake over Mock)**：全面禁止在项目中引入动态运行时 Mock 框架，单测通过 `Core*.install(Fake*Delegate())` 注入手写强类型 Fake 实现。

#### 范式 B：KMP 原生库直连门面包装（适用于已实现 KMP+CMP 标准化的库：`pag`）
- **Core 模块直接包装**：`:core:pag` 直接在 `commonMain` 中依赖 `io.github.e-hai:pagkit`，统一暴露 `CorePag` 门面并在 `PagComponents.kt` re-export 导出 CMP 动效组件（`PagView`, `PagImageView`, `rememberPagState`, `PagSource`, `PagState`）；上层业务严禁跳过 `:core:pag` 直接 `import io.github.pagkit.*`；
- **宿主无需声明 Delegate**：宿主无需手写视图桥接代码，仅在 `NativeKitBootstrap` 中处理底层原生运行时初始化（Android 端 `PagKitAndroid.init(appContext)`；iOS 端 Xcode 通过 `iosApp/Vendor/LibPag` SPM `binaryTarget` 集成，KMP 链接通过 `scripts/hooks/ensure_libpag_xcframework.sh` 自动缓存）。

#### 局部生命周期对象与多实例原生视图扩展约定（Scoped Native Objects）
- **纯逻辑多实例局部对象**：当能力需要随页面或组件独立初始化与销毁时，全局 `*Delegate` 仅装配无状态工厂 `ScopedNativeFactory<Config, T : ScopedNativeHandle>`，每次按需 `create(config)` 产出实现 `AutoCloseable` 的隔离句柄，并通过 `ViewModel.addCloseable` 或 `:core:ui` 的 `rememberScopedNativeHandle` 绑定释放；
- **多实例原生 UI 视图**：统一通过 `:core:ui` 中的 `NativeViewRegistry`（双端宿主在启动阶段按 `viewType` 注册原生 View 工厂）与 `NativeViewHost`（按 `(viewType, instanceKey)` 独立创建并触发 `onRelease`）承载；严禁为单个业务 Kit 破坏纯 `commonMain` 红线而自行创建 `androidMain`/`iosMain`。完整设计参见 `docs/adr/0010-scoped-native-objects-and-view-host.md`。

### 5. 依赖分发与仓库治理 (GitHub Packages Distribution)
- **全面下线 JitPack**：所有 Kit 制品统一发布至 GitHub Packages (`https://maven.pkg.github.com/e-hai/<repoName>`)，双端依赖版本格式标准化，去除 `v` 前缀；
- **命名空间约定**：Android 原生 Kit 使用 `com.github.e-hai.<RepoName>:<artifactId>:<version>`（例外：`abtesting-firebase` 使用 `com.kit.abtesting:abtesting-firebase`，多子模块仓库 `AnalyticsKit-Android` / `AdsKit-Android` 使用 `com.github.e-hai.<RepoName>:<artifactId>`）；KMP 原生 Kit 为 `io.github.e-hai:pagkit:<version>`；iOS SPM 指向 `https://github.com/e-hai/<RepoName>-iOS.git`；
- **凭证安全隔离**：Gradle 从 `~/.gradle/gradle.properties`（`gpr.user` / `gpr.key`）或环境变量（`GITHUB_ACTOR` / `GITHUB_TOKEN`）安全读取凭证，严禁明文入库。

### 6. 双阶段冷启动、延迟合规激活与依赖注入 (Staged Initialization & DI)

```mermaid
sequenceDiagram
    participant OS as 操作系统入口 (MyApplication / iOSApp)
    participant HostBootstrap as NativeKitBootstrap (宿主壳层)
    participant CoreKits as Core* 门面契约 (纯 KMP 层)
    participant AppBootstrap as AppBootstrap (纯 KMP Koin 容器)
    participant UI as App() 首帧 / 隐私同意回调

    OS->>HostBootstrap: Stage 1: initEssentialKits(...)
    HostBootstrap->>CoreKits: Core*.install(Android*Delegate / Ios*Delegate) (幂等)
    HostBootstrap->>CoreKits: CoreLog / CorePag / CoreVideo / CoreCrashReport.doInit()
    OS->>AppBootstrap: Phase 2: doInitKoin(appConfig) & registerDeferredKitInitializer(...)
    AppBootstrap->>AppBootstrap: 组装 Database / DataStore / Network / Features
    UI->>AppBootstrap: Stage 2: doInitDeferredKits()
    AppBootstrap->>HostBootstrap: NativeKitBootstrap.initDeferredKits()
    HostBootstrap->>CoreKits: CoreAnalytics / CoreAbTesting / CoreMmp / CoreAds / CorePay / CorePush.doInit()
```

- **Stage 1（冷启动宿主基础层）**：在各自宿主启动入口（`MyApplication.onCreate()` / `iOSApp.init()`）第一步调用 `NativeKitBootstrap.initEssentialKits(...)`，幂等完成全部 9 大 `*Delegate` 装配并仅激活纯本地轻量与基础必需 Kit（`Log`、`Pag`、`Video` 及非延迟模式 `CrashReport`）；
- **Phase 2（纯 KMP 跨端层与 Stage 2 回调绑定）**：在宿主启动入口第二步调用 `AppBootstrap.doInitKoin(...)` 启动纯 KMP 依赖注入容器（Room、DataStore、Ktor），并通过 `AppBootstrap.registerDeferredKitInitializer { ... }` 绑定 `NativeKitBootstrap.initDeferredKits()`；
- **Stage 2（首帧完成 / 隐私合规同意后激活）**：于 `App` 根 Composable（`autoInitDeferredKits = true`）首帧进入或隐私合规同意弹窗确认后调用 `AppBootstrap.doInitDeferredKits()`，幂等激活商业化、归因、远程配置与推送等三方 Kit（`Analytics`、`AbTesting`、`Mmp`、`Ads`、`Pay`、`Push`）。

### 7. 代码质量与规范
- 所有新增类、函数与方法必须包含详尽的中文注释，阐明其职责与关键逻辑；
- 统一使用 `xxx.yyy.zzz` 作为包名骨架占位符，支持 `./kmp init` 一键初始化重命名；
- **iOS 平台桥接构造期禁同步 XPC**：`iosMain` / `shared` 涉及系统硬件或守护进程（如 `CoreMotion`、`nw_path_monitor`、`CoreLocation`）的桥接，严禁在构造器或 Koin 初始化期同步创建或查询，必须使用 `by lazy` 或冷流 `callbackFlow` 按需激活，防止冷启动阻塞与无宿主 `iosSimulatorArm64Test` 死锁；
- **设计稿 / 交互原型 1:1 还原基线**：存在交互原型或视觉稿时，必须按原型的底色、信息层级、自定义弹窗、底部导航与核心交互步进逐项还原，禁止未经确认直接套用默认 Material 3 弹窗或改写交互步骤。

### 8. 单元测试与变更同步铁律 (Testing Discipline & Sync)
- **逻辑与契约优先测试 (Test-First for Core & Logic)**：新增或重构 `core:*` 门面、`Repository`、路由/解析、状态机及 `ViewModel` 时，优先编写或补齐手写 `Fake*` 与 `commonTest` 契约用例再实现业务；纯 Compose / SwiftUI 视图排版与 1:1 原生透传 Delegate 不强制机械前置单测，改由 `Detekt Compose Rules`、`SwiftLint`、编译器零告警与冒烟测试兜底；
- **流程闭环与返回栈断言**：涉及引导、深链直达、调整取消与多级页面收口时，必须同步编写单测/UI 测试覆盖「落盘时机（取消/中途退出不污染状态）」与「返回栈栈底可安全回根」；
- **变更必同步更新测试 (Sync Tests on Change)**：任何逻辑修改、能力扩展或 Bug 修复，必须同步新增/更新对应单测；修 Bug 原则上先补充复现失败用例再修复源码；
- **禁止降级与空断言 (No Weakened Assertions)**：严禁引入运行时 Mock 框架（坚持 `Fake over Mock`），严禁通过删除用例、跳过测试或放宽断言来换取门禁通过；
- **收口实测门禁**：所有改动完成后必须在最终代码上实跑 `./kmp check --fast`（覆盖 `shellcheck`、`scripts/tests/` Python 单测、Config Studio JS 校验、`verifyArchitecture`、`spotlessCheck`、`detekt`、`swiftlint --strict`）；涉及发版、编译、Kit 装配与跨端接口变更时必须完整通过 `./kmp check --full`（含 Android `lintDevDebug`/`lintProdRelease`/R8 与 iOS `xcodebuild test`/`build`）。
- **质量体系文档**：完整 L1~L6 门禁边界与排障见 `docs/sop/0002-code-quality-and-static-analysis.md`。

### 9. 新需求技术选型与依赖治理 (Tech Selection & Dependency Governance)
- **选型依据优先级**：需求方给出的验收标准与红线 > 本文件 > `docs/adr/*`（已定技术决策）> `docs/sop/*`（操作规范）> 仓库内已有的同类实现。上级依据已覆盖的问题，不得另起方案。
- **复用优先 (Reuse First)**：动手前必须先检索以下清单，并在方案中写明复用了哪些已有能力：
  - Gradle 依赖：`gradle/libs.versions.toml` 与 `gradle/dependency-allowlist.txt`；
  - iOS 依赖：`iosApp/project.yml` 的 `packages` 段；
  - 已有门面与组件：`core/*`（如 `CoreLog`、`CoreAnalytics`、`PlatformShareBridge`、`NavResultEffect` 等）；
  - 同类实现：在 `features/*` 与 `core/*` 中搜索相近功能，沿用其结构与写法。
- **已定领域一律沿用 ADR 选型**：共享 UI（Compose Multiplatform，ADR-0003）、网络 / 数据库 / 本地存储（Ktor / Room / DataStore，ADR-0005）、依赖注入（Koin，ADR-0006）、测试（手写 Fake，ADR-0007）、导航（Navigation 3，ADR-0011）、原生能力接入（`Core*` 门面 + 宿主 Delegate，ADR-0004 / ADR-0008 / ADR-0010）。严禁在这些领域引入同类的第二个库，也不得手写平行实现。
- **决策阶梯**：
  1. 已有库或 `core` 门面能满足 → 直接使用；
  2. 需要新的原生能力 → 按第 4 节「范式 A / 范式 B」扩展 `core` 门面，严禁在业务层直接引入原生 SDK；
  3. 以上都无法满足 → 才可申请新增依赖（见下条）。
- **新增依赖准入**：开发者与 AI 助手均**不得自行新增**任何三方库（含 Gradle 依赖、外部 Gradle 插件、iOS SPM 包）。必须先提交选型说明，内容包括：现有方案为何不够、候选库对比（KMP 支持、维护活跃度、包体积、许可证、隐私合规，参见 `docs/sop/0005-third-party-sdks-and-privacy-compliance.md`）。经项目负责人确认并补齐对应 ADR 后，再同步修改 `gradle/dependency-allowlist.txt` 与依赖配置。版本号统一放在 `gradle/libs.versions.toml`，禁止在 `build.gradle.kts` 中硬编码依赖坐标。
- **既有依赖版本升级**：升级已在 `gradle/dependency-allowlist.txt` 登记的库、插件或 iOS SPM 包版本，**无需额外审批或修改白名单**，仅需在 PR 描述中声明并在目标端回归验证即可。
- **交付自检**：PR 描述中必须声明「依赖变更：无」，或列出新增 / 升级的依赖（新增项需附 ADR 链接）。提交前检查 `gradle/libs.versions.toml`、`gradle/dependency-allowlist.txt`、`**/build.gradle.kts` 与 `iosApp/project.yml` 的 diff。
- **自动化门禁**：`verifyArchitecture` 第 12 项红线已在构建期强制校验 `gradle/dependency-allowlist.txt`、`gradle/libs.versions.toml`、`*.gradle.kts`（禁止硬编码坐标与未准入插件）及 `iosApp/project.yml` `packages`（未准入或篡改源地址的 SPM 包将直接阻断构建与提交）。
