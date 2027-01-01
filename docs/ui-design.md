# BerryOS Android 界面设计说明（Material 3 Expressive，对齐 Droidmony）

参考项目：[Droidmony](https://github.com/NarYuki/Droidmony)（AGPL-3.0）。本应用采用与 Droidmony 相同的设计系统与页面骨架，内容替换为 BerryOS 的镜像/容器/引擎。图标为 Material Symbols（Apache-2.0）。

## 设计系统（与 Droidmony 相同）

- 主题：`MaterialExpressiveTheme(colorScheme = dynamicLight/DarkColorScheme, motionScheme = MotionScheme.expressive())`，**不覆盖默认 Shapes/Typography**（使用 Material 3 Expressive 的默认圆角与字形 token）。
- 字形：标题/数值使用 `titleLargeEmphasized`、`titleMediumEmphasized`、`headlineSmallEmphasized`、`bodyLargeEmphasized`、`bodyMediumEmphasized`、`labelLargeEmphasized`、`titleSmallEmphasized`。
- 卡片：36dp 圆角 tonal 卡片（padding 24、内部间距 20）；状态色：`primaryContainer` 运行、`errorContainer` 失败、`surfaceBright` 停止；颜色切换用 `animateColorAsState(..., MaterialTheme.motionScheme.slowEffectsSpec())`。
- 列表：Material `SegmentedListItem` + `ListItemDefaults.segmentedShapes(i, n)` + `ListItemDefaults.segmentedColors(containerColor = surfaceBright)`，按 `Group(title, note)` 分组；行类型有 `tap / page / pick / line / info / switch / choice`，与 Droidmony 的 `Look.kt` 同一套。
- 选项：连接式 `ToggleButton`（`ButtonGroupDefaults.connected*ButtonShapes()`）组成的 `Choice`；开关带 `ic_check_circle` thumb。
- 按钮：`ButtonDefaults.shapes()/shapesFor(h)/contentPaddingFor(h)/iconSizeFor(h)/iconSpacingFor(h)`，`MediumContainerHeight`；主按钮是 Expressive 胶囊形。
- 进度：`LinearWavyProgressIndicator` / `CircularWavyProgressIndicator`（步骤条、启动进度、向导顶部进度）。
- 页面骨架 `Page`：`Scaffold` + 可折叠 `LargeFlexibleTopAppBar` / `MediumFlexibleTopAppBar` + `exitUntilCollapsedScrollBehavior`；正文 `PageColumn` 最大宽度 720dp、水平边距 16dp、组间距 20dp；返回键是 `FilledTonalIconButton(shapes = IconButtonDefaults.shapes())`。
- 顶部信息头 `Head(title, below, circle, end)`：84dp 圆形图标（`Art`/`Face`）+ 强调标题 + 0.8 透明度副标题。
- 图标：`res/drawable/ic_*.xml` 为 Material Symbols 矢量图（24dp，960 视口）；`Sign(id)` 与 Droidmony 一致。

## 页面结构

### 主页（双标签，`MainActivity.Tabs`）
- 底部 `ShortNavigationBar`：容器 / 设置（设置是同一 Activity 的第二个标签页，不是独立设置页）。
- 下载标签（中间）：在线下载页 `DownloadPage`（见下）。
- 容器标签：`Page(large = true)` 大标题“容器”+ 数量副标题；`SmallExtendedFloatingActionButton`（首页顶部时展开“导入”）；自适应网格 `GridCells.Adaptive(340.dp)`，间距 12dp。
  - 空状态 `Nothing`：36dp 卡片 + `Art(ic_phone_android, 64.dp)` + 说明 + 主按钮。
  - 容器卡片：`Card(36dp)` → `Head(name, 状态 · 版本, Face(64dp))`；忙碌时波浪进度条；失败显示原因；运行中显示三列指标（版本形态 / 架构 / 内存，`titleMediumEmphasized` + `labelMedium`）；底部 `PowerButtons`：停止→启动，运行中→显示 + 关闭，失败→重试 + 关闭。
- 设置标签：顶部 `primaryContainer` 圆角卡（`Art(ic_layers, 64.dp, on=true)` + “BerryOS Android”）；分组行：外观（连接式选项 深色模式 + 动态取色开关）、语言（连接式 简体中文/English）、设备权限（tap + `Mark`）、存储/引擎信息行、关于（开源许可 tap 行）。

### 下载标签页（`DownloadPage`）
- `Page(large = true)` 大标题“下载”+ 说明；右上刷新按钮。
- 来源分组：`choice` 连接式切换「GitHub 官方 / GitLab 镜像」；GitLab 模式显示项目路径输入与「保存并加载」按钮（解析用户提供的 `group/project` 或 gitlab.com URL，读取 Releases 的 `assets.links`）。当前来源 `info` 行。
- 版本分组：多版本时 `choice` 选择 release tag；单一版本时 `Notice` 显示最新发布。
- 每个镜像一张 36dp 卡片（与首页容器卡片同款 `Head` + `Face(kind)`）：标题「桌面版/核心版/预览版/诊断版 · arm64/x86_64」，副标题版本 · 大小 · sha256 前 12 位。
  - 下载中：`primaryContainer` + `LinearWavyProgressIndicator` + 「42% · 37.7 MiB / 113.0 MiB」与「657 KiB/s · 剩余 1:57」两行；按钮「取消下载」。
  - 校验中：波浪条 +「正在校验镜像… n%」（调用 `ImageInspector` 全量 SHA-256 与引导链识别）。
  - 完成：`primaryContainer` +「已下载并通过校验」+「导入并创建」主按钮与删除按钮；点击进入 6 步向导（预载镜像，直接从第 2 步「镜像校验通过」开始）。
  - 失败/取消：`errorContainer` 错误原因或「已取消」，可重试。
- 自定义链接：`OutlinedTextField` +「下载此链接」按钮，任意外链按文件名推断形态/架构并复用同一进度卡片与校验流程。
- 下载在应用级 `DownloadManager` 协程中运行，切页/切标签/切后台不中断；下载期间自动启动 `EngineService` 前台服务并显示进度通知（`正在下载镜像 · 51% · 58.1 MiB / 113.0 MiB · 564 KiB/s`，校验阶段显示 `正在校验镜像 · n%`），通知「全部停止」同时停引擎与下载；引擎与下载均无活动时服务自动停止。
- 取消会删除 `.part` 临时文件；取消向导会清理已下载镜像；启动时清理无主 `.part` 与未关联容器的 `dl-*.img`。

### 导入与创建向导（`ImportSetupPage`）
使用 Droidmony 的 `Steps` 骨架：顶部 关闭按钮 + `LinearWavyProgressIndicator` + “1 / 6”，中间 `AnimatedContent` 横向滑入，底部左侧“上一步”（tonal）/右侧“下一步”（expressive 主按钮，占满剩余宽度）。
每页 `Question(icon 64dp + headlineSmallEmphasized + bodyMedium)`：
1. 镜像文件：36dp 卡片（读取中 `Busy(64.dp)`；完成后 `primaryContainer` + `Face` + 名称 + 版本·架构·形态·大小），读取时显示进度条与说明。
2. 校验结果：`Group { line(...) }` 列出 UEFI 引导 / 内核 / 初始盘与根文件系统 / `.berryver` / 分区表 / SHA-256；不可用时逐条 `Notice(errorContainer)`。
3. 运行配置：`choice` 内存预设（512 MiB–4 GiB）与 CPU 核心（1/2/4）、`switch` 用户态网络、`Notice` 说明 TCG。
4. 权限：`tap` 通知 / 摄像头与麦克风 / 位置，尾部 `Mark(granted)`。
5. 命名：`OutlinedTextField`（titleLarge、`MaterialTheme.shapes.large`）。
6. 确认：`info` 行汇总 + `Notice` 说明数据盘/引擎释放；底部“创建”。

### 设备页（`DevicePage`）
- 顶部栏标题=容器名、副标题=版本·架构·形态，右上 `more_vert` 菜单（删除容器）。
- 状态卡：36dp tonal 卡（运行 `primaryContainer` / 失败 `errorContainer` / 停止 `surfaceBright`）→ `Head(状态, 进度% 或已运行时长, Face)` → 忙碌/失败时 `StepList`（带每步耗时的四/五步，`ic_check_circle` / `Busy` / `ic_warning`）→ `PowerButtons`。
- 分组圆角列表（`Rows.page` → 44dp `Art` 圆形图标 + `titleMediumEmphasized` 标题 + 单行副标题 + 旋转 90° 的 `expand_more`）：
  性能与配置、网络、设备权限、日志、文件与存储、关于此容器。
- 右侧 `more_vert` 菜单：重命名（`Ask` 对话框写回存储）、删除容器（运行中禁用）；分组圆角列表下方带说明。
- 子页：
  - 性能与配置：`choice` 内存/CPU、`switch` 网络、引擎信息行；运行中禁用并提示。
  - 设备权限：权限行 + `Mark`，点击请求 Android 运行时权限。
  - 日志：`PageColumn` 内 28dp 圆角卡片、可选中等宽文本；右上复制图标。
  - 文件与存储：镜像路径/大小/SHA-256 信息行；桌面数据盘分组（16 MiB FAT16 状态；点击「重置桌面数据盘」二次确认后重建，运行中禁用）；引擎文件信息行；危险色删除行。
  - 关于此容器：`primaryContainer` 版本卡 + `Group` 信息行。
  - 显示（Live）：运行中为沉浸式全屏黑底 VNC 画面（隐藏系统栏、边缘滑动临时呼出，退出恢复）。顶部悬浮返回 / 黑色胶囊「宽×高 · fps」与状态点 / 停止；底部悬浮旋转按钮（竖屏 ↔ 横屏，`configChanges` 保留 Live 会话不重建 Activity）与键盘按钮（展开输入栏，软键盘 → virtio-keyboard），触摸 → virtio-tablet。

### 开源许可（`LicensesScreen`，设置 → 开源许可）
分组行列表：组件摘要（`info`）、许可证与声明（`tap` 打开文档）、上游源码（`tap` 打开浏览器）；文档页 28dp 圆角卡片 + `SelectionContainer` 文本。

## 与原 Droidmony 的边界

- 页面结构、组件选型与视觉 token 与 Droidmony 一致（学习/复刻其设计规范）。
- 图标资源为 Google Material Symbols（Apache-2.0）；文档与源码中已注明 Droidmony 参考与 AGPL-3.0。
