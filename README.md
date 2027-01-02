# BerryOS for Android

在 Android 手机上导入、校验、管理并真正运行 BerryOS 原始镜像（`.img`）的客户端与内嵌 QEMU 模拟器。界面视觉语言整体迁移为 **FlClash 风格 / prism_ui 设计系统**（iOS 风格连续曲率圆角 superellipse、inset grouped 分组列表、44dp 圆角胶囊按钮、iOS Dynamic Type 字号、Material You 动态取色 + vivid/tinted/soft/monochrome 四套配色、Liquid Glass 悬浮四标签导航 Dock、大标题栏与悬浮 FAB、分组表单与自定义对话框），使用 Jetpack Compose 原生重绘，未引入 Flutter 运行时；prism_ui 为 GPL-3.0，本项目独立实现其设计规范并注明参考。

## 现在能做什么

| 能力 | 状态 |
| --- | --- |
| Prism / FlClash 风格设计系统：inset grouped 分组列表、连续曲率卡片、Liquid Glass 悬浮 Dock、iOS 字号、四套配色风格（vivid / tinted / soft / monochrome）、自定义主色、动态取色、深浅色、中英文切换 | ✅ 已完成（全部页面迁移） |
| 从系统文件选择器导入 `.img` 后复制到应用私有目录，并计算 SHA-256 | ✅ 已完成 |
| 在线下载：下载标签页从 GitHub 官方发布 / GitLab 镜像（Releases assets.links，可填项目路径）/ 自定义直链获取 `.img`；一键下载、实时进度（字节/总量/速度/剩余时间）、可取消、自动 SHA-256 校验并进入创建向导 | ✅ 已完成 |
| 镜像校验与识别：GPT 分区表、`BOOTAA64.EFI` / `BOOTX64.EFI`、`KERNEL.ELF`、`INITRD.BIN`、`ROOTFS.CPI`、`.berryver` 中的构建标识 / 平台等级 / 版本号，推断架构与形态（desktop / core / preview / diagnostics…） | ✅ 已完成 |
| 容器持久化（JSON）、命名、内存 / CPU 核数 / 用户态网络配置、删除 | ✅ 已完成 |
| 启动流程状态机：校验镜像 → 准备虚拟设备（读取 Android 权限）→ 分配内存与 CPU → 释放引擎文件 → 启动 QEMU；命令行与桌面版 `tools/berry` 同形 | ✅ 已完成 |
| 日志页（步骤耗时 + QEMU 输出 + 串口输出，可复制）、存储/镜像信息页、关于页 | ✅ 已完成 |
| 设备权限流程（Camera / Microphone / Location 运行时权限） | ✅ 请求流程完成 |
| **真正启动镜像**：内嵌 QEMU TCG（Termux 11.1.4 aarch64 构建，`libberry-qemu-system-aarch64.so` / `libberry-qemu-system-x86_64.so`）+ AAVMF/OVMF 固件 + 自动创建 16 MiB FAT16 桌面数据盘 | ✅ 阶段 1 完成（arm64 桌面镜像实测启动） |
| 全屏实时画面：应用内 RFB/VNC 客户端绘制帧缓冲；触摸 = virtio-tablet，软键盘 = virtio-keyboard；停止按钮终止 QEMU | ✅ 已完成（arm64 桌面实测点图标、打开文件/终端、终端输入 `echo hi`） |
| x86_64 镜像启动（`qemu-system-x86_64` + OVMF + IDE）：实测 `core-preview-x86_64` 到 `mini shell`，VNC 1280×800，软键盘输入 `help` 有输出 | ✅ 已完成 |
| 后台保活：前台服务 `EngineService`（specialUse）+ `PARTIAL_WAKE_LOCK`，通知栏显示运行状态并可“全部停止” | ✅ 已完成（实测回到桌面 QEMU 仍在跑、通知操作可停干净） |
| **后台下载与保活**：下载期间自动拉起前台服务并显示进度通知（`正在下载镜像 · 51% · 58.1 MiB / 113.0 MiB · 564 KiB/s`），通知“全部停止”同时停引擎与下载；切后台继续下载 | ✅ 已完成（模拟器实测通知进度与后台下载） |
| **Live 全屏增强**：沉浸式隐藏系统栏、横屏旋转按钮（`screen_rotation`）、分辨率 · fps 胶囊、软键盘与圆形悬浮按钮，退出恢复系统栏与方向 | ✅ 已完成（实测竖屏/横屏切换保留画面） |
| **桌面数据盘管理**：文件与存储页查看状态并重置 16 MiB 桌面数据盘（二次确认）；启动时清理 `.part` 与未关联容器的下载残留 | ✅ 已完成 |
| **镜像库（镜像标签页）**：下载与导入的镜像持久保存（`files/berryos/images.json`），显示形态/版本/大小/来源/SHA-256/占用容器数；可从镜像库反复创建容器，被容器使用时禁止删除；旧版已有容器的镜像自动收编入镜像库；下载页重复点击已下载镜像会直接复用镜像库文件，不重新下载 | ✅ 已完成（模拟器实测下载桌面镜像入镜像库并创建两个容器共用同一文件） |
| **创建来源选择**：「新建容器」页可选「导入 / 镜像库」或「在线下载」：导入模式列出镜像库全部镜像并提供「从设备导入新镜像」；在线模式直接读取 GitHub 最新 Releases 一键下载并进入创建向导（更多版本 / GitLab / 自定义链接可进下载页） | ✅ 已完成（模拟器实测在线下载 → 校验 → 6 步向导 → 创建） |
| **GitHub 在线更新（自动检测）**：启动自动请求 `api.github.com/repos/miuiadmin/berryos-android/releases`，发现新版本弹窗提示；「设置 → 应用更新」可手动检查、查看版本与更新说明、下载 APK（进度条）、按 GitHub digest 校验 SHA-256 并调起系统安装器（未授权时引导到「安装未知应用」设置） | ✅ 已完成（单元测试 + 模拟器实测） |
| **图标**：全部 launcher 图标（自适应图标、单色主题层、mdpi–xxxhdpi PNG、round）与通知图标统一为 Berry IPA Runtime 同款 Berry 3 莓果线稿 | ✅ 已完成（模拟器桌面实测） |
| **默认分辨率 640×360（可编辑，运行中自动重启生效）**：新容器默认 640×360@60（与 1080p 同为 640×360dp 布局，客机像素少 9 倍，TCG 更流畅）；旧默认 1920×1080 的容器升级后自动迁移一次；预设按钮明确标注「1920×1080 横屏 / 1080×1920 竖屏」；QEMU 命令行注入所选 `opt/berry/display` 与 GUI 生产靴 `opt/berry/noktest=1` | ✅ 已完成（模拟器实测 640×360 连续翻页约 11 fps，960×540 约 5–6 fps，1080p 更低） |
| **分辨率可编辑**：运行配置页（创建向导）与设备页「性能与配置 → 显示」可选择 11 组内置分辨率（640×360 默认、960×540、1280×720、1280×800、1600×900、1920×1080、1024×768、800×600、2560×1440、1080×1920、480×1000，均 60Hz）或「自定义分辨率」输入 `宽x高[@Hz]`；按 BerryBoot 同款界检（每边 16–32768、宽度 32 对齐、显存 ≤ 64 MiB、刷新率 1–1000）；按容器保存，下次启动经 `opt/berry/display` 生效，运行中禁用 | ✅ 已完成（单元测试 + 模拟器实测） |
| **Prism 风格细节修复（0.3.6）**：所有大标题页面滚动时大标题区折叠进顶栏并淡入居中内联标题（nestedScroll 联动 LazyColumn / Grid / verticalScroll）；卡片间距统一 8dp 移动端密度、分组标题/页面节距对齐 FlClash（listSectionGap / infoSectionSpacing）；权限行去掉重复箭头（仅保留已授权勾/空圈） | ✅ 已完成 |
| **Prism 细节修复（0.3.7）**：统一分区规范 `PrismSpacing` / `PrismSection`（标题上 20dp、下 8dp、卡片紧跟标题，修复「自定义链接」与「版本」等分区间距不一致）；Live 顶栏胶囊文字改白、使用 `safeDrawing` 避开刘海/挖孔；`adjustResize` + `safeDrawing` 修复输入法弹出时输入面板/按钮跑到顶部、弹窗输入框被顶到刘海区域；Page 内容支持 `imePadding` | ✅ 已完成 |
| **iOS 下拉回弹交互（0.3.8）**：所有页面 / 向导滚动容器设置 `overscrollEffect = null`，移除 Android 12+ 拉伸变形与旧版底部发光遮罩；新增 `PrismBounceState` / `PrismBounceContainer`：仅在顶部向下拉时内容整体下移（阻尼递增、最大 96dp），向上越界不位移不发光，松手弹簧动画自动回位；LazyColumn / LazyGrid / verticalScroll 与顶部大标题折叠联动 | ✅ 已完成（模拟器实测下拉 264px 回位） |
| **Prism 设计语言体系重构（0.3.9）**：全局 `LocalOverscrollFactory` 实现**双向（顶+底）iOS 橡皮筋回弹**（`c=0.55` 可逆双射 + 临界阻尼弹簧 `stiffness=220, damping=1.0` + 撞边速度接力 + 短内容同源兜底，彻底修复无底弹与 Fling 卡死）；新建 `PrismMotion.kt` 统一 `INK / TINT / ELASTIC` 三态按压（修复 Modifier 顺序与暗色提亮 +20%）、触觉反馈与子控件仲裁；全线去静态卡片边框与阴影、HCT 明度校准与真 `MONOCHROME`；升级可拖拽 `PrismSwitch` / `PrismSegmented` / `PrismNavigationDock`（外侧裁剪投影、动态安全区）与 Scroll-Under 8 步渐变悬浮顶栏；全屏逐页修复隐形按钮、分辨率弹窗、设置色板与 Live 停止确认 | ✅ 已完成（单测 + 模拟器双向回弹/折叠/交互实测） |
| **Berry Design 体验与分级完善（0.3.10）**：修复点击按压被 `clickable` 消费吞掉的 Bug 并实现 **iOS 导航行按压驻留/返回后柔缓淡出**（`PrismNavHighlightStore`）；新增可拖拽底部抽屉 **`PrismSheet`**（顶 28dp 圆角、把手、向上橡皮筋越界、向下拖拽/快甩关闭，接入分辨率全部预设与容器操作菜单）；新增 **液态玻璃与模糊硬件自适应四档分级**（`AUTO / FULL / FROSTED / SOLID`，按 RAM / 低内存 / API / 省电自动定级）；修复权限授权重组导致重复列表项的 `inline fun Group` Bug；修复 `Rows.info` 标题/值双截断并精调高分屏中文排版密度；移除设置页参考声明脚注 | ✅ 已完成（单测 + 模拟器全项实测） |
| **大标题返回叠压热修（0.3.11）**：`PrismCollapseState` 接入 `rememberSaveable(Saver)` 持久化并与 `PageColumn` / `ContainersPage` / `ImagesPage` 滚动位置强同步，彻底修复滚到底部进入子页（如开源许可）再返回后大标题重新展开叠在内容上的问题 | ✅ 已完成（模拟器完整复现路径实测） |
| **Berry Design 统一页面转场规范（0.3.12）**：沉淀 `PrismMotion.pageTransitionSpec`（推入 +33.3% / 退让 -25% 视差滑移 + 220/180ms 淡入淡出 + zIndex 叠层）与 `siblingTransitionSpec`（同级 ±6% 方向微移），并封装 `PrismPageTransition`（内置 `SaveableStateHolder` + `LocalPrismScreenActive` 联动 iOS 导航行按压驻留/返回淡出），全面接入根路由栈、设备 7 个子页、开源许可 6 份协议文档、独立设置页、创建向导与 Dock Tab | ✅ 已完成（单测 + 模拟器全链路实测） |
| **TCG 流畅优化**：QEMU 多核显式 `tcg,thread=multi`；RFB 客户端按脏矩形行拷贝 Bitmap、复用像素缓冲（不再每帧分配 8MiB）、批量整数解码；Live 轮询 33ms→8ms；Live 胶囊显示实际 VNC 分辨率、横/竖屏与活动帧率，空闲不显示 0 fps | ✅ 已完成（模拟器实测） |
| 设备桥接（摄像头 / 麦克风 / 位置 / 传感器接入 guest） | 🚧 阶段 2，见 `docs/engine-plan.md` |

> 引擎现在随 APK 打包（约 73 MB debug 包）。启动过程：校验镜像 → 准备虚拟设备 → 分配内存与处理器 → 释放引擎文件（首次）→ 启动 QEMU。QEMU 输出写入 `files/berryos/logs/<id>.serial.log` 并实时回显到日志页；VNC 只监听 `127.0.0.1`。

## 界面预览

Prism / FlClash 风格全面迁移后在 Android 15 arm64 模拟器上的实际截图（新界面）：

| 容器主页（悬浮 Liquid Glass Dock + Prism 卡片） | 设置（四套配色 / 主色 / 液态玻璃） |
| --- | --- |
| ![home](docs/screenshots/prism-home.png) | ![settings](docs/screenshots/prism-settings.png) |

| 镜像库 | 下载标签页 |
| --- | --- |
| ![images](docs/screenshots/prism-images.png) | ![download](docs/screenshots/prism-download.png) |

| 设备详情（inset grouped 列表） | 性能与配置（横竖屏分辨率胶囊） |
| --- | --- |
| ![device](docs/screenshots/prism-device.png) | ![perf](docs/screenshots/prism-perf.png) |

旧版 Material 3 Expressive 截图（`home.png` / `setup.png` / `images.png` / `resolution.png` / `device.png` / `settings.png` 等）保留用于历史对照。

## 合规与第三方许可

APK 内含 QEMU 11.1.4（GPL-2.0）、EDK2/AAVMF/OVMF 固件（BSD-2-Clause-Patent）与 Termux 运行库（96 个包，许可各异）。完整声明见 [`THIRD-PARTY-NOTICES.md`](THIRD-PARTY-NOTICES.md)；许可证原文与组件清单在 `app/src/main/assets/licenses/`，应用内「设置 → 关于 → 开源许可」可查看并跳转上游源码。发布 APK 前请按 GPL-2.0 要求附上对应源码或书面提供承诺。

![licenses](docs/screenshots/licenses.png)


## 签名

`berryos-android` 使用统一的 Berry 私有发布密钥（别名 `berry-release`，`CN=Berry Android`，证书 SHA-256 `45f23f2ecbdb7b7829f25ac2d48763d67d1546b8f798f0a3843e84ff7a055a39`），debug 与 release 统一签名；keystore 不入库，只保存在本机 `~/.berry-keys/berry-android/` 与私有备份仓库 `miuiadmin/berry-android-signing`，构建时可用 `BERRY_KEYSTORE` / `BERRY_KEYSTORE_PASSWORD` / `BERRY_KEY_ALIAS` / `BERRY_KEY_PASSWORD` 覆盖。各 Android 项目的签名盘点与迁移说明见 [`docs/signing.md`](docs/signing.md)。

## 构建

需要：JDK 21、Android SDK Platform 37.1（`compileSdk { release(37) { minorApiLevel = 1 } }`）、Build-Tools 37.0.0。

引擎二进制与资源（约 190 MB，未入库）可用脚本重新取回（Termux 软件源）：

```bash
python3 tools/fetch-engine.py   # 需要 NDK 的 llvm-readelf（自动在 ~/android-sdk/ndk 下查找）
```

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
# local.properties: sdk.dir=/path/to/android-sdk
./gradlew :app:assembleDebug        # -> app/build/outputs/apk/debug/app-debug.apk (~73 MB)
./gradlew :app:testDebugUnitTest    # 镜像解析、数据盘、发布解析、更新解析单元测试
```

引擎资源目录（未入库）：`app/src/main/jniLibs/arm64-v8a/libberry-qemu-system-{aarch64,x86_64}.so`、`app/src/main/assets/engine/{VERSION,libs,firmware,share}`。

## 目录

```
app/src/main/kotlin/com/berry/osandroid/
  MainActivity.kt          入口、路由栈（Home 四标签 / 创建选择器 / 创建向导 / 设备页）、启动时自动更新弹窗、文件选择器
  SettingsActivity.kt      全屏设置页（兼容入口）
  data/ImageInspector.kt   纯 JVM 镜像解析（GPT、引导链、.berryver、SHA-256）
  data/ContainerStore.kt   容器模型、镜像库（images.json）、JSON 持久化、导入（复制 + 校验 + 入库）
  data/RemoteSources.kt    GitHub / GitLab Releases 解析与抓取、镜像直链
  data/DownloadManager.kt  应用级下载器（进度/速度/校验、保存到镜像库、清理、通知联动）
  data/AppUpdate.kt        GitHub 更新的解析/版本比较、自动检查、APK 下载校验与系统安装器调用
  data/DisplayMode.kt      分辨率解析/校验/内置组合（WxH[@Hz]，与 BerryBoot Geometry 同界）
  engine/BerryEngine.kt    启动状态机、QEMU 命令行构造、进程/串口日志/停止
  engine/EngineAssets.kt   首次启动释放内置引擎 libs / 固件 / share
  engine/RfbClient.kt      最小 RFB 3.8 客户端（Raw + DesktopSize、指针/键盘事件）
  data/DataDisk.kt         16 MiB FAT16 桌面数据盘生成（与 tools/core_data.py 同形）
  ui/Prism.kt              Prism 设计系统：四套配色风格、连续曲率形状、iOS 字号、动态取色 token
  ui/PrismOverscroll.kt    双向 iOS 橡皮筋 OverscrollEffect、临界阻尼回弹与短内容兜底协调器
  ui/PrismMotion.kt        INK / TINT / ELASTIC 按压微交互、弹簧常量表、触觉分级与嵌套仲裁
  ui/PrismUi.kt            Prism 组件：卡片、胶囊按钮、开关、选项、输入框、弹窗、进度、悬浮 Dock
  ui/Theme.kt              Prism 主题、语言与外观设置状态（动态取色 / 配色风格 / 主色 / 液态玻璃）
  ui/Kit.kt                Prism 页面骨架、inset grouped 分组列表、步骤条、对话框等
  ui/Glyph.kt              Material Symbols 图标封装
  ui/ContainersPage.kt     容器卡片网格 + 底部导航
  ui/ImagesPage.kt         镜像库列表（创建容器 / 占用保护 / 删除 / 导入）
  ui/CreateChooserPage.kt  新建容器来源选择（导入 / 镜像库 vs 在线 GitHub 镜像）
  ui/DownloadPage.kt       下载标签页（GitHub / GitLab / 自定义直链）
  ui/SetupPage.kt          导入进度 + 创建容器向导（校验、配置含分辨率、权限、主设备检查）
  ui/ResolutionGroup.kt    分辨率编辑：内置组合 + 自定义宽高对话框
  ui/DevicePage.kt         设备详情、日志、存储、关于、全屏显示
  ui/SettingsScreen.kt     设置页（外观、语言、权限、存储、引擎、应用更新、关于）
app/src/test/...            ImageInspector / DataDisk / RemoteSources / AppUpdate 单元测试
docs/ui-design.md           Prism / FlClash 风格界面设计说明
docs/engine-plan.md         启动引擎与设备桥接的分阶段方案
```

## 与 BerryOS 主仓库的关系

- 镜像格式由 BerryOS 工具链生成，见主仓库 `tools/mkimage`、`tools/mkfat.py`、`tools/mkcpio.py`、`tools/imgledger.py`。
- 桌面版启动参数来自 `tools/berry/src/qemu.rs`；本应用 `BerryEngine.qemuCommand` 与之同形（pflash 固件对 + raw 镜像挂 virtio + 串口日志）。
- 本仓库为公开仓库 <https://github.com/miuiadmin/berryos-android>（main 分支发版，APK 签名私钥不入库）。
