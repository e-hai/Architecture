# Kotlin Multiplatform (KMP) 跨平台架构基线

> 对齐 **JetBrains 2026 New Default KMP Structure** 与 **AGP 9.0** 的跨平台工程模板：采用 **Compose Multiplatform + Koin + Room + DataStore + Ktor + Navigation 3**，并以 **「9 大原生委托 + 1 个 KMP 直连」** 标准化接入 10 大基础与商业化 Kit。

---

## 1. 快速开始（Quick Start）

### 项目初始化与配置
通过 Web 配置台或统一 CLI [`kmp`](kmp) 完成包名重命名、应用 ID、环境配置（单一真源 [`config/dev.xcconfig`](config/dev.xcconfig) / [`config/prod.xcconfig`](config/prod.xcconfig) + gitignored `prod.local.xcconfig`）与双端 Firebase 放置：

```bash
./kmp studio         # 统一 3 阶段 Web 配置台：立项 -> Dev 配置 -> 确认解锁 Prod 配置
                     # （macOS 亦可直接双击根目录 ConfigStudio.command 启动）
./kmp init           # 交互式 CLI 立项（亦支持 --package / --name / --features / --yes）
```

> 详细立项步骤、密钥签名与证书管理见 [SOP 0003](docs/sop/0003-project-init-and-dev-environment.md) 与 [SOP 0001](docs/sop/0001-app-signing-and-certificates.md)。

### 业务模块与 Kit 热插拔
```bash
./kmp feature add profile              # 生成 :features:profile:{api,impl} 并自动挂载路由与 DI
./kmp feature add profile --with-data  # 额外生成 Offline-First Repository 样板
./kmp feature remove profile           # 一键移除模块及挂载锚点
./kmp kit list                         # 查看 10 大 Kit 启用状态
./kmp kit remove video                 # 一键裁剪指定 Kit（含双端 Delegate 与调试面板）
```

---

## 2. 常用命令

| 用途 | 命令 | 说明 |
| :--- | :--- | :--- |
| **Android Dev 构建** | `./gradlew :androidApp:assembleDevDebug` | 测试包名与签名 APK |
| **Android Prod 构建** | `./gradlew :androidApp:assembleProdRelease` | 正式签名 + R8 + 自动物理裁剪调试面板 |
| **生成 iOS Xcode 工程** | `cd iosApp && xcodegen generate --spec project.yml` | 本地生成 `iosApp.xcodeproj`（已忽略提交） |
| **iOS Simulator 测试** | `cd iosApp && xcodebuild -project iosApp.xcodeproj -scheme iosApp-Dev -destination 'platform=iOS Simulator,name=iPhone 17 Pro' test` | 运行宿主桥接与 Swift 测试 |
| **全平台单元测试** | `./gradlew allTests` | 运行 `commonTest`、Android 与 iOS Simulator 单测 |
| **秒级静态门禁** | `./kmp check --fast` | ShellCheck + Python/JS 单测 + `verifyArchitecture` + Spotless + Detekt + SwiftLint |
| **分端 / 全量发布门禁** | `./kmp check --android` / `--ios` / `--full` | 分端或全量执行单测、Prod 构建剥离与产物体积红线校验 |
| **格式化 / Git Hook** | `./kmp check --fix` / `./kmp check --install-hooks` | 自动格式化，或开启提交前 `--fast` 拦截 |

---

## 3. 工程结构

### 架构总览

```mermaid
flowchart TD
    Host["平台宿主层 (androidApp / iosApp)"] --> Shared["跨端胶水与导航中枢 (shared)"]
    Host --> Native["原生 SDK (GitHub Packages AAR / Swift 6 SPM)"]
    Shared --> Features["业务特性层 (features:*:api / impl)"]
    Shared -.->|"ProdRelease 自动裁剪"| Debug["调试台 (features:debug)"]
    Shared --> Core["核心层 (6 大基础库 + 9 大委托 Kit + core:pag)"]
    Features --> Core
```

> 完整依赖红线、十大 Kit 双范式、ADR-0010 多实例原生视图与三阶段冷启动时序图见 [docs/architecture.md](docs/architecture.md)。

### 目录树

```text
Architecture/
├── androidApp/        # 第一层：Android 宿主（入口 / 签名 / Android*Delegate + NativeKitBootstrap）
├── iosApp/            # 第一层：iOS Swift 6 宿主（project.yml / Ios*Delegate + NativeKitBootstrap）
├── shared/            # 第二层：纯 KMP 组装中枢（App / AppNavGraph / AppBootstrap / Shared.framework）
├── features/          # 第二层：业务特性群（api: NavKey 契约；impl: Screen / VM / Repository）
├── core/              # 第三层：6 大 KMP 基础库（model/network/database/datastore/navigation/ui）+ 10 大 Kit 门面
├── build-logic/       # Gradle 约定插件与 L5 架构红线校验（ArchitectureVerificationPlugin）
├── config/            # 双端环境配置单一真源（dev.xcconfig / prod.xcconfig）
├── tools/config-studio/ # 本地 Web 可视化配置台
├── docs/              # 架构文档（adr/ 与 sop/）
├── scripts/ & kmp     # 脚手架 CLI、构建 Hook 与自动化测试
└── .githooks/         # Git pre-commit 静态门禁钩子
```

---

## 4. 核心边界与开发约定

1. **`shared` 仅做胶水组装**：禁止在 `shared` 编写具体业务页面与数据仓库，业务代码全部下沉至 `features/*`。
2. **Feature 间面向 `:api` 通信**：跨模块跳转与交互仅允许依赖对方 `:api` 模块的 `NavKey` / 契约，严禁依赖 `:impl`（见 [AGENTS.md](AGENTS.md)）。
3. **原生 SDK 绝对隔离**：9 大纯原生 Kit（`log` / `crashreport` / `analytics` / `abtesting` / `mmp` / `ads` / `pay` / `push` / `video`）在 `core:*` 仅保留纯 `commonMain` `Core*` 门面，原生 API 调用限制在宿主 `*Delegate`；`core:pag` 在 `commonMain` 直连 KMP 版 `PagKit`。
4. **底层单向依赖与依赖准入**：`core:*` 严禁反向依赖上层模块；三方库升级版本直接改 [`gradle/libs.versions.toml`](gradle/libs.versions.toml)，新增库/插件/SPM 包须遵循 [AGENTS.md §9](AGENTS.md) 并在 [`gradle/dependency-allowlist.txt`](gradle/dependency-allowlist.txt) 登记（`verifyArchitecture` 构建期自动校验 12 项红线）。

---

## 5. 文档与单一真源索引

| 主题 | 权威文档 / 文件 | 内容说明 |
| :--- | :--- | :--- |
| **版本基线真源** | [`gradle/libs.versions.toml`](gradle/libs.versions.toml) | AGP、Kotlin、CMP、Ktor/Room/Koin/Navigation 3 与工具链真实版本 |
| **依赖准入白名单** | [`gradle/dependency-allowlist.txt`](gradle/dependency-allowlist.txt) | 已准入的 Gradle 库、插件与 iOS SPM 包清单（`verifyArchitecture` 校验） |
| **架构全景与时序图** | [`docs/architecture.md`](docs/architecture.md) | 三级分层依赖红线、10 大 Kit 双范式、多实例原生视图宿主与三阶段冷启动时序图 |
| **架构与 AI 治理唯一真源** | [`AGENTS.md`](AGENTS.md) | AI 全局工程规则、10 大 Kit 双范式约束、三阶段启动规范、双端互操作边界、测试铁律与依赖治理 |
| **架构决策记录 (Why)** | [`docs/adr/`](docs/adr) | 选型依据（ADR 0000 ~ 0011：分支策略、CMP、离线优先、Koin、Fake 测试、Scoped 原生对象、Nav 3 等） |
| **标准作业程序 (How)** | [`docs/sop/README.md`](docs/sop/README.md) | 全生命周期操作手册（SOP 0001 ~ 0007：签名、质量门禁、立项、模块/Kit 生命周期、隐私合规、CI/CD 与构建优化） |
