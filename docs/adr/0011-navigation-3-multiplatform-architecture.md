# [ADR-0011] 采用 JetBrains Compose Multiplatform Navigation 3 跨端导航架构

## 状态

Accepted

---

## 背景

此前工程在 [`:core:navigation`](../../core/navigation/build.gradle.kts) 中维护了一套纯内存自研的双层栈原型（`NavigationState` + `Navigator` + `expect/actual BackHandler`），配合 [`AppNavGraph.kt`](../../shared/src/commonMain/kotlin/xxx/yyy/zzz/shared/navigation/AppNavGraph.kt) 的集中式 `when (currentKey)` 分发渲染页面。随着业务拓展，该原型暴露出四类结构性短板：

1. **ViewModel 生命周期未绑定栈帧**：`koinViewModel()` 直接绑定到根作用域，二级页面出栈后不会自动触发 `onCleared()`，也难以隔离带参多实例页面；
2. **返回栈 UI 状态丢失**：`when` 分支切换直接卸载不可见页面且缺少 `SaveableStateHolder`，返回上一页时滚动条与局部状态重置；
3. **无跨进程/配置变更恢复**：导航栈仅以 `remember` 驻留内存，Android 进程重建后状态丢失；
4. **返回键与转场分散**：系统返回键依赖各业务页面手写 `BackHandler`，缺少统一接管与默认页面转场动画。

与此同时，Google 官方 `android/nowinandroid`（`main` 分支）已从 Navigation 2 全面演进至 **Jetpack Navigation 3**，且 JetBrains 已发布稳定版多平台制品（`navigation3-ui` `1.2.0`、`navigation3-runtime` `1.2.0`、`lifecycle-viewmodel-navigation3` `2.11.0`，配合 Kotlin `2.4.21` 与 Compose Multiplatform `1.11.1`），其 `NavigationState` + `Navigator` 双层栈设计模式与本工程原有上层抽象高度一致。

## 备选方案

1. **继续扩展自研 `:core:navigation`**：手工补齐全局 `BackHandler`、`SaveableStateHolder`、自定义 `ViewModelStoreOwner` 映射与序列化保存。优点是零新增依赖，但长期维护页面生命周期、预测性返回（Predictive Back）和转场过渡成本高，且重复造轮子。
2. **引入 JetBrains 官方 Navigation 2（Compose Navigation）**：跨端可用，但底层基于黑盒字符串/URI 路由图与内部 `NavController`，与当前双层栈状态驱动模型及多 Tab 子栈隔离不契合。
3. **采用 JetBrains Compose Multiplatform Navigation 3（`navigation3-runtime` + `navigation3-ui` + `lifecycle-viewmodel-navigation3`）**：保留现有 `NavigationState` + `Navigator` 上层接口，仅将底层栈容器、装饰器与渲染器替换为官方 Navigation 3 原语。

## 决策

全工程将 [`:core:navigation`](../../core/navigation/build.gradle.kts) 升级为 **100% 纯 `commonMain` 的 JetBrains Navigation 3 底座**（依赖版本锁定见 [`libs.versions.toml`](../../gradle/libs.versions.toml)）：

1. **版本对齐**：`kotlin = "2.4.21"`、`composeMultiplatform = "1.11.1"`、`androidxLifecycle = "2.11.0"`、`jetbrainsNavigation3 = "1.2.0"`、`androidxSavedState = "1.5.0"`（`navigation3-ui:1.2.0` 的 iOS KLIB 由 Kotlin `2.4.20` 编译 / ABI `2.4.0`，与 Kotlin `2.4.21` 及 CMP `1.11.1` 完全兼容且零依赖版本分裂）。
2. **路由键契约延续**：[`NavKey`](../../core/navigation/src/commonMain/kotlin/xxx/yyy/zzz/core/navigation/NavKey.kt) 保持显式接口定义并继承 `androidx.navigation3.runtime.NavKey`，所有目的地必须标注 `@Serializable`（同时延续 R8/ProGuard 与 `./kmp init` 契约）。
3. **KMP 多态序列化保存**：iOS/Kotlin Native 不支持反射发现 `@Serializable` 子类，因此 [`AppNavGraph.kt`](../../shared/src/commonMain/kotlin/xxx/yyy/zzz/shared/navigation/AppNavGraph.kt) 集中声明 `appSavedStateConfiguration`（含 `// [FEATURE_NAV_SERIALIZERS_START/END]` 锚点），通过 `rememberNavigationState` 驱动 `NavBackStackSerializer(PolymorphicSerializer(NavKey::class))` 完成跨端持久化恢复。
4. **官方双 Decorator**：`NavigationState.toEntries` 统一挂载 `rememberSaveableStateHolderNavEntryDecorator()` 与 `rememberViewModelStoreNavEntryDecorator()`，实现出栈自动清理 `ViewModel` 与返回保留 UI 状态。
5. **模块化 `*Entry.kt` + `NavDisplay`**：各 `:features:*:impl` 暴露 `EntryProviderScope<NavKey>.<feature>Entry(...)` 扩展函数；`AppNavGraph` 通过 `NavDisplay(..., onBack = { navigator.goBack() })` 统一呈现并接管双端返回事件，移除旧 `expect/actual BackHandler` 与业务页手工拦截代码。
6. **Release 物理裁剪隔离**：[`DebugPanelBridge`](../../shared/src/debugEnabled/kotlin/xxx/yyy/zzz/shared/debug/DebugPanelBridge.kt) 在 `debugEnabled` / `debugDisabled` 分支分别提供 `registerDebugNavKey()` 与 `registerDebugEntry()`，保障 `-PenableDebugPanel=false` 或移除 `:features:debug` 后零代码残留。
7. **脚手架同步**：[`create_feature.sh`](../../scripts/internal/create_feature.sh) 与 [`remove_feature.sh`](../../scripts/internal/remove_feature.sh) 自动生成/清理 `*Entry.kt` 及 `AppNavGraph.kt` 里的 import、serializer 与 entry 锚点。

## 理由

- 上层 `NavigationState` 与 `Navigator` 的双层栈语义（一级 Tab 历史栈 + 独立二级子栈）几乎 1:1 保持不变，业务调用心智与迁移成本极低；
- 一次解决页面级 `ViewModel` 泄露、`SaveableStateHolder` 状态保持、进程恢复与返回手势统一拦截四大核心缺口；
- 模块化 `*Entry.kt` 使路由实现内聚在各自 `:features:*:impl` 内部，`shared` 仅保留轻量装配职责。

## 影响

### 正面影响

- 二级页面出栈后 `ViewModel.onCleared()` 精确触发，彻底杜绝页面级内存/协程泄漏；
- 页面回退自动保留 `rememberSaveable` 与滚动列表状态，且 Android 进程重建可恢复完整导航栈；
- `:core:navigation` 消除 `androidMain`/`iosMain` 平台目录与手写 `BackHandler`，收敛为纯 `commonMain` 基础库。

### 负面影响

- KMP 非 JVM 平台要求每个新增 `NavKey` 子类必须在 `appSavedStateConfiguration` 的 `polymorphic(NavKey::class)` 中显式注册（通过 `./kmp feature add` 自动注入并在冷启动校验拦截）。

### 中立影响

- Kotlin `2.4.21` 与 Compose Multiplatform `1.11.1`（含显式声明 `compose-runtime`/`foundation`/`material3`/`ui`/`components-resources` 与 `androidx.compose.ui.test.v2.runComposeUiTest` API 迁移）同步完成基线对齐。

---

## 遵循情况

- [`NavigatorTest.kt`](../../core/navigation/src/commonTest/kotlin/xxx/yyy/zzz/core/navigation/NavigatorTest.kt) 校验纯栈规则与 `NavBackStack` 多态序列化往返；
- [`Navigation3UiTest.kt`](../../shared/src/commonTest/kotlin/xxx/yyy/zzz/shared/navigation/Navigation3UiTest.kt) 在 Android Robolectric 与 iOS Simulator 双端验证导航切换、`rememberSaveable` 恢复与出栈 `ViewModel.onCleared()`；
- [`test_scaffold_scripts.py`](../../scripts/tests/test_scaffold_scripts.py) 验证 `./kmp feature add/remove` 正确注入并清除 `*Entry.kt`、serializer 与 entry 锚点。
