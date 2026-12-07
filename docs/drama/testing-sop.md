# 短剧竖滑模块（`features:drama` / `core:video`）回归测试 SOP

- **适用范围**：`app/drama` 分支（及后续短剧特性合入验证），覆盖 `:core:video`、`:features:drama:api`、`:features:drama:impl`、`:core:ui` 短剧 Token 及 Android/iOS 原生视频桥接。
- **使用原则**：所有回归结论必须指向**可复核证据**（截图文件、实测日志原文、视图树坐标换算、进程与内存采样数值），不接受“看起来正常”“大致可用”等主观表述。**凡本文标注为“未验证”的方法，不得作为确定性通过依据。**

---

## 一、执行顺序与单双端分工

每次迭代回归按以下固定顺序执行，禁止跳过前置单测直接手动点屏，也禁止只改一端只验一端：

1. **Step 1 — 静态门禁与 KMP 逻辑单测（双端共享逻辑前置拦截）**
   - 先运行 `./kmp check --fast`，再跑 `:core:video` 与 `:features:drama:impl` 单元测试。
2. **Step 2 — 构建与双端装包（确保测的是当前代码产物）**
   - 重新编译并安装 `devDebug`（Android）与 `iosApp-Dev`（iOS），禁止直接复测旧安装包。
3. **Step 3 — 冷启动与基础页面烟雾检查（双端）**
   - 确认 App 冷启动不闪退（iOS 重点确认无 `MissingResourceException`）、3 Tab 切换、剧场网格与详情页跳转正常。
4. **Step 4 — 按改动类型执行必测项（对照第三节）**
   - 先验功能交互与防误触，后验长链路切换（10 连滑 / 内存曲线）与异常日志。
5. **Step 5 — 证据归档与判定线核对（对照第四、五节）**
   - 全部数值与基线锚点（第六节）核对无误后方可给出通过结论。

### 单端 vs 双端验证边界

| 改动内容 | 必须双端实测 | 单端可补充 / 兜底方式 |
| :--- | :--- | :--- |
| 布局、安全区、可点热区、跨端 Compose UI (`features:drama` / `core:ui`) | **是（Android + iOS 均需视图树/热区与截图复核）** | 无，双端系统安全区与像素密度渲染存在差异 |
| 播放器桥接、生命周期、后台/切 Tab 启停 (`AndroidDramaFeedViewBridge` / `IosDramaFeedViewBridge`) | **是（Android + iOS 均需实测日志与 10 连滑）** | Android 端需额外跑 `0→10→20` 内存曲线 |
| `DramaFeedViewModel` 纯状态机逻辑（如节流、计算公式、状态流转） | **视影响面**：若涉及手势/断点/切集联动仍须**双端走通闭环**；纯内部状态分支修复 | 优先在 `commonTest` 补齐 `Fake*` 用例并实跑 `testAndroidHostTest` + `iosSimulatorArm64Test` |
| iOS 打包脚本、Resource 拷贝、`project.yml` / Swift 侧改动 | **iOS 必测实机启动与核心播放链路** | Android 走 `./kmp check --fast` + 烟雾确认未受波及 |
| Android 端热区密度专项（小屏 `360×640` / `1.3x` 字体缩放） | **Android 专项实测**（已建立三档对比锚点） | iOS 保持 `iPhone 17e (390×844 pt)` 主基准回归；iOS SE 小屏动态字体回归**未验证** |

> **环境覆盖说明（未验证项标明）**：当前所有基线数值均采集自 **Android `Pixel_9` 模拟器** 与 **iOS `iPhone 17e` 模拟器**的 Dev 变体包；真实物理真机与 `ProdRelease` 包真机人工回归目前**未验证**（Prod 包仅通过 `./kmp check --full` 的 Lint 与 R8 编译校验，且不含 Debug 悬浮球）。

---

## 二、前置准备

### 2.1 环境变量与代理坑规避（必做）

本机 Shell 若存在 `http_proxy` / `https_proxy` / `HTTP_PROXY` / `HTTPS_PROXY` / `all_proxy` / `ALL_PROXY`，会劫持本地 `127.0.0.1` 环回请求（如 Config Studio Python 单测）或干扰模拟器拉取外网 MP4 样片。启动模拟器或跑本地环回测试时，**一律加 `env -u` 清空代理**：

```bash
env -u http_proxy -u https_proxy -u HTTP_PROXY -u HTTPS_PROXY -u all_proxy -u ALL_PROXY \
  "${ANDROID_HOME:-$HOME/Library/Android/sdk}/emulator/emulator" \
  -avd Pixel_9 -gpu host -memory 4096 -no-snapshot -crash-report-mode never -no-metrics -no-audio -no-boot-anim
```

检查工作区干净（确保外部 IDE/脚本未往 `gradle.properties` 等基线文件写入临时参数）：

```bash
git status --short
```

### 2.2 静态检查与单元测试命令

```bash
# 1. 快速静态门禁（ShellCheck / Python & JS 检查 / verifyArchitecture / Spotless / Detekt / SwiftLint）
# 注意：test_config_studio.py 会请求 http://127.0.0.1，必须清代理执行，否则代理会返回 HTTP 400 误失败
env -u http_proxy -u https_proxy -u HTTP_PROXY -u HTTPS_PROXY -u all_proxy -u ALL_PROXY \
  ./kmp check --fast

# 2. 短剧与视频模块双端宿主单测（改逻辑/断点/切集时必跑）
env -u http_proxy -u https_proxy -u HTTP_PROXY -u HTTPS_PROXY -u all_proxy -u ALL_PROXY \
  ./gradlew :core:video:testAndroidHostTest :features:drama:impl:testAndroidHostTest
./gradlew :core:video:iosSimulatorArm64Test :features:drama:impl:iosSimulatorArm64Test

# 3. 涉及跨模块发布、R8、iOS 打包配置时追加全量门禁
env -u http_proxy -u https_proxy -u HTTP_PROXY -u HTTPS_PROXY -u all_proxy -u ALL_PROXY \
  ./kmp check --full
```

### 2.3 Android 构建、安装与日志/视图树抓取（Dev 包 `xxx.yyy.zzz.dev`）

1. **构建并安装**：
   ```bash
   ./gradlew :androidApp:installDevDebug
   adb devices   # 确认目标设备（如 emulator-5554）为 device 状态
   ```
   > 若怀疑模拟器仍运行旧包，对比本地 `androidApp/build/outputs/apk/dev/debug/androidApp-dev-debug.apk` 的 `md5` 后重装。

2. **清状态冷启动与清空旧日志**：
   ```bash
   adb -s emulator-5554 shell am force-stop xxx.yyy.zzz.dev
   adb -s emulator-5554 shell pm clear xxx.yyy.zzz.dev >/dev/null
   adb -s emulator-5554 logcat -c
   adb -s emulator-5554 shell am start -W -n xxx.yyy.zzz.dev/xxx.yyy.zzz.android.MainActivity
   ```
   > 需要测试**“热态历史已看角标 / 上次看到提示条”**时，**严禁在重启前执行 `pm clear`**，应仅执行 `am force-stop xxx.yyy.zzz.dev` 后再 `am start`。

3. **抓取视图树与截图**：
   ```bash
   # 视频动态渲染期间 uiautomator dump 偶发返回 0 字节，需检查文件大小 > 100 字节并重试
   adb -s emulator-5554 shell uiautomator dump --compressed /sdcard/ui.xml
   adb -s emulator-5554 shell cat /sdcard/ui.xml > /tmp/android_ui.xml
   adb -s emulator-5554 exec-out screencap -p > /tmp/android_screen.png
   ```

4. **抓取日志与内存/崩溃**：
   ```bash
   adb -s emulator-5554 logcat -d | grep -E "LOG_KIT-Video|AndroidFeed|DramaFeed"
   adb -s emulator-5554 logcat -d | grep -E "FATAL EXCEPTION|OutOfMemoryError" || echo "NONE"

   PID=$(adb -s emulator-5554 shell pidof xxx.yyy.zzz.dev | tr -d '\r')
   adb -s emulator-5554 shell dumpsys meminfo xxx.yyy.zzz.dev
   adb -s emulator-5554 shell "grep -E 'VmRSS|VmSize|Threads' /proc/$PID/status"
   ```

### 2.4 iOS 构建、安装与日志抓取（Dev 包 `xxx.yyy.zzz.dev`）

1. **若改过 `iosApp/project.yml` 或新增 Swift 文件，先重生成工程**：
   ```bash
   (cd iosApp && xcodegen generate --spec project.yml)
   ```
   确认 `iosApp/project.yml` 的 `postBuildScripts` 保留 `Copy Compose Resources`（执行 `scripts/hooks/copy_ios_compose_resources.sh`），保证静态框架模式下 `.app/compose-resources` 不缺失。

2. **构建并安装至模拟器（以 `iPhone 17e` 为例）**：
   ```bash
   SIM_UDID=$(xcrun simctl list devices available iPhone | sed -n 's/.*(\([0-9A-F-]\{36\}\)).*/\1/p' | head -n 1)
   xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp-Dev -destination "id=${SIM_UDID}" -derivedDataPath /tmp/iosDerived build
   xcrun simctl install "$SIM_UDID" /tmp/iosDerived/Build/Products/Debug-iphonesimulator/iosApp.app
   ```

3. **带控制台启动验证资源与首屏**：
   ```bash
   xcrun simctl terminate "$SIM_UDID" xxx.yyy.zzz.dev 2>/dev/null || true
   xcrun simctl launch --console-pty "$SIM_UDID" xxx.yyy.zzz.dev
   ```
   启动后首屏必须正常渲染，控制台不得出现 `org.jetbrains.compose.resources.MissingResourceException`。

4. **日志、截图、内存与崩溃抓取**：
   ```bash
   # 截图
   xcrun simctl io "$SIM_UDID" screenshot /tmp/ios_screen.png

   # 读取应用沙盒内的 LogKit CSV 日志
   APP_DATA=$(xcrun simctl get_app_container "$SIM_UDID" xxx.yyy.zzz.dev data)
   grep -E "IosFeed|DramaFeed" "$APP_DATA/Documents/logger/logs_0.csv"

   # 进程内存采集（PID 与 Dirty Footprint）
   IOS_PID=$(pgrep -x iosApp)
   ps -o pid,rss,vsz -p "$IOS_PID"
   footprint -p "$IOS_PID"   # 若环境权限限制需 sudo 或 Xcode Debug Memory Graph；本机实测可直接输出

   # 检查近 5 分钟系统崩溃报告
   find ~/Library/Logs/DiagnosticReports -mmin -5 -name "*iosApp*"
   ```

5. **iOS 视图树与交互自动化现状说明**：
   - `iosApp/Tests/iOSAppTests.swift` 仅为单元测试，仓库内**未内置**独立的 UI Test（`XCUITest`）Target。
   - 如需在 iOS 上批量遍历 `XCUIElement` 坐标（`frame`）或自动连续滑动，需使用外置临时只读 `XCUITest` Harness，**测完必须删除临时目录，严禁将其留在仓库源码中**。纯通过 macOS 外部工具无需代码注入直接导出 Simulator Compose 内部控件树的方法**未验证**。

---

## 三、改动类型 → 必测项对照表

执行回归时，先识别本次改动落入下面哪一类（可多选），逐条执行对应实测项：

| 改动类型 | 必测项清单（逐条执行） | 必测端 |
| :--- | :--- | :--- |
| **A. 布局 / 安全区 / 可点热区**<br/>（边距、`WindowInsets`、底栏高度、微进度条高度、弹层结构） | 1. 导出全屏视图树（Android `uiautomator dump` / iOS `XCUIElement` `frame`），换算全部可交互控件宽高为 `dp`/`pt`。<br/>2. 实测推荐流上下间隙：`选集/连播` 热区下沿 ↔ `微进度条` 热区上沿、`微进度条` 下沿 ↔ `底栏 Tab` 热区上沿；详情页核对 `微进度条` 下沿 ↔ 屏底安全区留白。<br/>3. 在 `选集` 下缘与 `连播` 下缘各自连续点击 **10 次**（Android 坐标参考 `(213, 1953)px` / `(491, 1953)px`，iOS 控件 `dy=0.92`），核查 10/10 正常响应且进度条零误触跳转、进度条裁剪区域截图像素 diff = `0`。<br/>4. Android 切换至小屏 `360.0×640.0 dp`（`1.0x` 与 `1.3x` 字体缩放）与大屏 `411.4×923.4 dp` 对比截图与视图树，确认无重叠、无裁切越界。 | **双端**<br/>（第 4 条仅 Android 专项） |
| **B. 播放器生命周期 / Pager 切集 / 原生桥接**<br/>（`DramaFeedPlayer`、`Android*Bridge`、`Ios*Bridge`、Tab 切换启停） | 1. 进入剧场 → 点开第 1 集详情页（测试前先在 UI 上点一下 `连播 开` 改为 `连播 关`，防止短样片自动跳集），按固定 10 滑序列 **`1→2→3→4→5→4→3→2→1→2→3`** 连续滑动。<br/>2. 对上述全部 **11 个检查点**逐点校验 UI 四要素（`第 N/5 集`、剧名、简介、`EP N`）同步一致，并留存 EP 1/2/3 截图目检。<br/>3. 检查 `AndroidFeed`/`IosFeed` 生命周期日志，确认每次切走均有 `destroyed (reason=deactivate)`，且 `activated`/`destroyed` 成对、最终停在当前集时 `active=1`（离开播放页 `active=0`）。<br/>4. 对比 10 滑前后 `PID`（不重启）及 Crash/OOM 为 `0`；在 Android 上额外执行 **`0 → 10 → 20` 滑静止内存曲线采样**（每点暂停后静置 `3.0s` 单次采集 `dumpsys meminfo` + `VmRSS` + `Threads`）。<br/>5. 执行切 Tab（推荐 → 剧场 → 我的 → 推荐）及退出详情页返回剧场操作，确认原页视频暂停/销毁释放声音，切回推荐从断点续播而非从 `0` 起播。 | **双端**<br/>（20 滑三点 PSS 曲线当前仅 Android 必跑，iOS 用 10 滑前后 `footprint` 验证） |
| **C. 断点记忆 / 进度条交互 / 续播逻辑**<br/>（`DramaFeedMicroProgressBar`、`DramaFeedViewModel`、3s 契约、`VodProgressStore`） | 1. 跑通 `DramaFeedViewModelTest` 与 `DramaFeedPlayerRegistryTest` 相关用例（覆盖 3s 护栏、`touchSlop` 过滤、拖拽预览与松手单次提交）。<br/>2. **轻点防误触实测**：在微进度条 `70%` 处纯点击抬起（不拖动），验证 `scrubStart`/`seekTo`/`saveProgress` 日志为 `0` 次、进度条与视频画面像素 diff 为 `0`、杀进程重开无新断点。<br/>3. **<= 3 秒护栏实测**：先有有效断点（或初始态），拖至 `~1s` 松手，核查 `DramaFeed saveProgress skipped ... <= 3000ms`，重启后既有断点未被抹除且不弹误导提示。<br/>4. **> 3 秒拖拽与重启续播提示实测**：拖至 `5s` 处松手，核查松手瞬间打印 `scrubStart` → `seekTo` → `saveProgress (... source=scrubEnd)`；`am force-stop`/杀进程重启重进该集，验证顶部出现 `"上次看到 00:05"`，点击确认后日志记录 `DramaFeed resumePrompt confirmed ... seekTo=5...ms`。<br/>5. **热态选集已看角标实测**：带 `> 3s` 持久化进度打开选集面板，验证非当前集显示 `已看`，当前集（同时有进度时）`已看` 与 `播放中` 同格共存且零重叠。 | **双端** |
| **D. 视觉 Token / 样式 / 动效**<br/>（`DramaDesignTokens`、胶囊配色、描边、投影、动效时长） | 1. 检查全模块样式均引用 `DramaColors` / `DramaSpacing` / `DramaShapes` / `DramaStrokes` / `DramaTypeTokens` / `DramaMotion`，无私自写死的亮绿/粉红颜色或非 `4dp` 栅格间距。<br/>2. 在推荐流、详情页、选集半屏抽屉、倍速浮窗、评论/分享弹窗、剧场网格各截双端全屏图，目检文字 `TextShadow` 在亮/暗画面帧均清晰可读、`1.dp` 细描边边界清楚。<br/>3. 核查品牌强调色克制约束：`#E84D6F` 仅出现在「连播 开」、当前选集格描边、完播「重播本集」主 CTA 与已点赞心形；`已缓存`/`流式缓冲` 改为暗灰玻璃底 + `5.dp` 状态圆点（`#63D49E` / `#A0A8BA`）。<br/>4. 样本复核样式调整后布局与触控不退化：全部可点控件保持 `>= 48.0 dp/pt`，选集/评论/分享抽屉头部间距 `16.dp`、卡/格间距 `8.dp`。 | **双端** |

---

## 四、证据规范（验收交付标准）

所有临时截图和导出日志放入临时或沙盒目录（如 `scratch/` 或 `/tmp/`），**禁止将测试截图或抓包日志提交进 Git 仓库源码目录**。

### 4.1 截图命名规范

统一使用 `<commitShortSha或issueId>_<platform>_<scene>_<state>.png`：

- 示例（多集详情切换）：`cc8f99b_android_detail_ep1.png`、`cc8f99b_android_detail_ep2.png`、`cc8f99b_android_detail_ep3.png`、`cc8f99b_ios_detail_ep1.png`
- 示例（状态对比 / 弹层）：`d05_android_feed_scrub_tap70.png`、`phaseb_ios_picker_watched.png`
- 提交交付前必须亲自打开/查看每张截图，确认画面渲染、文案、角标、状态与文字描述 100% 吻合。

### 4.2 日志必抓关键字清单

| 检查主题 | 必抓精确关键字（直接用于 `grep`） | 验证关注点 |
| :--- | :--- | :--- |
| **Android 播放器实例生命周期** | `AndroidFeed activated:`、`AndroidFeed destroyed:`、`AndroidFeed speed applied:`、`AndroidFeed completed:`、`AndroidFeed resumed seekTo=` | `reason=deactivate\|detach` 与 `active=` 计数变化 |
| **iOS 播放器实例生命周期** | `IosFeed activated:`、`IosFeed destroyed:`、`IosFeed speed applied:`、`IosFeed completed:` | `reason=deactivate\|release` 与 `active=` 计数变化 |
| **跨端业务与断点状态机** | `DramaFeed init`、`DramaFeed settled`、`DramaFeed scrubStart`、`DramaFeed seekTo=`、`DramaFeed saveProgress ep=`、`DramaFeed saveProgress skipped`、`DramaFeed resumePrompt confirmed`、`DramaFeed autoPlayNext advancing` | `source=scrubEnd\|tick\|snapshot`、`<= 3000ms` 过滤、`activeIndex` |
| **稳定性与资源异常扫描** | `FATAL EXCEPTION`、`OutOfMemoryError`、`MissingResourceException` | 全流程必须为 0 命中 |

### 4.3 数值表格必填字段

1. **布局/热区回归表**：`元素名 | 所属场景 | 视觉尺寸 (dp/pt) | 可点热区 (dp/pt) | 相邻元素实测间距 | 测试设备与字号倍率`
2. **10 连滑一致性校验表**：`Step 序号与滑动方向 (UP/DOWN) | 期望集数 | 集数指示器 | 剧名 | 简介文本命中 | EP 角标 | ALL_4_MATCH`
3. **内存曲线与生命周期表**：`采样点 (0/10/20 滑与当前集) | PID | TOTAL PSS | TOTAL RSS | Native Heap (PSS) | Dalvik Heap (PSS) | VmRSS | Threads | iOS Footprint (Dirty) | activated 累计 | destroyed 累计 | 末尾 active | Crash/OOM 数`

---

## 五、通过 / 不通过判定线（全数字阈值）

| 验收维度 | 通过判定线（Hard Pass Criteria） | 不通过判定线（必须打回/如实上报） |
| :--- | :--- | :--- |
| **静态与单测门禁** | `./kmp check --fast` 退出码 = `0`；目标模块单测通过率 = **`100%`**（`0` failed，`0` skipped） | 任何 lint/格式/架构红线报错，或任意单测失败/放宽断言跳过 |
| **最小可点热区** | Android 全部可交互节点 `>= 48.0 × 48.0 dp`（当前已冻结基线均为 `>= 48.0 dp`）；iOS `>= 44.0 × 44.0 pt`（当前已冻结基线均为 `>= 48.0 pt`） | 任一按钮、关闭、选项行或 Tab 热区 `< 48.0 dp`（Android）/ `< 44.0 pt`（iOS），或与基线相比出现重叠/出界 |
| **微进度条间距与防误触** | `选集/连播 ↔ 微进度条` = **`9.9 ~ 10.0 dp`**（Android）/ **`10.0 pt`**（iOS）；`微进度条 ↔ 底栏 Tab` = **`8.0 dp/pt`**；下缘 10 连击误触 = **`0` 次**且像素 diff = **`0`**；`70%` 处 `< touchSlop` 轻点误触 = **`0` 次**且像素 diff = **`0`** | 上间距 `< 9.9 dp` 或下间距 `< 8.0 dp`；连点或轻点触发 `>= 1` 次 `scrubStart`/`seekTo`/`saveProgress` 或像素 diff `> 0` |
| **详情页底安全区留白** | Android 微进度条下底边距屏底 **`40.0 dp`**；iOS 距屏底 **`42.0 pt`** | 侵入系统手势条安全区（留白 `< 34.0 pt` / `< 24.0 dp`）或与手势返回冲突 |
| **3 秒断点与续播契约** | `positionMs <= 3000 ms` 时写入次数 = **`0`**（打印 `saveProgress skipped`）；拖拽 `> 3000 ms` 松手时 `source=scrubEnd` 写入 **`= 1`** 次；重启后顶部条与实测断点误差 `<= 1000 ms` | `<= 3000 ms` 误写或覆盖原有有效断点；拖拽途中高频刷盘；重启不弹提示或确认后不 `seekTo` |
| **10 连滑 UI 四要素与进程稳定性** | `11/11` 检查点 `ALL_4_MATCH` = **`11/11`（100%）**；双端 `PID` 重启次数 = **`0`**；`FATAL EXCEPTION` / `OutOfMemoryError` / `MissingResourceException` / Crash 报告 = **`0` 条** | 任一检查点剧名/简介/角标/指示器不同步；发生任何进程重启或崩溃 |
| **播放器生命周期释放** | 在屏停留时 `activated - destroyed = 1` 且 `active = 1`；离场/切走时触发 `destroyed (reason=deactivate\|detach\|release)`，空载时 `active = 0` | 只暂停未销毁（`destroyed` 未触发）、`active` 随滑动次数单调递增（`> 2`） |
| **内存变化曲线（0→10→20 滑）** | iOS 10 滑前后 `Footprint (Dirty)` 增长 `<= 1 MB`（基准 `0 MB`）；Android **`10→20` 滑 `TOTAL PSS`/`TOTAL RSS` 增量明显小于 `0→10` 滑增量**（判定为“缓存封顶”），且 Threads 无持续单向增长 | Android **`10→20` 滑 `TOTAL PSS` 或 `TOTAL RSS` 增量与 `0→10` 相当甚至更高**（判为“线性增长”，须立即停手并把完整三点曲线与堆拆解如实上报，禁止直接动手猜改或粉饰数据） |

---

## 六、已验收基线数值锚点（回归直接对照）

后续回归**直接与下表基线比对**，禁止在不做说明的情况下重新定义正常标准。完整分项清单另见 [ui-layout-phase-a.md](./ui-layout-phase-a.md) 与 [design-system-phase-b.md](./design-system-phase-b.md)。

### 6.1 布局与可点热区基线锚点

| 元素 / 间隙项 | Android 基线（`Pixel_9` `411.4×923.4 dp`） | iOS 基线（`iPhone 17e` `390.0×844.0 pt`） |
| :--- | :--- | :--- |
| 返回按钮 (`drama_back_button`) | `68.2 × 48.0 dp` | `68.3 × 48.0 pt` |
| 倍速胶囊 (`drama_speed_button`) | `49.5 × 48.0 dp` | `49.3 × 48.0 pt` |
| DBG 悬浮球 (`debug_floating_ball`) | `48.0 × 48.0 dp`（距倍速热区 `16.0 dp`） | `48.0 × 48.0 pt`（距倍速热区 `16.0 pt`） |
| 播放/暂停键 (`drama_play_pause_button`) | `72.0 × 72.0 dp` | `72.0 × 72.0 pt` |
| 右侧追剧/赞/评/分享 (`drama_*_button_*`) | `48.0 × 54.1 dp`（项间 `4.2 dp`；DBG 底↔追剧顶 `296.0 dp`） | `48.0 × 54.0 pt`（项间 `4.0 pt`；DBG 底↔追剧顶 `223.0 pt`） |
| 选集胶囊 (`drama_episode_picker_button`) | `130.7 × 48.0 dp` | `134.7 × 48.0 pt` |
| 连播胶囊 (`drama_autoplay_toggle`) | `64.8 × 48.0 dp`（距选集 `8.0 dp`） | `66.3 × 48.0 pt`（距选集 `8.0 pt`） |
| 微进度条 (`drama_micro_progress_*`) | `411.4 × 48.0 dp` | `390.0 × 48.0 pt` |
| 选集/连播下沿 ↔ 微进度条上沿 | **`9.90 dp`**（`26 px`；小屏 `10.0 dp`） | **`10.00 pt`** |
| 微进度条下沿 ↔ 底栏 Tab 上沿 | **`8.00 dp`**（`21 px`） | **`8.00 pt`** |
| 详情页微进度条下沿 ↔ 屏底安全区 | **`40.0 dp`**（`883.4 / 923.4 dp`） | **`42.0 pt`**（`802.0 / 844.0 pt`） |
| 底部导航 Tab (`tab_feed`/`theater`/`mine`) | `131.8 × 80.0 dp`（Tab 间 `8.0 dp`） | `124.7 × 80.0 pt`（Tab 间 `8.0 pt`） |
| 选集/评论/分享关闭按钮 & 选集单集格 | 关闭 `49.1 × 48.0 dp`；单集 `69.3~69.7 × 64.0 dp` | 关闭 `49.7 × 48.0 pt`；单集 `65.0~65.3 × 64.0 pt` |
| 选集 `已看` 角标（与数字/播放中共存） | `31.6 × 14.1 dp`（距数字 `4.2~7.6 dp`，零重叠） | `31.7 × 12.0 pt`（距数字 `4.0~10.0 pt`，零重叠） |
| 倍速 4 档选项行 | `132.2 × 48.0 dp` × 4 行（容器 `148.2 × 220.6 dp`） | `132.0 × 48.0 pt` × 4 行（容器 `148.0 × 220.0 pt`） |
| Android 小屏极限余量（`360×640 dp @ 1.3x`） | 暂停底↔剧名顶 `11.5 dp`；`1.0x` 底↔追剧顶 `137.0 dp`；DBG 底↔追剧顶 `14.5 dp`（DBG 为 debug-only 可拖动不纳入硬性防碰撞判定）；简介↔点赞 `16.0 dp` | — |

### 6.2 内存与生命周期基线锚点（P0 封版实测定性）

- **iOS（`iPhone 17e` / `PID 820 → 820`，10 连滑 `1→2→3→4→5→4→3→2→1→2→3`，`cc8f99b`）**：
  - `Footprint (Dirty)`：`67 MB → 67 MB`（`0 MB` 增量；`Malloc Small Dirty` 维持 `16 MB`，`App-Specific Tag 7` `12 MB → 13 MB`，`Reclaimable` `29 MB → 59 MB`）
  - `ps RSS`：`460368 KB → 480112 KB`（`+19744 KB`）
  - 状态：**已封顶通过**

- **Android（`emulator-5554` `Pixel_9` / `PID 22031 → 22031`，`0 → 10 → 20 → 30s 静置+Trim → 40` 滑五点复测，暂停后静置 `3.0s` 单次采集，`OOM_FATAL=NONE`）**：
  - **0 滑静止基线（EP 1）**：`TOTAL PSS = 290623 KB`，`TOTAL RSS = 477200 KB`，`Native Heap PSS = 29815 KB`，`Dalvik Heap PSS = 14445 KB`，`VmRSS = 476816 kB`，`Threads = 125`，`activated=2 / destroyed=1 / active=1`
  - **10 滑后（EP 3）**：`TOTAL PSS = 304954 KB`（`+14331 KB`），`TOTAL RSS = 495424 KB`（`+18224 KB`），`Native Heap PSS = 34535 KB`，`Dalvik Heap PSS = 22413 KB`，`VmRSS = 487888 kB`，`Threads = 125`，`activated=12 / destroyed=11 / active=1`
  - **20 滑后（EP 5）**：`TOTAL PSS = 312565 KB`（`+7611 KB`），`TOTAL RSS = 503200 KB`（`+7776 KB`），`Native Heap PSS = 36103 KB`，`Dalvik Heap PSS = 28717 KB`，`VmRSS = 488416 kB`，`Threads = 116`，`activated=22 / destroyed=21 / active=1`
  - **20 滑后静置 `30s` + `am send-trim-memory ... RUNNING_LOW`**：`TOTAL PSS = 299445 KB`（**`-13120 KB`**），`TOTAL RSS = 490128 KB`（`-13072 KB`），`Native Heap PSS = 34711 KB`，**`Dalvik Heap PSS = 15405 KB`（`-13312 KB`，仅距 0 滑基线 `+960 KB`）**，`VmRSS = 489792 kB`，`Threads = 116`
  - **40 滑后（EP 1，再连滑 20 次无 Trim）**：`TOTAL PSS = 311733 KB`（**相比 20 滑 `-832 KB`**），`TOTAL RSS = 502992 KB`（**相比 20 滑 `-208 KB`**），`Native Heap PSS = 36583 KB`（`20→40` 段仅 `+480 KB`），`Dalvik Heap PSS = 26157 KB`（`-2560 KB`），`VmRSS = 490720 kB`，`Threads = 117`，`activated=42 / destroyed=41 / active=1`
  - 定性结论：**「GC 延迟 / 缓存封顶」**（`10→20` 段增长源自 ART 延迟 GC；`Trim` 后 `Dalvik Heap` 立即回落至接近基线，且无 Trim 再滑至 40 次时 `TOTAL PSS`/`RSS` 已封顶持平，通过 P0 封版门禁，不阻塞 P0）。

### 6.3 P0 封版已知边界（留待 P1）

1. **弱网 / 播放异常 `onError` 与重试 UI**：当前 P0 原型聚焦正常流播放与断点续播，弱网断链后的显式错误态与一键重试面板留待 P1 补齐。
2. **`我的 -> 设置` 占位页真实化**：`MineSection.SETTINGS` 当前仍为占位页，后续在 P1 接入自动连播默认开关、移动网络提醒与 `CoreVideo.clearCache()`。
3. **评论 / 分享半屏面板完整业务交互**：当前保留壳层与关窗交互，完整评论流与系统分享桥接在 P1 补齐。

---

## 七、常见踩坑清单（历史实测教训汇总）

1. **坑 1：执行 `pm clear` 冷启动后验收「已看」角标或续播提示条，导致“假失败”**
   - **原因**：`pm clear xxx.yyy.zzz.dev` 会清空本地 `VodProgressStore` 与设置存储，初始状态下没有任何 `> 3000 ms` 历史断点，因此选集面板不会渲染 `episode_picker_watched_*`，进集也不会出现 `"上次看到 ..."`。
   - **正确做法**：先实际拖拽播放至 `5s` 处落库（确认日志 `DramaFeed saveProgress`），再仅用 `am force-stop` / `simctl terminate` 热态重开验收角标与续播条。

2. **坑 2：代理环境变量残留导致单测或拉流误失败**
   - **原因**：终端导出 `http_proxy` / `https_proxy` / `ALL_PROXY` 后，本地环回单测（`127.0.0.1`）或模拟器访问公开 MP4 测试流会走错误代理链路超时失败，误以为代码坏掉。
   - **正确做法**：启动模拟器、运行 `./gradlew` 单元测试与 Python 测试前统一通过 `env -u http_proxy -u https_proxy -u HTTP_PROXY -u HTTPS_PROXY -u all_proxy -u ALL_PROXY` 清空代理变量。

3. **坑 3：纯点击进度条误触发拖拽 Seek 与断点写入（`touchSlop` 缺失）**
   - **原因**：在微进度条 `48.dp` 热区内直接监听水平手势若未基于 `viewConfiguration.touchSlop` 过滤纯点击，轻微手指抬起就会触发 `onStart` → `seekTo` → `saveProgress`。
   - **正确做法**：必测进度条 `70%` 处 `< touchSlop` 轻点抬起，同时核查 `scrubStart`/`seekTo`/`saveProgress` 为 `0` 次与前后像素 diff = `0`。

4. **坑 4：混淆“界面能上下滑”与“滑走后原生播放器实例已释放”**
   - **原因**：详情页 `DramaDetailNavKey` 复用 `DramaFeedScreen` 的 `VerticalPager`，视觉上本来就能切页；但如果宿主 Bridge 在 `isActive = false` 时仅 `pause()` 而不销毁播放器（早期 iOS 即如此），多滑几集后内存里会残留多个 `AVPlayer` 实例。
   - **正确做法**：永远不要“目测能滑就算过”，必须核对 `AndroidFeed destroyed` / `IosFeed destroyed`（`reason=deactivate`）与 `active` 计数，并做 `10` 滑/`20` 滑内存对比。

5. **坑 5：短样片自动连播（`autoPlayNext`）在抓视图树期间抢跑跳集，误以为“页码或剧名错乱”**
   - **原因**：`DramaSampleCatalog` 5 集样片时长仅 `4s ~ 10s`（EP 3 为 `5s`、EP 4 为 `4s`），而 `uiautomator dump` 单次耗时可达 `1 ~ 3s`。若测试时保持 `连播 开`（默认），尤其是从推荐流带着 5~6s 断点切进 EP 1 详情页，样片会在导出 XML 过程中播完触发 `DramaFeed autoPlayNext advancing`，造成下一步滑动看起来像“跳过了一集”。
   - **正确做法**：跑固定手滑序列（如 10 连滑、0/10/20 内存曲线）前，进入详情页第一步先在 UI 点切换成 **`连播 关`**，或在 `sleep < 1s` 内先暂停当前集；同时每一步都严格校验四要素（`第 N/5 集`、剧名、简介、`EP N`）是否同步，防止掩盖真实的数据绑定不同步 Bug。

6. **坑 6：iOS 静态框架漏拷 `composeResources` 导致首屏 `MissingResourceException` 闪退**
   - **原因**：`shared` 配置 `isStatic = true` 时 Compose Resources 不会自动打进 `.app`，依赖 `iosApp/project.yml` 的 `Copy Compose Resources` postBuild 脚本拷贝。如果只用命令行改了 `project.yml` 忘了重跑 `xcodegen generate` 或脚本失效，编译能过但真机/模拟器一进首屏立刻崩溃。
   - **正确做法**：改 `project.yml` 后必跑 `xcodegen generate`，每次改包必须执行 `xcrun simctl launch --console-pty` 真启动并看首屏渲染。

7. **坑 7：动态视频画面下 `uiautomator dump` 偶发空文件，以及 `dumpsys meminfo` 采样口径漂移**
   - **原因**：`ExoPlayer` 高频刷帧时 `uiautomator dump` 偶尔返回 0 字节；另外首次执行 `dumpsys meminfo` 可能促发 ART 整理 Dalvik 堆，若一个采样点有时查一次有时查两次，数值会出现 `5~10 MB` 假波动。
   - **正确做法**：`uiautomator dump` 必须检查导出文件 `> 100` 字节并重试最多 5 次（或先暂停播放）；内存曲线采样必须固定在**暂停后静置 `3.0s`，每个采样点只跑一次 `dumpsys meminfo`**。

8. **坑 8：用未更新的新旧包混测 / `gradle.properties` 被外部工具污染**
   - **原因**：测试旧 APK 或忘记重新安装会产生假通过/假复现；此外部分 Android IDE/工具会自动往 `gradle.properties` 末尾追加环境参数，干扰仓库基线纯净与构建行为。
   - **正确做法**：装包前确认最新构建；提交前用 `git status --short` 核对无 `gradle.properties` 等无关工作区脏改动。
