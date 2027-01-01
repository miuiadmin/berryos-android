# BerryOS for Android

在 Android 手机上导入、校验、管理并真正运行 BerryOS 原始镜像（`.img`）的客户端与内嵌 QEMU 模拟器。界面完全采用 Droidmony 的 Material 3 Expressive 设计系统（默认 shapes/typography、Emphasized 字形、SegmentedListItem 分组行、36dp 卡片、ShortNavigationBar 双标签、分步向导、Material Symbols 图标）；Droidmony 为 AGPL-3.0，本项目独立实现并保留其版权声明。

## 现在能做什么

| 能力 | 状态 |
| --- | --- |
| Material 3 Expressive 界面：容器列表卡片、设备详情、设置全屏页、中英文切换、动态取色、深浅色 | ✅ 已完成 |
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
| 设备桥接（摄像头 / 麦克风 / 位置 / 传感器接入 guest） | 🚧 阶段 2，见 `docs/engine-plan.md` |

> 引擎现在随 APK 打包（约 73 MB debug 包）。启动过程：校验镜像 → 准备虚拟设备 → 分配内存与处理器 → 释放引擎文件（首次）→ 启动 QEMU。QEMU 输出写入 `files/berryos/logs/<id>.serial.log` 并实时回显到日志页；VNC 只监听 `127.0.0.1`。

## 界面预览

在 Android 15 模拟器（arm64）上实际运行的截图：

| 容器主页（卡片 / FAB / ShortNavigationBar） | 导入与创建向导（6 步，波浪进度条） |
| --- | --- |
| ![home](docs/screenshots/home.png) | ![setup](docs/screenshots/setup.png) |

| 设备详情（状态卡 + 分组圆角列表） | 设置标签页（连接式选项 + 开关） |
| --- | --- |
| ![device](docs/screenshots/device.png) | ![settings](docs/screenshots/settings.png) |

| 下载标签页（GitHub / GitLab / 直链，一键下载） | 下载进度（速度 · 剩余时间 · 可取消） |
| --- | --- |
| ![download](docs/screenshots/download.png) | ![download progress](docs/screenshots/download-progress.png) |

真机式的实时画面上：内嵌 QEMU 启动真实 `berryos-0.2.1-beta.23-desktop-arm64.img`（Android 15 arm64 模拟器实测）：

| BerryOS 桌面（应用内实时画面） | 点开“文件”应用 |
| --- | --- |
| ![live desktop](docs/screenshots/live-desktop.png) | ![live files](docs/screenshots/live-files.png) |

| 打开“终端”并用应用内软键盘输入 `echo hi` | x86_64 `core-preview` 镜像（mini shell，软键盘输入 `help`） |
| --- | --- |
| ![live terminal](docs/screenshots/live-terminal.png) | ![live x86](docs/screenshots/live-x86-preview.png) |

## 合规与第三方许可

APK 内含 QEMU 11.1.4（GPL-2.0）、EDK2/AAVMF/OVMF 固件（BSD-2-Clause-Patent）与 Termux 运行库（96 个包，许可各异）。完整声明见 [`THIRD-PARTY-NOTICES.md`](THIRD-PARTY-NOTICES.md)；许可证原文与组件清单在 `app/src/main/assets/licenses/`，应用内「设置 → 关于 → 开源许可」可查看并跳转上游源码。发布 APK 前请按 GPL-2.0 要求附上对应源码或书面提供承诺。

![licenses](docs/screenshots/licenses.png)


## 签名

`berryos-android` 使用统一发布密钥 `keystore/berry-release.p12`（与 `berry-ipa-runtime` 相同，别名 `berry-release`，证书 SHA-256 `1b994e58a033fc62c50255f542b56018afa41cad4acc7e1be4e6e668852d368f`），debug 与 release 统一签名。各 Android 项目的签名盘点与统一/迁移说明见 [`docs/signing.md`](docs/signing.md)。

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
./gradlew :app:testDebugUnitTest    # 镜像解析 + 数据盘单元测试
```

引擎资源目录（未入库）：`app/src/main/jniLibs/arm64-v8a/libberry-qemu-system-{aarch64,x86_64}.so`、`app/src/main/assets/engine/{VERSION,libs,firmware,share}`。

## 目录

```
app/src/main/kotlin/com/berry/osandroid/
  MainActivity.kt          入口、路由栈、文件选择器
  SettingsActivity.kt      全屏设置页
  data/ImageInspector.kt   纯 JVM 镜像解析（GPT、引导链、.berryver、SHA-256）
  data/ContainerStore.kt   容器模型、JSON 持久化、导入（复制 + 校验）
  engine/BerryEngine.kt    启动状态机、QEMU 命令行构造、进程/串口日志/停止
  engine/EngineAssets.kt   首次启动释放内置引擎 libs / 固件 / share
  engine/RfbClient.kt      最小 RFB 3.8 客户端（Raw + DesktopSize、指针/键盘事件）
  data/DataDisk.kt         16 MiB FAT16 桌面数据盘生成（与 tools/core_data.py 同形）
  ui/Theme.kt              Material 3 Expressive 主题、语言与设置状态
  ui/Kit.kt                页面骨架、分组列表、步骤条、对话框等组件
  ui/Glyph.kt              Canvas 绘制的 24×24 线性图标
  ui/ContainersPage.kt     容器卡片网格 + ShortNavigationBar
  ui/SetupPage.kt          导入进度 + 创建容器向导（校验、配置、权限、主设备检查）
  ui/DevicePage.kt         设备详情、日志、存储、关于、全屏显示
  ui/SettingsScreen.kt     设置页
app/src/test/...            ImageInspector 单元测试
docs/ui-design.md           界面设计说明（对标 Droidmony 的布局学习笔记）
docs/engine-plan.md         启动引擎与设备桥接的分阶段方案
```

## 与 BerryOS 主仓库的关系

- 镜像格式由 BerryOS 工具链生成，见主仓库 `tools/mkimage`、`tools/mkfat.py`、`tools/mkcpio.py`、`tools/imgledger.py`。
- 桌面版启动参数来自 `tools/berry/src/qemu.rs`；本应用 `BerryEngine.qemuCommand` 与之同形（pflash 固件对 + raw 镜像挂 virtio + 串口日志）。
- 本仓库目前是独立本地项目，尚未推送到 GitHub。