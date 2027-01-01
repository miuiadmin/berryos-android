# BerryOS for Android

在 Android 手机上导入、校验、管理并（引擎接入后）运行 BerryOS 原始镜像（`.img`）的客户端与模拟器外壳。界面采用 Material 3 Expressive（Compose），布局形态参考 Droidmony，但未复用其代码（Droidmony 为 AGPL-3.0，本项目独立实现）。

## 现在能做什么

| 能力 | 状态 |
| --- | --- |
| Material 3 Expressive 界面：容器列表卡片、设备详情、设置全屏页、中英文切换、动态取色、深浅色 | ✅ 已完成 |
| 从系统文件选择器导入 `.img` 后复制到应用私有目录，并计算 SHA-256 | ✅ 已完成 |
| 镜像校验与识别：GPT 分区表、`BOOTAA64.EFI` / `BOOTX64.EFI`、`KERNEL.ELF`、`INITRD.BIN`、`ROOTFS.CPI`、`.berryver` 中的构建标识 / 平台等级 / 版本号，推断架构与形态（desktop / core / preview / diagnostics…） | ✅ 已完成 |
| 容器持久化（JSON）、命名、内存 / CPU 核数 / 用户态网络配置、删除 | ✅ 已完成 |
| 启动流程状态机：校验镜像 → 准备虚拟设备（读取 Android 权限）→ 分配内存与 CPU → 启动引擎；生成与桌面版 `tools/berry` 同形的 QEMU 命令行并写入日志 | ✅ 逻辑完成 |
| 日志页（步骤耗时 + 引擎输出，可复制）、存储/镜像信息页、关于页、全屏显示页（未运行/未就绪状态，引擎接入后接真实帧缓冲） | ✅ 已完成 |
| 设备权限流程（Camera / Microphone / Location 运行时权限） | ✅ 请求流程完成 |
| **真正启动镜像**（QEMU 引擎二进制 + 固件 + 显示/输入 + 设备桥接） | 🚧 下一里程碑，见 `docs/engine-plan.md` |

> 说明：在引擎打包进 APK 之前，按“启动”会完整跑完校验与准备步骤，然后如实停在“引擎内核尚未打包”并说明原因，不会伪造启动画面。镜像本身保留在设备上，随时可以重试。

## 界面预览

在 Android 15 模拟器（arm64）上实际运行的截图：

| 容器主页（中文） | 导入后的创建容器向导 |
| --- | --- |
| ![home](docs/screenshots/home-zh.png) | ![setup](docs/screenshots/setup.png) |

| 设备详情 | 启动步骤与如实失败状态 |
| --- | --- |
| ![device](docs/screenshots/device.png) | ![failed](docs/screenshots/failed.png) |

| 设置（深色 + 动态取色） |
| --- |
| ![settings](docs/screenshots/settings-dark.png) |

## 构建

需要：JDK 21、Android SDK Platform 37.1（`compileSdk { release(37) { minorApiLevel = 1 } }`）、Build-Tools 37.0.0。

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
# local.properties: sdk.dir=/path/to/android-sdk
./gradlew :app:assembleDebug        # -> app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest    # 镜像解析单元测试
```

## 目录

```
app/src/main/kotlin/com/berry/osandroid/
  MainActivity.kt          入口、路由栈、文件选择器
  SettingsActivity.kt      全屏设置页
  data/ImageInspector.kt   纯 JVM 镜像解析（GPT、引导链、.berryver、SHA-256）
  data/ContainerStore.kt   容器模型、JSON 持久化、导入（复制 + 校验）
  engine/BerryEngine.kt    启动状态机、QEMU 命令行构造、引擎二进制探测与进程接入点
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