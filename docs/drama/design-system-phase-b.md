# 短剧界面阶段 B 设计标尺（Design System Spec）

本文档定义 `:core:ui` 中的 [DramaDesignTokens.kt](file:///Users/a/Develop/project/android/Architecture/core/ui/src/commonMain/kotlin/xxx/yyy/zzz/core/ui/DramaDesignTokens.kt) 具体数值标尺，作为 `features:drama` 与播放器相关状态胶囊/浮层的唯一视觉规范来源。所有数值均精确到 `dp` / `sp` / `Hex + Alpha` / `ms`，不改写阶段 A 已冻结的布局位置、安全区与最小可点热区。

---

## 一、颜色 Token 清单（克制用色规范）

| Token | 颜色值（Hex / Alpha） | 适用场景与克制约束 |
| :--- | :--- | :--- |
| `DramaColors.OverlayGlass` / `OverlayGlassTranslucent` | `#121218` / `0.56f` | 视频画面之上的所有中性胶囊背景（集数、缓存、返回、倍速触发器、选集入口、`EP` 角标、中央播放钮） |
| `DramaColors.PanelSurface` / `PanelSurfaceTranslucent` | `#181820` / `0.94f` | 半屏抽屉、倍速悬浮窗、完播提示卡片容器 |
| `DramaColors.CardSurface` | `#23232E` / `1.00f` | 抽屉内二级卡片、选集默认单集格、次要操作按钮 |
| `DramaColors.CardSurfaceElevated` | `#2D2D3B` / `1.00f` | 中性高亮态（倍速当前选中行、加速态胶囊、分享操作完成态、已看标签底色） |
| `DramaColors.BorderHairline` | `#FFFFFF` / `0.16f` | 全站浮动胶囊、卡片与面板的统一 `1.dp` 细描边 |
| `DramaColors.BorderSubtle` | `#FFFFFF` / `0.10f` | 次级容器内边框与弱分隔框 |
| `DramaColors.AccentBrand` | `#E84D6F` / `1.00f` | **全屏唯一品牌强调色**：仅用于推荐流「连播 开」主强调开关、当前播放选集格描边、完播「重播本集」主 CTA 与已点赞心形 |
| `DramaColors.AccentSurfaceTint` | `#E84D6F` / `0.14f` | 选集当前播放格轻染色底色 |
| `DramaColors.StatusCachedDot` | `#63D49E` / `1.00f` | `已缓存` / `已看` 状态胶囊内 `5.dp` 低饱和绿点（替代原刺眼实心绿底） |
| `DramaColors.StatusStreamingDot` | `#A0A8BA` / `1.00f` | `流式缓冲` 状态胶囊内 `5.dp` 冷灰蓝圆点 |
| `DramaColors.StatusError` | `#F0717E` / `1.00f` | 错误提示文案内语义色 |
| `DramaColors.TextPrimary` | `#FAFAFC` / `1.00f` | 主标题（剧名、抽屉头、按钮主文案） |
| `DramaColors.TextSecondary` | `#FFFFFF` / `0.76f` | 简介正文、副标题、流式状态文字（与主标题形成清晰灰度差） |
| `DramaColors.TextTertiary` | `#FFFFFF` / `0.62f` | 次级辅助提示文案 |

---

## 二、间距刻度（`DramaSpacing`，严格 `4dp` 栅格）

| Token | 数值 | 使用范围 |
| :--- | :--- | :--- |
| `DramaSpacing.Xs` | `4.dp` | 同组紧邻文本间距（剧名↔简介、面板标题↔副标题、右栏垂直项间距、倍速行间距、详情顶栏两行间距） |
| `DramaSpacing.Sm` | `8.dp` | 同级胶囊组间距（顶部徽标间、选集↔连播、选集 5 列网格行列间距、底部 3 Tab 间距、进度条底间距 `ProgressBottomGap`） |
| `DramaSpacing.Md` | `12.dp` | 卡片内边距、右栏距屏幕右边距、操作按钮水平间距 |
| `DramaSpacing.Lg` | `16.dp` | 页面左右安全边距（`start=16, end=16`）、顶栏内边距、面板头部与内容区段间距 |
| `DramaSpacing.Xl` | `24.dp` | 半屏抽屉底部留白、全屏错误/提示页外围边距 |
| `DramaSpacing.ProgressTopGap` | `10.dp` | **阶段 A 防误触专有保护间隙**（选集行热区下缘 ↔ 微进度条热区上缘） |

---

## 三、形状、描边与投影规则（`DramaShapes` / `DramaStrokes`）

| Token | 数值 / 定义 | 适用组件 |
| :--- | :--- | :--- |
| `DramaShapes.Pill` | `CircleShape` | 返回胶囊、集数/缓冲状态徽章、倍速胶囊、选集入口、连播开关、`EP` 角标、关闭胶囊、重播本集、主按钮 |
| `DramaShapes.Small` | `RoundedCornerShape(8.dp)` | 倍速列表选中高亮行、网格内「已看」微角标 |
| `DramaShapes.Medium` | `RoundedCornerShape(12.dp)` | 选集单集网格、评论/分享内容卡与操作按钮、剧场剧集海报卡 |
| `DramaShapes.Large` | `RoundedCornerShape(16.dp)` | 倍速悬浮小面板、完播提示卡片、`ErrorView` 提示框 |
| `DramaStrokes.Hairline` | `1.dp` | 所有胶囊/面板/卡片统一细描边宽度（暗画面下仍界定清晰轮廓） |
| `DramaStrokes.Active` | `1.5.dp` | 当前激活集数格强调描边 |
| `DramaStrokes.CardElevation` | `0.dp` | 禁止杂乱阴影堆叠，统一依靠 `PanelSurface` 层次与细描边区隔 |
| `DramaTypeTokens.TextShadow` | `Black @ 0.58f`, `offset=(0, 1.5)`, `blur=5f` | 视频画面直出文案（剧名、简介、右栏计数）统一共用投影 |

---

## 四、字号与字重层级（`DramaTypeTokens`）

| 层级 | Token | 字号 / 行高 | 字重 | 颜色与透明度 |
| :--- | :--- | :--- | :--- | :--- |
| **第一级：视频剧名 / 面板主标题** | `FeedTitleSize` / `SheetTitleSize` | `17.sp` / `24.sp` | `FontWeight.Bold` | `TextPrimary` (`#FAFAFC`) + `TextShadow`（画面内） |
| **第二级：剧场卡片标题** | `CardTitleSize` | `14.sp` | `FontWeight.SemiBold` | `onSurface` / `TextPrimary` |
| **第三级：简介与正文内容** | `BodySize` / `BodyLineHeight` | `13.sp` / `19.sp` | `FontWeight.Normal` | `TextSecondary` (`White @ 0.76f`) + `TextShadow`（画面内） |
| **第四级：辅助标签、胶囊与计数** | `ChipSize` | `12.sp` | `FontWeight.Medium` | 胶囊内 `TextPrimary`/`TextSecondary`；右栏计数叠加 `TextShadow` |
| **第五级：网格微角标** | `MicroBadgeSize` / `MicroBadgeLineHeight` | `10.sp` / `12.sp` | `FontWeight.SemiBold` | 「播放中」(`AccentBrand`) / 「已看」(`TextSecondary`) |

---

## 五、动效规范（`DramaMotion`）

| 动效类别 | 时长 | 缓动函数 | 使用场景 |
| :--- | :--- | :--- | :--- |
| **微状态切换** | `150 ms` (`DURATION_FAST_MS`) | `FastOutSlowInEasing` | 连播开关背景/边框色切换、点赞/选项高亮状态过渡 |
| **浮层与控件转场** | `240 ms` (`DURATION_STANDARD_MS`) | `FastOutSlowInEasing` | 控件层淡入淡出、倍速面板 `fade + scale(0.94f)` 展开收起、完播卡片弹出、Pager 代码切集 |

---

## 六、状态家族统一与前后改动范围边界（Phase B 总结）

### 主动美化的部分
1. **建立 `:core:ui` `DramaDesignTokens` 标尺与共享 `DramaStatusChip`**：彻底消除各页面散落的圆角（`10/12/14dp`）、临时色彩常量（高饱和绿 `#2E7D32`、蓝 `#1565C0`、四处弥漫的粉红 `#FF3868`）与混用间距（`14dp`/`18dp`/`22dp`）。
2. **统一右栏矢量图标与投影**：用自绘单色圆角 `Canvas` 矢量图标（心形、聊天气泡、分享箭头）替代 Android 上突兀的黑边卡通 Emoji `💬`，双端完全一致，计数统一叠加 `TextShadow` 兼顾亮/暗帧。
3. **建立清晰排版梯度与克制配色**：剧名升至 `17.sp Bold`（保持 `24.dp` 行高占位不变）与 `0.76f` 简介明显拉开层次；顶部缓存与剧场标签改为暗灰玻璃 + `5.dp` 低饱和状态圆点；品牌色 `AccentBrand` 收敛到「连播 开」等唯一主强调入口，倍速列表选中态改用中性抬升底色 `#2D2D3B`。
4. **统一动效与面板一致性**：倍速面板与完播弹窗统一补齐 `240ms FastOutSlowInEasing`（`fade + 0.94f scale`）过渡，剧场封面色板收敛为深沉克制的编辑色调。

### 判断不该动（刻意保留原样）的部分
1. **所有元素坐标、容器宽高核心结构与可点热区**：推荐流/详情页全部距边间距、底部 `56.dp` 渐变预留区、`9.9~10.0.dp` / `8.0.dp` 微进度条防误触间隙、48dp 最小热区封装均原封不动，与 [ui-layout-phase-a.md](file:///Users/a/Develop/project/android/Architecture/docs/drama/ui-layout-phase-a.md) 保持对齐（仅将胶囊水平内边距统一为 `12.dp`，使 `1.0x` / `连播 开` 胶囊宽度微调 `+1.5~+4.6 dp` 且仍 `>= 48.dp`；同时将选集抽屉与评论/分享抽屉内部 `14dp` 头部间距与 `10dp` 卡片/网格间距规整至 `4dp` 栅格的 `16dp` 与 `8dp`）。
2. **底部二维渐变保护层曲线**：已在阶段 A 校准为亮暗帧可读且无接缝的最优参数，Phase B 不再重调其 `0.58f` 峰值与 `DstIn` 横向羽化轮廓。
3. **底层系统主题（`MyProjectTheme` / `Purple80`）与通用弹窗业务语义**：保持外部首页/调试页等非短剧模块视觉稳定，不扩散修改范围，也不更改播放、倍速、进度记忆等任何业务逻辑。
