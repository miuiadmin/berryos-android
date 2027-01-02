# Berry Design（BE Design）视觉与交互规范

本规范定义 BerryOS 及 Berry 生态跨端应用的统一视觉、动效、弹窗与滚动物理语言（Android Compose 原生实现；跨端覆盖 SwiftUI / React / Flutter）。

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

## 3. 阴影、边框与液态/模糊性能分级（`ui/Prism.kt`、`ui/PrismUi.kt`）

- **静态卡片零边框、零阴影**：`PrismCard`、`Joined` 默认 `border = false`、0 阴影。
- **边框白名单**：仅允许用于 ① 输入框聚焦/报错态（常态 `0.dp`，聚焦/报错动画升至 `2.dp`）；② Liquid Glass 浮层边缘 `0.75.dp` 方向性渐变高光 + `0.5.dp` 超细外沿 hairline。
- **外侧专属柔和投影（`Modifier.prismOuterShadow`）**：通过 `ClipOp.Difference` 镂空内部形状，只绘制形状外部的双层柔和投影，杜绝黑影穿透半透明 Liquid Glass 底色发灰。
- **硬件自适应液态/模糊四档分级（`PrismGlassTier`）**：防止中低端机因实时模糊与多层混合掉帧发热：
  - `AUTO`（默认自动定级）：按设备内存、`isLowRamDevice`、系统版本与省电模式自动匹配以下三档。
  - **Tier 2 · `FULL`（完整液态）**：API 33+ 且 RAM ≥ 6 GiB、非省电 → 双层外侧柔影 + 半透明玻璃渐变 + `0.75.dp` 对角镜面高光 Rim + 透镜弹性。
  - **Tier 1 · `FROSTED`（轻量磨砂）**：RAM 4–6 GiB 或 API 31–32 → 单 pass 轻量磨砂底 + 单层轻外影 + `0.5.dp` hairline（降低 GPU overdraw，保持 60/120fps）。
  - **Tier 0 · `SOLID`（纯净不透明）**：低内存机（< 4 GiB / `isLowRamDevice`）或省电模式 → 纯不透明 `floating` 表面 + 极轻投影，零混合零模糊，最佳流畅度与续航。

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
- **iOS 导航行按压驻留与返回淡出（`PrismNavHighlightStore`）**：点击进入子页面的列表行（如「开源许可」「性能与配置」「日志」）时**立即亮起并锁定按压高亮**（`0.12` Light / `0.16` Dark），推入子页期间保持驻留；返回本页后短暂停留 `180ms` 让视线锚定来源行，再经 `380ms` 柔缓淡出。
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
  - 整组一张 `26.dp` 无边无影卡片；组内所有带图标行统一 `28.dp` `PrismBadge`（`8.dp` 圆角、`18.dp` 图标、`12.dp` 间距），确保左列严格对齐。
  - 分隔线按行 Leading 动态计算起点并在本行或相邻行按下时自动淡出隐藏。
  - 排版密度校准：标题 `15.5sp body`、副标题与键值 `13.5sp subheadline`、分区标题 `14sp SemiBold`；`Rows.info` 按中英文视觉宽度自动决定单行右对齐或两行展示，杜绝标题与值被截断。
- **弹窗与抽屉分级规范（Alert vs. Draggable Bottom Sheet）**：
  - **居中真弹窗（`PrismAlert` / `PrismDialog`）**：仅用于高注意力打断决策、危险操作二次确认（删除/停止）与单字段快捷输入（`Ask`）。最大宽 `348.dp`、`34.dp` 圆角、液态玻璃 + `1.12 → 1.0` 弹簧入场、`PrismAlertActions` `48.dp` 全胶囊自适应横/竖排。
  - **可拖拽底部抽屉（`PrismSheet`）**：用于多选项选择器（全部预设分辨率）、上下文菜单（容器操作）、分组列表与非破坏性表单。顶部 `28.dp` 圆角 + `36×4.dp` 居中拖拽把手 + 随拖拽衰减遮罩；向下拖过 `28%` 或快速下甩关闭，向上越界触发 `c = 0.55` 橡皮筋回弹。
  - **输入框（`PrismField`）**：最小高 `48.dp`、常态无边框、聚焦 `2.dp` 动画边框。
- **空状态 `Nothing`**：去卡片框，画布居中（限宽 `320.dp`）、柔色底形图标 + 居中标题说明 + 紧凑操作按钮。

---

## 7. 页面转场规范（Berry Design Page Transition Standard）

所有页面级导航统一使用 **`PrismPageTransition` + `PrismMotion.pageTransitionSpec`**，严禁出现无过渡的 0ms 硬切：

| 场景 | 触发方式 | 进场动画 | 退场动画 | 层级 (`zIndex`) |
| :--- | :--- | :--- | :--- | :--- |
| **深层推入（Push）** | 列表项进入子页、打开设备/许可/文档、向导下一步 | 自右侧 `+33.3%` 滑入（`320ms FastOutSlowIn`）+ 淡入（`220ms`） | 旧页向左侧 `-25%` 视差退让（`320ms`）+ 淡出（`180ms`） | 新页置顶 (`1f`) |
| **层级返回（Pop）** | 返回键 / 手势返回 / 向导上一步 | 父页自左侧 `-33.3%` 视差归位（`320ms`）+ 淡入（`220ms`） | 顶页向右侧 `+25%` 柔滑退场（`320ms`）+ 淡出（`180ms`） | 退场顶页置顶，父页在下 (`0f`) |
| **同级切换（Sibling）** | Dock Tab 切换、Segmented 内容区切换 | 按方向轻移 `±6%`（`220ms FastOutSlowIn`）+ 淡入（`180ms`） | 反向轻移 `∓4%` + 淡出（`140ms`） | 平级过渡 |

- **状态与高亮联动**：`PrismPageTransition` 内置 `SaveableStateHolder`（自动保留父页滚动位置与大标题折叠态）及 `LocalPrismScreenActive`（与 `PrismNavHighlightStore` 联动，实现进入子页驻留高亮、返回父页 180ms 后 380ms 柔缓淡出）。
- **跨栈映射（Berry Design 规范）**：Compose `AnimatedContent + ContentTransform` / SwiftUI `AnyTransition.asymmetric` / React `motion/react AnimatePresence` / Flutter `PageRouteBuilder + SlideTransition & FadeTransition`，全部共享同一组 `320ms / 220ms / 180ms / ±33% / ∓25%` Token。
