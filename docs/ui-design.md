# BerryOS Android 界面设计说明（Prism / FlClash 风格）

视觉语言整体移植自 [FlClash](https://github.com/concord-net/FlClash) 使用的 [prism_ui](https://github.com/chen08209/prism_ui)（GPL-3.0）：**iOS 风格控件与连续曲率 + Material You 动态取色**。本应用使用 Jetpack Compose 原生重绘，不引入 Flutter 运行时。

## 设计系统（`ui/Prism.kt`、`ui/PrismUi.kt`）

- **配色**：`prismColors(seed, dark, style, dynamic)` 支持 `vivid / tinted / soft / monochrome` 四种 `PrismColorStyle`；Android 12+ 开启动态取色时读取系统 Material You 主色，否则使用自定义主色（默认 FlClash 莓红 `#F44847`）。明暗两套 surface 层级：page / card / block / inset；状态色 success / warning / error；glyph 四组调色（connection / data / settings / system）。
- **连续曲率**：`PrismSquircle` 用三次贝塞尔绘制 superellipse 圆角；token：xs 4 / sm 8 / md 16 / lg 20 / xl 24 / group & card 26 / alert 34 / button 22。
- **字体**：`PrismType` 对齐 iOS Dynamic Type（display 40、largeTitle 34、title1 28、pageTitle 24、title2 22、title3 20、headline 17、body 17、callout 16、subheadline 15、footnote 13、caption1 12、caption2 11）；旧页面的 Material 排版名统一映射到这套尺度。
- **Liquid Glass**：`Modifier.prismGlass` 为悬浮 Dock、面板提供半透明渐变卡片 + 高光描边 + 阴影；设置中可切换。
- **组件**：
  - `PrismCard`：26dp 连续曲率卡片，按下高亮（无 Material ripple），细描边。
  - `PrismButton`：FILLED / TONAL / SOFT / PLAIN / DESTRUCTIVE，44dp 胶囊形，无 ripple，按压淡出。
  - `PrismIconButton` / `PrismGlyphButton`：圆形图标按钮。
  - `PrismSwitch`：52×32 iOS 风格开关（28dp 白色 thumb、弹性滑动、无 Material overlay）。
  - `PrismSegmented` / `PrismChoiceFlow`：iOS 分段控件与 FlowRow 胶囊选项。
  - `PrismField`：圆角输入框，聚焦时主色描边。
  - `PrismDialog` / `PrismAlert`：34dp 连续曲率 iOS 弹窗。
  - `PrismProgress` / `PrismSpinner` / `PrismRing`：胶囊进度条、细弧旋转器、圆环进度。
  - `PrismNotice` / `PrismBadge` / `PrismFab`。
  - `PrismNavigationDock`：底部悬浮 Liquid Glass 四标签 Dock（62dp，选中项主色胶囊透镜），覆盖在页面之上，`LocalPrismDockInset` 给可滚动内容预留 92dp。
- **分组列表**（`Kit.kt`）：`Group` 渲染为 inset grouped 列表——小号灰色分组标题 + 26dp 卡片内多行 + 细分割线 + 脚注；行类型 `tap / page / pick / line / info / switch / choice`。
- **页面骨架** `Page`：大标题 34sp / 内联标题 17sp，返回为圆形模糊按钮；`PrismCollapseState` 通过 `nestedScroll` 把大标题区与内部滚动联动——内容上滑时大标题区先收起、顶栏居中内联标题淡入，回滑到顶部重新展开；`PageColumn` 边距 16dp、节距 16dp、分组标题上留白 20dp；FAB 悬浮在 Dock 上方。
- **间距规范（`PrismSpacing` / `PrismSection`）**：页面左右 16dp；分区之间 16dp；分区标题上 20dp、下 8dp，标题与卡片紧贴（`PrismSection` / `Group` 同一套）；卡片之间 8dp（对齐 FlClash `cardSpacingOf(mobile)=8`）；卡片内边距 16dp；分组列表整组一张 26dp 卡片、行间细分隔线；权限/状态行的 trailing 只显示一种图标（已授权勾或空圈），不与导航 chevron 叠加。
- **滚动与回弹**：所有 `verticalScroll` / `LazyColumn` / `LazyVerticalGrid` 显式 `overscrollEffect = null`，不使用 Android 默认拉伸或底部发光遮罩；`PrismBounceState` 监听 nestedScroll：顶部向下拖动时整个内容区通过 `graphicsLayer.translationY` 下移（阻尼公式 `pull += dy * (1 - pull / max)`，最大 96dp），向上拖动先收回位移、底部越界直接忽略；松手用 `spring(dampingRatio = 0.82f, stiffness = StiffnessMediumLow)` 自动回位，位移钳制在 ≥0。大标题折叠与回弹在同一个 `NestedScrollConnection` 中按「先展开标题 → 再下拉回弹」排序。
- **窗口 Insets**：MainActivity / SettingsActivity 声明 `adjustResize`；`PrismDialog` 使用 `decorFitsSystemWindows=false` + `safeDrawing` 避开刘海/挖孔与输入法；Live 全屏覆盖层使用 `WindowInsets.safeDrawing`（顶部避让挖孔、底部取 IME/导航栏较大值），输入法弹出时键盘面板保持在输入法正上方。

## 页面迁移

- **主页四标签**（`MainActivity.Tabs`）：改为 `PrismNavigationDock` 悬浮玻璃 Dock（容器 / 镜像 / 下载 / 设置），内容在 Dock 下方滚动；页面切换为淡入淡出。
- **容器 / 镜像 / 下载**：`PrismCard` 26dp 卡片、`PrismBadge`/`Face` 圆角方形图标、胶囊按钮、`PrismProgress`；空状态 `Nothing` 使用 Prism 卡片与按钮。
- **设置**：新增「外观」分组：深色模式、动态取色、配色风格（鲜明 / 着色 / 柔和 / 单色）、主色选择（莓红 / 海蓝 / 青绿 / 葡萄紫 / 暖橙 / 玫粉，选择后关闭动态取色）、液态玻璃开关；其余分组（语言、设备权限、存储、引擎、关于、应用更新）全部改为 Prism 列表；关于中注明 FlClash / prism_ui 视觉参考。
- **创建向导**：`Steps` 使用胶囊进度条与圆形关闭按钮；各步骤 `Question` 采用 Prism 标题/徽章、输入框与卡片。
- **设备页**：状态卡、更多菜单弹窗、性能/网络/权限/日志/存储/关于全部使用 Prism 组件；Live 画面保留暗色玻璃胶囊（分辨率 · 横竖屏 · 活动帧率）、圆形悬浮按钮、iOS 玻璃软键盘面板与错误卡片。
- **开源许可**：Prism 卡片与列表，文档正文使用 `PrismType` 排版。

## 参考边界

- 设计 token、组件结构与交互语义参考 FlClash / prism_ui；代码为 Kotlin + Jetpack Compose 重写，无 Flutter/Dart 代码复用。
- 图标仍使用 Material Symbols 矢量资源（Apache-2.0）。
