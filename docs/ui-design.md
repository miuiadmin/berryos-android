# BerryOS Android 界面设计说明（Material 3 Expressive）

## 1. 参考对象：Droidmony 的界面形态

[Droidmony](https://github.com/NarYuki/Droidmony)（AGPL-3.0）是在 arm64 Android 手机上以“普通应用”运行 HarmonyOS 用户态程序的项目——不是模拟器，没有虚拟机。它对界面的做法值得学习：

- **Material 3 Expressive 全量使用**：`MaterialExpressiveTheme` + `MotionScheme.expressive()`；大圆角卡片（36dp）；柔和的主色容器块；标题使用 `titleLargeEmphasized` 等强调字形。
- **容器即卡片**：主页是一个自适应网格（`GridCells.Adaptive(340.dp)`），每个容器一张 36dp 圆角 tonal 卡片；停止时是 `surfaceBright`，运行中变成 `primaryContainer`（失败用 `errorContainer`），一眼能区分状态。
- **卡片信息层次固定**：圆形图标 + 名称 + “状态 · 版本”；忙碌时一条进度条；运行中显示 FPS / CPU / 内存三项指标；底部一排主操作按钮（启动 / 显示 / 停止）。
- **页面骨架统一**：`Scaffold` + 可折叠的大标题栏（`LargeFlexibleTopAppBar` / `MediumFlexibleTopAppBar` + `exitUntilCollapsedScrollBehavior`）；返回按钮是 `FilledTonalIconButton`；正文是有最大宽度（约 720dp）的滚动列；卡片/分组之间间距 20dp。
- **设置页独立全屏**：底部 `ShortNavigationBar` 只有两项——容器 / 设置；设置项与其余页面同样的分组圆角列表。
- **步骤透明**：启动过程展示每一步的名称、当前进行中的转圈与已完成步骤的耗时；失败时在错误容器卡里直接给出原因。
- **向导式创建**：逐页完成环境检查、权限、创建；每页一个问题，底部主按钮在右、返回在左。
- **全屏画面**：运行画面是纯黑全屏 Surface，叠加性能浮层与三指菜单，不被系统栏和底部导航干扰。
- **自绘图标**：不依赖系统字体或厂商图标，全部是 24×24 的简洁线性图标。

## 2. BerryOS Android 的落点

本应用按同样的形态搭建，但内容是 BerryOS 自己的：

| Droidmony | BerryOS Android |
| --- | --- |
| 设备容器（HarmonyOS 固件包） | 镜像容器（BerryOS 原始磁盘镜像 `.img`） |
| 容器卡片：状态 · HarmonyOS 版本 · FPS/CPU/内存 | 容器卡片：状态 · BerryOS 版本（来自 `.berryver`）· 架构 / 内存 |
| 创建流程：固件检查 → 权限 → 创建 | 导入复制 → 镜像校验（引导链、`.berryver`、GPT、SHA-256）→ 运行配置 → 设备权限 → 主设备检查 → 创建 |
| 设备页：性能曲线、网络、应用、日志、root shell、文件、系统、关于、存储 | 设备页：状态卡 + 步骤条、性能与配置（内存 / CPU 核数 / TCG）、网络（slirp）、设备权限、日志、文件与存储、关于、删除 |
| 全屏 Live 页 | 全屏 Live 页：应用内 RFB 客户端实时显示 QEMU 帧缓冲，悬浮返回/分辨率/停止/软键盘按钮，触摸直通 virtio-tablet |
| 独立设置页 | 独立 `SettingsActivity`：语言（简体中文 / English）、深色模式、动态取色、设备权限、关于 |

## 3. 组件清单（全部为 Compose）

- 主题：`MaterialExpressiveTheme` + `MotionScheme.expressive()`；Android 12+ 动态取色（dynamicLight/DarkColorScheme），可关闭改用 BerryOS 品牌色（深蓝 / 薄荷绿系）；形状额外圆润（8 / 14 / 20 / 28 / 36dp）。
- 字体样式：`titleLargeEmphasized`、`titleSmallEmphasized`、`headlineSmallEmphasized` 等 Expressive 字形。
- 底部导航：`ShortNavigationBar` + `ShortNavigationBarItem`（容器 / 设置）。
- 顶部栏：`LargeFlexibleTopAppBar`（主页与主要页面）、`MediumFlexibleTopAppBar`（二级页面），配合 `exitUntilCollapsedScrollBehavior` 折叠。
- 按钮：`Button` / `FilledTonalButton` / `FilledTonalIconButton`，统一 `ButtonDefaults.shapes()` / `IconButtonDefaults.shapes()` 的 Expressive 形变；主按钮高度下限 52dp。
- 进度：`LinearProgressIndicator`（卡片与向导）与 `CircularProgressIndicator`（步骤进行中）。
- 列表：自绘 `Group` + `KitRow`（36/28dp 圆角 tonal 行，2dp 间隙，形成 Material 分段列表观感），`InfoRow` 键值行。
- 对话框：`AlertDialog`（删除确认，危险色按钮）。
- 图标：`ui/Glyph.kt` 用 `Canvas` 在 24×24 网格上绘制 33 个线性图标（Layers、Settings、Add、Play、Stop、Open、Back、Terminal、Folder、Info、Storage、Bolt、Chevron、Check、Close、Delete、Camera、Mic、Location、Memory、Cpu、Shield、Wifi、Image、Edit、Warning、More、Copy、Logs、Phone、Speed、Refresh、Lan、Tune、Eye）。

## 4. 页面结构

### 4.1 容器主页（`ContainersPage`）
- 大标题 “容器” + 副标题（运行中数量 / 容器总数）。
- 空状态：36dp 圆角卡片，64dp 圆形图标 + 说明 + “导入镜像”主按钮。
- 非空：自适应网格（340dp 列宽），每项 36dp 圆角卡片（padding 24，间距 20）：
  - 顶部：64dp 圆形图标（ARM64 用手机图标，x86_64 用芯片图标，运行中高亮主色）+ 名称 + “状态 · 版本 · 进度%”。
  - 忙碌时显示进度条。
  - 失败时显示引擎给出的原因（最多 3 行）。
  - 三列指标：版本 / 架构 / 内存。
  - 操作行：停止 → 启动（+ 日志入口）；运行中 → 显示 / 停止；失败 → 重试 / 关闭。
- 右下角扩展 FAB “导入镜像”（列表非空时显示）。
- 底部 `ShortNavigationBar`：容器（当前）/ 设置（打开 `SettingsActivity`）。

### 4.2 导入与创建（`ImportSetupPage`）
- 导入中：36dp 圆角卡片展示当前阶段（复制镜像 → 校验镜像）、百分比、进度条和说明（SHA-256、引导文件、`.berryver`）。
- 导入失败：`NothingCard` 说明原因 + 返回。
- 创建向导（校验完成后同一页展开）：
  1. 镜像摘要卡（图标 + 名称 + 版本 · 架构 · 形态 · 大小 + 通过/警告标记）。
  2. “镜像内容”分组：UEFI 引导文件、内核、初始盘与根文件系统、`.berryver` 原样字符串、GPT 分区、SHA-256。
  3. 容器名称输入框。
  4. “运行配置”分组：内存滑块（512–6144 MiB，256 步进）、CPU 核数（1 / 2 / 4 芯片）、加速方式说明（QEMU TCG）、用户态网络开关。
  5. “设备接口权限”分组：摄像头 / 麦克风 / 位置，点击请求 Android 运行时权限，右侧胶囊显示状态；注明权限只是第一步。
  6. “设备检查”分组：架构匹配、存储空间、启动引擎是否已打包。
  7. 底部按钮：取消（删除已复制镜像）· 创建容器（校验通过才可用）。
- 系统返回等价于取消并清理未创建的镜像副本。

### 4.3 设备页（`DevicePage`）
- 状态卡（36dp 圆角，`primaryContainer` / `errorContainer` / `surfaceBright`）：最大字号的状态标题、副标题、64dp 圆形图标；忙碌或失败时显示进度条与四步步骤列表（校验镜像完整性、准备虚拟设备、分配内存与处理器、启动引擎，每步显示秒数）；失败时显示原因全文。
- 操作按钮：启动 / 重试 / 显示 + 停止。
- “性能与配置”：内存滑块、CPU 核数芯片（运行中禁用）、加速方式只读行。
- “网络”：用户态网络开关。
- “设备接口权限”：摄像头、麦克风、位置，带请求与状态。
- “容器”：日志、文件与存储、关于此容器、删除容器（危险色）。
- 子页：运行日志（等宽字体、可选中、复制全部）、文件与存储（镜像路径、大小、`ident`、SHA-256、引擎目录说明、删除）、关于（版本、形态、平台等级、构建标识、内存、核数、加速、创建/最近启动时间、运行环境）、全屏显示（纯黑底，未运行时的说明与启动/返回按钮；运行中显示画面）。

### 4.4 设置页（`SettingsActivity`）
- 全屏独立页面，“设置”+ 版本副标题。
- 语言：简体中文 / English（实时切换全局文案）。
- 外观：深色模式（跟随系统 / 浅色 / 深色）、动态取色开关、Material 3 Expressive 说明。
- 设备权限：与设备页相同。
- 关于：应用版本、包名、启动引擎状态、设计说明（布局对标 Droidmony，无代码复用）。

## 5. 与 Droidmony 的边界

- **只学习布局与组件用法**，没有复制任何 Droidmony 源码、资源或图标。Droidmony 采用 AGPL-3.0，BerryOS 主仓库为 Apache-2.0，两者代码不混用；本应用的图标全部由 `Glyph.kt` 用基础几何图形自绘，字体使用 Android 默认字体。
- Droidmony 的本体是“直接运行 HarmonyOS 用户态进程的原生运行时”，不是模拟器；BerryOS 走的是自己的路线（见 `engine-plan.md`）。

## 6. 已知限制

- 文案与布局目前只做过离线编译、单元测试与模拟器截图核对；未在真机上测试性能与全面屏手势。
- 全屏 Live 页已能显示真实画面并交互；横向/纵向拉伸保持等比居中（黑边），未做三指手势菜单与性能浮层。
- 设备权限只完成了 Android 运行时权限的请求与状态展示；把摄像头/麦克风/位置交给镜像里的 BerryOS 需要引擎与镜像内驱动（见 `engine-plan.md`）。