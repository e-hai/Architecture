# 架构全景与时序图

本文档为工程的架构可视化参考，所有模块边关系、Kit 接入范式与冷启动时序均以实际构建脚本（`settings.gradle.kts`、`build-logic/`、`shared/build.gradle.kts`）及双端宿主代码（`NativeKitBootstrap`、`AppBootstrap`、`iOSApp.swift`）为准。治理规则与红线约束见 [../AGENTS.md](../AGENTS.md)。

---

## 1. 三级模块化分层与依赖红线

下图标注了工程真实存在的正向依赖（实线）、按构建条件启用的依赖（虚线）以及由 `verifyArchitecture` 构建期强制拦截的禁止依赖（`❌` 虚线）。

```mermaid
flowchart TD
    subgraph HostLayer["平台宿主层 (Thin Host Shell)"]
        androidApp["androidApp (com.android.application / AGP 9)"]
        iosApp["iosApp (XcodeGen / Swift 6 SPM)"]
    end

    subgraph NativeArtifacts["底层原生 SDK 制品"]
        androidAar["GitHub Packages AAR (9 大 Kit)"]
        iosSpm["Swift 6 SPM (9 大 Kit + Vendor/LibPag)"]
    end

    subgraph SharedLayer["跨端胶水与导航中枢"]
        shared["shared (myproject.kmp.library + CMP / Shared.framework)"]
    end

    subgraph FeatureLayer["业务特性层 (Features)"]
        featureApi["features:*:api (NavKey / 纯契约)"]
        featureImpl["features:*:impl (CMP UI / ViewModel / Repo)"]
        featureDebug["features:debug:{api,impl} (调试台)"]
        otherFeatureImpl["其他 features:*:impl"]
    end

    subgraph CoreLayer["核心基础设施与 Kit 门面层 (core:*)"]
        coreModel["core:model (领域模型 / AppConfig)"]
        coreNav["core:navigation (Navigation 3 / NavResultStore)"]
        coreData["core:network / database / datastore"]
        coreUi["core:ui (主题 / ShareBridge / NativeViewHost)"]
        coreDelegateKits["范式 A · 9 大纯 commonMain Kit 门面"]
        corePag["范式 B · core:pag (直连 PagKit)"]
    end

    androidApp --> shared
    androidApp --> coreDelegateKits
    androidApp --> corePag
    androidApp --> androidAar

    iosApp --> shared
    iosApp --> iosSpm

    shared --> featureApi
    shared --> featureImpl
    shared -.->|"仅 Dev/Debug (ProdRelease 自动物理裁剪)"| featureDebug
    shared --> CoreLayer

    featureApi --> coreNav
    featureApi --> coreModel

    featureImpl --> featureApi
    featureImpl --> CoreLayer

    coreData --> coreModel

    featureApi -.->|"❌ 禁止依赖 impl"| featureImpl
    featureImpl -.->|"❌ 禁止跨 Feature 依赖他模块 impl"| otherFeatureImpl
    CoreLayer -.->|"❌ 禁止反向依赖上层"| FeatureLayer
```

要点核对：
- `:features:*:api` 通过 `KmpFeatureApiConventionPlugin` 自动依赖 `:core:navigation` 与 `:core:model`（`NavKey` 契约与领域模型）；
- `:core:network` 与 `:core:database` 均依赖 `:core:model`；
- `:features:debug:{api,impl}` 在 `ProdRelease` 构建或 `-PenableDebugPanel=false` 时通过 `DebugPanelBridge` 自动物理裁剪，不打入正式包；
- 原生 SDK 制品（AAR / SPM）仅允许被宿主层消费，`shared` / `features:*` / 非 `pag` 的 `core:*` 严禁直接导入。

---

## 2. 十大 Kit 双范式接入架构

工程按底层依赖性质将 10 大 Kit 分为两种接入范式：
- **范式 A（9 大纯原生 Kit）**：`log`、`crashreport`、`analytics`、`abtesting`、`mmp`、`ads`、`pay`、`push`、`video`；
- **范式 B（1 个 KMP 原生直连 Kit）**：`pag`（直接依赖 `io.github.e-hai:pagkit`）。

```mermaid
flowchart LR
    subgraph PatternA["范式 A · 1:1 原生委托透传 (9 大纯 commonMain Kit)"]
        bizA["features:* / shared"] --> coreFacade["Core* 门面 (如 CoreAnalytics)"]
        coreFacade --> delegateIf["*Delegate 契约接口"]

        defaultDel["Default*Delegate (NoOp 兜底)"] -.->|"实现"| delegateIf
        fakeDel["Fake*Delegate (commonTest 替身)"] -.->|"实现"| delegateIf
        andDel["Android*Delegate (androidApp)"] -.->|"实现"| delegateIf
        iosDel["Ios*Delegate (iosApp)"] -.->|"实现"| delegateIf

        andBoot["androidApp NativeKitBootstrap"] -->|"Core*.install(...)"| coreFacade
        iosBoot["iosApp NativeKitBootstrap"] -->|"Core*.shared.install(...)"| coreFacade

        andDel --> andSdk["GitHub Packages AAR"]
        iosDel --> iosSdk["Swift 6 SPM"]
    end

    subgraph PatternB["范式 B · KMP 原生库直连 (core:pag)"]
        bizB["features:* / shared"] --> corePagFacade["core:pag (CorePag + PagComponents)"]
        corePagFacade --> pagKit["io.github.e-hai:pagkit"]
        andPagBoot["androidApp NativeKitBootstrap"] -->|"PagKitAndroid.init"| pagKit
        iosPagBoot["iosApp Vendor/LibPag"] -->|"libpag.xcframework"| pagKit
    end
```

说明：
- 虚线 `实现` 箭头从具体实现指向 `*Delegate` 接口；
- 真正的运行期注入由双端宿主 `NativeKitBootstrap` 显式调用 `Core*.install(...)` / `Core*.shared.install(...)` 完成；
- 未注入宿主实现时默认回退至 `Default*Delegate`（NoOp 安全兜底），单测通过注入 `Fake*Delegate` 实现零 Mock 框架契约验证。

---

## 3. 局部生命周期对象与多实例原生视图

针对全局单例 `*Delegate` 无法表达的多实例/页面级资源，工程遵循 [ADR-0010](adr/0010-scoped-native-objects-and-view-host.md) 提供两套标准化扩展机制，避免任何业务 Kit 破坏纯 `commonMain` 红线。

```mermaid
flowchart LR
    subgraph ScopedLogic["纯逻辑局部生命周期对象"]
        scopedFactory["宿主 *Delegate 提供 ScopedNativeFactory"] -->|"create(config)"| scopedOwner["ViewModel (addCloseable) / Compose (rememberScopedNativeHandle)"]
        scopedOwner -->|"onCleared / onDispose"| scopedHandle["ScopedNativeHandle (AutoCloseable 幂等释放)"]
    end

    subgraph ScopedView["多实例原生 UI 视图宿主"]
        hostReg["双端 NativeKitBootstrap 启动注册"] -->|"register / registerView"| registry["core:ui NativeViewRegistry"]
        sharedUi["业务 commonMain UI"] -->|"NativeViewRequest(viewType, instanceKey)"| viewHost["core:ui NativeViewHost"]
        viewHost --> registry
        viewHost -->|"androidMain"| androidView["AndroidView (onUpdate / onRelease)"]
        viewHost -->|"iosMain"| uiKitView["UIKitView (onUpdate / onRelease)"]
    end
```

---

## 4. 三阶段冷启动、KMP 装配与延迟合规激活时序

双端启动流程统一分为 **Stage 1（宿主冷启动必需层）**、**Stage 2（纯 KMP 容器装配）** 与 **Stage 3（延迟合规激活）**。其中 `CoreLog.doInitAllLog()` 仅在 Stage 1 执行一次，`AppBootstrap.doInitKoin()` 不再重复调用；iOS 端在深链拉起时（`iOSApp.swift`）也会提前触发幂等的 Stage 3 初始化。

```mermaid
sequenceDiagram
    participant OS as "MyApplication / iOSApp"
    participant HostBoot as "NativeKitBootstrap"
    participant CoreKits as "Core* 门面"
    participant AppBoot as "AppBootstrap"
    participant UI as "App() 首帧 / 隐私同意 / iOS 深链"

    Note over OS,CoreKits: Stage 1 · 宿主冷启动必需层
    OS->>HostBoot: initEssentialKits(...)
    HostBoot->>CoreKits: 幂等 install 9 大 *Delegate
    HostBoot->>CoreKits: CoreLog.doInitAllLog() / CorePag / CoreVideo / 非延迟 CoreCrashReport (iOS 另装 IosCrashHook)

    Note over OS,AppBoot: Stage 2 · 纯 KMP 容器装配
    OS->>AppBoot: doInitKoin(appConfig) & registerDeferredKitInitializer(...)
    AppBoot->>AppBoot: 装配 Room / DataStore / Ktor / Features (不重复调用 CoreLog.doInitAllLog)

    Note over OS,CoreKits: Stage 3 · 延迟合规激活（双触发入口，幂等）
    alt 首帧完成或隐私同意回调
        UI->>AppBoot: doInitDeferredKits()
    else iOS 深链 / Universal Link 拉起
        OS->>AppBoot: doInitDeferredKits() (随后转发 URL / UserActivity 至 IosMmpBridge)
    end
    AppBoot->>HostBoot: initDeferredKits() (Android synchronized / iOS NSLock)
    HostBoot->>CoreKits: CoreAnalytics / CoreAbTesting / CoreMmp / CoreAds / CorePay / CorePush.doInit()
```

合规说明：若产品需严格保证用户在隐私弹窗确认前不触发任何三方归因/统计 SDK，需在 `App()` 传入 `autoInitDeferredKits = false` 并在用户同意后再调用 `AppBootstrap.doInitDeferredKits()`，同时评估 iOS `iOSApp.swift` 深链回调路径（`.onOpenURL` / `.onContinueUserActivity`）上的提前激活行为，详情见 [SOP 0005](sop/0005-third-party-sdks-and-privacy-compliance.md)。
