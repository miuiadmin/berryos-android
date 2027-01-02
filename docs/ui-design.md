# BerryOS Android Prism 设计语言规范（Design Language Specification）

本规范定义 BerryOS for Android 的统一视觉、动效与滚动物理语言。视觉与交互体系对标 [FlClash](https://github.com/concord-net/FlClash) 使用的 [prism_ui](https://github.com/chen08209/prism_ui)（GPL-3.0）：**iOS 级表面层级、弹性微交互与双向橡皮筋物理 + Material You 动态取色**，使用 Jetpack Compose 原生实现，不引入 Flutter 运行时。

---

## 1. 表面层级与色彩系统（`ui/Prism.kt`、`ui/Theme.kt`）

静态内容**零边框、零阴影**，所有层次完全由 HCT 校准后的表面明度差直接表达：

| 层级 | Light | Dark | 用途 |
| :--- | :--- | :--- | :--- |
| `page` | `#EEEEEE` (T=94) | `#131313` (T=6) | 页面底层画布 |
| `card` | `#F9F9F9` (T=98) | `#262626` (T=15) | 独立卡片、分组列表容器 |
| `block` | `#EEEEEE` (T=94) | `#323232` (T=21) | 卡内嵌套控件（Tonal 按钮、输入框底、Chip 底、Tag） |
| `inset` | `#E2E2E2` (T=90) | `#404040` (T=27) | 二级内嵌槽位（Segmented 轨道、Switch 关态轨道、进度轨道） |
| `floating` | `card` / Liquid Glass | `block` / Liquid Glass | 悬浮层（Navigation Dock、Dialog、顶栏圆形胶囊） |
| `text` / `secondaryText` | `#1B1B1B` / `#525257` | `#F6F6F6` / `#C6C6C6` | 正文与副标题（保证 WCAG AA ≥ 4.5:1，绝不发灰失读） |
| `separator` | `Black @ 14%` | `White @ 15%` | 列表行内缩进分割线（0.5dp） |

### 色彩规则
- **四套风格（`PrismColorStyle`）**：`VIVID`（鲜明）、`TINTED`（着色）、`SOFT`（柔和）、`MONOCHROME`（真单色：Light 近黑 `#1B1B1B` / Dark 近白 `#F6F6F6`，徽章同步四阶中性灰，零彩色泄漏）。
- **动态取色与主色**：支持 Android 12+ Material You 取色，且 4 套风格完整生效；`Theme.kt` 全量覆写 Material 3 `ColorScheme`（含 `surfaceTint = Color.Unspecified`、`inversePrimary`、`tertiaryContainer`、`*Fixed`），杜绝默认 M3 紫色泄漏。
- **容器内容色继承**：`Head`、`StepList`、`StageBar`、`PrismRing` 全部从 `LocalContentColor.current` 取色，确保在 `primaryContainer` / `errorContainer` 卡片上文字与进度轨自动保持高对比。
- **确定性语义徽章（`PrismGlyphTone`）**：按语义分配 `CONNECTION / DATA / SETTINGS / SYSTEM / DANGER / SUCCESS`（`+108° / -60°` 色相并避让 `errorHue = 25° ± 35°`），不再按 drawable 资源 ID 随机哈希取色。

---

## 2. 形状与同心圆角（`PrismShapes`）

全部使用硬件加速圆角（废除带 C² 折点的单段贝塞尔）：
- **`CircleShape`（`full` / `button` / `chip`）**：所有按钮、Navigation Dock 外框与滑块、Segmented 轨道与滑块、FilterChip、TopBar 圆形按钮、Switch。
- **`34.dp`（`alert`）**：居中弹窗 `PrismDialog` / `PrismAlert`。
- **`26.dp`（`group`）**：Inset Grouped 分组列表容器。
- **`16.dp`（`card` / `md`）**：独立卡片 `PrismCard`、标准输入框 `PrismField`、`PrismNotice`（弹窗内输入框用 `24.dp` `xl`）。
- **`8.dp`（`badge` / `sm`）**：`30.dp` 图标徽章 `PrismBadge`、`PrismTag` 状态标签。
- **同心原则**：凡内外嵌套胶囊/圆角块，严格满足 `R_inner = max(0, R_outer - padding)`。

---

## 3. 阴影、边框与 Liquid Glass（`ui/PrismUi.kt`）

- **静态卡片零边框、零阴影**：`PrismCard`、`Joined` 默认 `border = false`、0 阴影。
- **边框白名单**：仅允许用于 ① 输入框聚焦/报错态（常态 `0.dp`，聚焦/报错动画升至 `2.dp`）；② Liquid Glass 浮层边缘 `0.75.dp` 方向性渐变高光 + `0.5.dp` 超细外沿 hairline。
- **外侧专属柔和投影（`Modifier.prismOuterShadow`）**：通过 `ClipOp.Difference` 镂空内部形状，只绘制形状外部的双层柔和投影，杜绝黑影穿透半透明 Liquid Glass 底色发灰。

---

## 4. 双向 iOS 滚动与橡皮筋物理（`ui/PrismOverscroll.kt`）

彻底取代 Android 12+ 默认拉伸变形与旧版边缘发光遮罩：
- **全局注入**：`BerryTheme` 通过 `LocalOverscrollFactory provides PrismBounceOverscrollFactory` 全局提供自定义 `OverscrollEffect`，自动覆盖所有 `LazyColumn` / `LazyVerticalGrid` / `verticalScroll` / 日志框 / 弹窗。
- **双向对称（Top + Bottom）橡皮筋双射函数**（系数 `c = 0.55`）：
  - 正向：$y = \operatorname{sign}(x)\cdot d \cdot (1 - \frac{1}{|x|\cdot 0.55 / d + 1})$（初段增益 `0.55x`，渐近无硬上限，消除 96dp 撞墙感）
  - 逆向：$x = \operatorname{sign}(y)\cdot \frac{d}{0.55}\cdot \frac{|y|}{d - |y|}$（回弹中途手指抓回零跳变、来回拖动无相位错位）
- **临界阻尼弹簧 + 撞边速度接力**：
  - `dampingRatio = 1.0f`、`stiffness = 220f`（$\omega_0 \approx 14.83\text{ rad/s}$），反向甩回速度钳制 $|v_0| \le \omega_0 |y_0|$，数学保证绝不过零抖动。
  - `applyToScroll` 仅消费 `UserInput`（不吞 `DefaultFlingBehavior` 的 `SideEffect`），将撞顶/撞底剩余速度完整交给 `applyToFling` 执行平滑缓冲回弹，杜绝高速 Fling 卡死。
- **零重组渲染 + 短内容兜底**：主路径用 `LayoutModifierNode.placeWithLayer { translationY }` 纯 GPU 平移并自动享受视口裁剪；内容不足一屏时由 `PrismOverscrollCoordinator` 触发同源短内容兜底连接，支持双向拉动且锁定大标题不误折叠。

---

## 5. 按压反馈、动效与触觉体系（`ui/PrismMotion.kt`）

统一经 `Modifier.prismInteractiveSurface` 管理渲染顺序（`graphicsLayer` 必在 `background` 之前，禁用态整体 `0.38f`），消灭“底色纹丝不动只有文字发虚”的缺陷：
- **`PrismPressLook.INK`**（独立卡片、分组列表行、未选中 Chip）：`200ms` 淡入淡出状态层 + `617ms` 触点扩散光波 + 滚动容器内 `90ms` 防误触延迟（快点补播短脉冲）。
- **`PrismPressLook.TINT`**（无底纯文本/图标按钮）：亮色淡至 `0.75f`、暗色叠加 `+20%` 纯白提亮（绝不在暗色下发黑）。
- **`PrismPressLook.ELASTIC`**（主/次按钮、顶栏 `PrismBarButton`、FAB、Dock、色板圆点）：按 `1 + min(0.22, maxGrowth / longestSide)` 弹性膨胀（`stiffness = 311, dampingRatio = 0.593`）+ 手指微拖橡皮筋跟随 + `_liftSnap = 0.975f` 峰值保持。
- **组件专属物理**：
  - **`PrismSwitch`**：52×32dp 轨道 + 24dp 滑块，切换中段按 `sin(π·t)` 拉伸，按压/拖动抬升膨胀出影，支持水平拖拽切换与 `TOGGLE_ON/OFF` 触觉；声明 `LocalPrismPressClaim` 抑制父行误亮。
  - **`PrismSegmented`**：44dp 全胶囊同心滑块 + `clipRect` 双色文字逐像素反白 + 支持抓拖滑块与 `SELECTION` 触觉。
  - **`PrismNavigationDock`**：62dp 全胶囊液态玻璃 + 单一滑动 Lens 胶囊 + 水平拖拽跨 Tab 划选 + 越界橡皮筋微伸 + 实时测量高度动态注入 `LocalPrismDockInset`。

---

## 6. Chrome、分组列表与排版规范（`ui/Kit.kt`、`ui/PrismUi.kt`）

- **悬浮 Scroll-Under 顶栏**：`Page` 使用 `Box` 叠层，滚动内容直接穿过顶栏背后；顶栏采用 8 步 `FastOutSlowInEasing` 渐变遮罩柔和溶隐内容（无硬线）；返回与右侧操作统一为 `44.dp` `PrismBarButton`；大标题动态实测高度、松手临界阻尼自动吸附、顶部下拉时随内容同步下移防撕裂。
- **Inset Grouped 列表**：
  - 整组一张 `26.dp` 无边无影卡片；组内所有带图标行统一 `30.dp` `PrismBadge`（`8.dp` 圆角、`20.dp` 图标、`12.dp` 间距），确保左列严格对齐。
  - 分隔线按行 Leading 动态计算起点并在本行或相邻行按下时自动淡出隐藏。
  - 标题 `17sp body`、副标题 `15sp subheadline`、尾部值 `17sp body`；分区标题原样大小写 `17sp SemiBold`（不再全大写 13sp）。
- **弹窗与输入框**：`PrismDialog` 最大宽 `348.dp`、液态玻璃 + `1.12 → 1.0` 弹簧入场、`PrismAlertActions` 48dp 全胶囊自适应横排/竖排；`PrismField` 最小高 `48.dp`、常态无边框、聚焦 `2.dp` 动画边框。
- **空状态 `Nothing`**：去卡片框，画布居中（限宽 `320.dp`）、柔色底形图标 + 居中标题说明 + 紧凑操作按钮。
