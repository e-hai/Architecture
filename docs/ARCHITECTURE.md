# Kotlin Multiplatform (KMP) 架构设计与技术全景

> **规范基准**：JetBrains 2026 官方推荐结构 (`New Default Project Structure`) + AGP 9.0 + Swift 6 SPM  
> **分支**：`main`  
> **核心组件**：Compose Multiplatform (CMP) + Koin + Room KMP + Ktor + 十大基础设施与商业化 Kit

---

## 1. 架构总览与分层设计

工程遵循严格的**三级模块化分层**，确保平台宿主层、跨平台业务层与底层基础设施层单向依赖、权责分明：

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

### 1.1 三级层次职责

1. **平台宿主层 (`androidApp` / `iosApp`)**：
   - 极薄外壳，声明系统原生入口（Android `Application` / `MainActivity`；iOS `@main struct iOSApp` / `MainViewController`）；
   - 在 `NativeKitBootstrap` 中实现原生 Kit 的私有 Delegate 并注入门面；
   - 依赖底层原生 AAR / Swift SPM 依赖，负责最终打包签名。
2. **跨端胶水层 (`shared`)**：
   - 聚合所有 `features:*` 模块与 `core:*` 模块；
   - 包含根 Composable `App()`、跨特性路由总图 `AppNavGraph.kt` 与依赖注入初始化入口 `AppBootstrap.kt`；
   - 向 iOS 导出 `Shared.framework`。
3. **业务特性层 (`features:*`)**：
   - 严格遵循 `api` 与 `impl` 拆分：
     - `:api`：仅包含供外部调用的契约模型、`NavKey` 路由参数等；
     - `:impl`：包含内部 Composable UI、ViewModel 与 Repository 业务逻辑。
4. **核心基础设施与 Kit 层 (`core:*`)**：
   - **基础库 (6 大纯 KMP 模块)**：`model`、`ui`、`network`、`database`、`datastore`、`navigation`；
   - **十大基础设施与商业化 Kit 模块**：见下文双接入范式说明。

---

## 2. 十大基础设施与商业化 Kit 双接入范式

针对移动端 10 大 Kit，依据底层 SDK 物理形态与跨端成熟度，架构采用两类标准化接入范式：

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

### 2.1 范式 A：1:1 原生委托透传 (Delegate Passthrough)

适用于纯原生 SDK（如 Android AAR、纯 Swift 6 SPM）：

```mermaid
flowchart LR
    subgraph Common["commonMain (纯跨平台契约)"]
        Biz["业务 Feature / UI"]
        CoreFacade["Core* 门面<br/>(如 CoreAnalytics)"]
        KitDelegate["*Delegate 接口<br/>(纯 Kotlin 契约)"]
        Biz --> CoreFacade
        CoreFacade --> KitDelegate
    end

    subgraph AndroidHost["androidApp 宿主"]
        AndDelegate["internal class Android*Delegate : *Delegate"]
        AndAar["GitHub Packages AAR<br/>(com.github.e-hai.*Kit-Android)"]
        AndDelegate --> AndAar
    end

    subgraph IosHost["iosApp 宿主 (Swift 6)"]
        IosDelegate["internal final class Ios*Delegate : NSObject, *Delegate"]
        IosSPM["Swift 6 SPM<br/>(e-hai/*Kit-iOS)"]
        IosDelegate --> IosSPM
    end

    KitDelegate -.->|安装注入| AndDelegate
    KitDelegate -.->|安装注入| IosDelegate
```

**设计要点**：
- **100% 纯 `commonMain`**：禁止在 `:core:<kit>` 中创建 `androidMain` 与 `iosMain` 目录；
- **双端绝对隔离**：原生 SDK 依赖仅存在于顶层宿主，跨端代码零原生污染；
- **测试友好**：内置 `Default*Delegate` 兜底实现，单测与 Compose Preview 绝不崩溃。

### 2.2 范式 B：KMP 原生跨平台库直连 (KMP Native Direct)

适用于官方已基于 KMP + CMP 编译好双端二进制（JVM 字节码与 Kotlin/Native `.klib`）的 SDK（以 `PagKit` 为代表）：

```mermaid
flowchart LR
    subgraph CorePag[":core:pag 模块 (直接包装)"]
        PagKitDep["implementation(libs.pagkit)"]
        CorePagFacade["CorePag 门面对象"]
        PagViewWrap["PagView / rememberPagState 导出"]
        PagKitDep --> CorePagFacade
        PagKitDep --> PagViewWrap
    end

    subgraph SharedAndFeatures["业务层 (shared / features)"]
        UI["PagView(source = PagSource.RawResource(...))"]
        UI --> PagViewWrap
    end
```

**设计要点**：
- 无须声明 `*Delegate` 接口与桥接；
- `:core:pag` 通过 `CorePag` 与 `PagComponents.kt` 统一封装 `PagView`、`PagImageView`、`rememberPagState` 与 `PagSource`，严禁业务层直接 `import io.github.pagkit.*`；
- 宿主仅需处理平台底层初始化：
  - Android：`NativeKitBootstrap` 中调用 `PagKitAndroid.init(appContext)` 提取原生 `.so`；
  - iOS：Xcode 通过 `iosApp/Vendor/LibPag` 本地 Swift Package (`binaryTarget`) 自动拉取并嵌入 `libpag.xcframework`，Gradle Kotlin/Native 链接阶段由 `scripts/hooks/ensure_libpag_xcframework.sh` 自动将官方包缓存至 `.gradle/libpag-ios/`（8MB 二进制零入库）。

---

## 3. 分阶段冷启动与延迟合规激活时序 (Staged Boot & Deferred Activation)

工程执行**“基础即时装配 + 三方延迟激活”**双阶段冷启动，既保障跨端门面零空窗期，又兼顾首帧性能与隐私合规前置：

```mermaid
sequenceDiagram
    participant OS as 操作系统入口 (MyApplication / iOSApp)
    participant HostBootstrap as NativeKitBootstrap (宿主壳层)
    participant CoreKits as Core* 门面契约 (纯 KMP 层)
    participant AppBootstrap as AppBootstrap (纯 KMP Koin 容器)
    participant UI as App() 首帧 / 隐私同意回调

    Note over OS,HostBootstrap: 【Stage 1：冷启动全量装配 Delegate + 激活本地必需 Kit】
    OS->>HostBootstrap: initEssentialKits(...)
    HostBootstrap->>CoreKits: Core*.install(Android*Delegate / Ios*Delegate) (幂等)
    HostBootstrap->>CoreKits: CoreLog / CorePag / CoreVideo / CoreCrashReport.doInit()
    HostBootstrap->>HostBootstrap: PagKitAndroid.init(context) (若为 Android)

    Note over OS,AppBootstrap: 【Phase 2：纯 KMP 容器与 Stage 2 回调注册】
    OS->>AppBootstrap: doInitKoin(appConfig) & registerDeferredKitInitializer(...)
    AppBootstrap->>AppBootstrap: 组装 Database(Room) / DataStore / Network(Ktor) / Features

    Note over UI,HostBootstrap: 【Stage 2：首帧完成或隐私同意后幂等激活三方商业化 Kit】
    UI->>AppBootstrap: doInitDeferredKits()
    AppBootstrap->>HostBootstrap: NativeKitBootstrap.initDeferredKits()
    HostBootstrap->>CoreKits: CoreAnalytics / CoreAbTesting / CoreMmp / CoreAds / CorePay / CorePush.doInit()
```

---

## 4. 依赖管理与 GitHub Packages 分发机制

工程已全面下线 JitPack，所有自研基础设施与商业化 Kit 统一托管于 GitHub Packages：

### 4.1 Maven 仓库统一配置 (`settings.gradle.kts`)

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()

        // 统一从 ~/.gradle/gradle.properties 读取 GITHUB_ACTOR 与 GITHUB_TOKEN
        val ghUser = providers.gradleProperty("gpr.user").orNull
            ?: System.getenv("GITHUB_ACTOR") ?: ""
        val ghToken = providers.gradleProperty("gpr.key").orNull
            ?: System.getenv("GITHUB_TOKEN") ?: ""

        val githubKits = listOf(
            "LogKit-Android", "CrashReportKit-Android", "AnalyticsKit-Android",
            "AbTestingKit-Android", "MmpKit-Android", "AdsKit-Android",
            "PayKit-Android", "PushKit-Android", "VideoKit-Android", "PagKit"
        )
        githubKits.forEach { repoName ->
            maven {
                name = "GitHubPackages-$repoName"
                url = uri("https://maven.pkg.github.com/e-hai/$repoName")
                credentials {
                    username = ghUser
                    password = ghToken
                }
            }
        }
    }
}
```

### 4.2 统一版本目录 (`gradle/libs.versions.toml`)

- 移除遗留 `v` 前缀（如 `1.0.1` 替代 `v1.0.1`）；
- 命名空间标准化：
  - Android 原生 Kit：`com.github.e-hai.<RepoName>:<artifactId>:<version>`（例外：`abtesting-firebase` 使用 `com.kit.abtesting:abtesting-firebase`，多子模块仓库 `AnalyticsKit-Android` / `AdsKit-Android` 使用 `com.github.e-hai.<RepoName>:<artifactId>`）
  - KMP 原生 Kit：`io.github.e-hai:pagkit:<version>`
  - iOS 端：Swift Package Manager 指向 `https://github.com/e-hai/<RepoName>-iOS.git`

---

## 5. 跨端 API 互操作原则 (Interop First Principles)

1. **Android 端无损互通**：`androidMain` 编译为 JVM 字节码，可直接调用 Android 原生 API 与自定义 AAR，无任何中间阻碍。
2. **iOS 端 Obj-C 与 Swift 边界隔离**：
   - Kotlin/Native 仅通过系统 C/Objective-C 头文件桥接（`platform.*`）；
   - **纯 Swift 6 框架（如 SwiftUI, StoreKit 2）与带有纯 Swift 特性的 SPM 库对 Kotlin/Native 物理不可见**；
   - 架构严禁强行使用残缺的 `@objc expect/actual` 伪互操作，必须坚决采用 **接口契约（Interface）+ 宿主运行期依赖注入（Delegate Pattern）**。

### 5.1 跨端实现四档选型对照表

| 场景特征 | 推荐实现方案 | 仓库内对应示例 | 选型边界说明 |
| :--- | :--- | :--- | :--- |
| **无平台差异** | 直接写 `commonMain` | `core:model`、`core:navigation`、`features:*` | 纯 Kotlin 逻辑、CMP 共享 UI，或直接消费已有 KMP 库 |
| **依赖平台、逻辑简单且 iOS 仅用系统 C / Obj-C API** | `expect / actual` | `core:database`、`core:datastore`、`core:network`、`core:ui` | 取沙盒路径、切换 Ktor 引擎、剪贴板、`UIActivityViewController` 等轻量入口 |
| **底层稳定、无 UI 上下文的 C / Obj-C 底座** | `cinterop` 封装为独立 KMP 库（或直连现成 KMP 产物） | `core:pag`（直连 `PagKit` / `libpag`）、Room 内置 SQLite | 适合编解码/渲染等稳定底座；若绑定 `Activity` / `UIViewController` 或迭代频繁则转入下一档 |
| **涉及纯 Swift（无论简单复杂）、重型三方 SDK 或需 Fake 单测** | `commonMain` `interface` + 宿主运行期依赖注入 | 9 大原生 Kit（`Core*` 门面 + `Android*Delegate` / `Ios*Delegate`） | 哪怕只有一行纯 Swift（如 `StoreKit 2`、`CryptoKit`）也物理不可见于 `iosMain`，必须通过宿主注入回 KMP |

> **一句话原则**：无平台差异放 `commonMain`；系统简单能力用 `expect / actual`；底层 C/Obj-C 底座可走 `cinterop`；沾到纯 Swift、重型三方 SDK、宿主 UI 上下文或需要 `Fake` 单测，一律 `interface` + 宿主运行期注入。

---

## 6. 离线优先与数据流设计 (Offline-First Architecture)

严格遵循 Google **Modern App Architecture** 两层架构规范（UI Layer → Data Layer），杜绝冗余单行透传 UseCase：

- **单向数据流 (UDF)**：ViewModel 暴露不可变 `StateFlow<UiState>`，UI 发送显式 `Intent` 触发状态流转；
- **Cache-First 范式**：Repository 优先通过 Room KMP 观察本地数据，后台异步触发 Ktor 请求刷新本地持久化；
- **领域模型防污染**：网络 DTO 与 Room Entity 严禁外露至 UI 层，必须在 Repository 内部映射为纯领域模型（Domain Model）。
