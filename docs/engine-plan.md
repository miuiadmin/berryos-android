# BerryOS Android 启动引擎与设备桥接方案

## 0. 一句话结论

要在 Android 手机上真正“启动” BerryOS 原始镜像，需要三件事同时到位：

1. **一个能在 Android 应用进程里运行 guest CPU 指令的引擎**（推荐内嵌 QEMU TCG 的 `qemu-system-aarch64` / `qemu-system-x86_64`，以 `lib*.so` 打包进 APK）；
2. **显示与输入**（把 guest 帧缓冲画到 Android Surface，并把触摸/键盘注入 guest）；
3. **设备桥接**（把 Android 的 Camera2 / AudioRecord / LocationManager / SensorManager 等权限与硬件，通过虚拟设备协议交给镜像里的 BerryOS 驱动）。

本版本（0.1.0）完成了第 0 阶段的全部外壳：界面、镜像导入/校验、容器管理、权限流程、启动状态机、QEMU 命令行构造与日志。下面说明为什么这么选，以及后面每一阶段的落点。

## 0.1 阶段 1 实况（2026-01-01 已完成）

在 Android 15 arm64 模拟器上，真实 `berryos-0.2.1-beta.23-desktop-arm64.img` 已通过本应用启动到桌面，并完成交互：

- **引擎**：Termux `qemu-system-aarch64-headless` 与 `qemu-system-x86_64` 11.1.4 的 aarch64 可执行文件放进 `jniLibs`（`libberry-qemu-system-*.so`，Android 只允许从只读 `nativeLibraryDir` 执行 ELF）；69 个 Termux 共享库（精确 SONAME 命名）、AAVMF/OVMF 固件与 `share/qemu` 首次启动从 assets 释放到 `files/berryos/engine/`，`LD_LIBRARY_PATH` 指向 `libs/`，`-L` 指向 `share/qemu/`。
- **设备与参数**：与 `tools/berry/src/qemu.rs` 对齐——`-machine virt -accel tcg -cpu cortex-a72`，pflash AAVMF 对，`qemu-xhci` + `usb-storage`（镜像 `snapshot=on`），`virtio-blk-device` 桌面数据盘，`virtio-tablet-device` / `virtio-keyboard-device`，`virtio-gpu-device` 先于 `ramfb`，`-fw_cfg opt/berry/demo-face=off` 与 `rtc=<epoch>`；VNC 只绑 `127.0.0.1:<display>`。
- **关键发现：桌面数据盘**。svcmgr 只有在 `BLK_OK`（存在有效块设备）时才把 fs / app / input 三枚 gift 完整交给 launcher；缺少数据盘时 launcher `input=0`，界面能画但任何点击都无效。应用现在为每个 arm64 容器自动生成 16 MiB FAT16 桌面数据盘（与 `tools/core_data.py` 的 `create(desktop=True)` 同形：MBR + LBA2048 FAT16，标签 BERRYDATA），放在 `files/berryos/data/<id>.data.img`，随容器持久化。有数据盘后串口出现 `vblk: MBR 1 partition…`、`BLK ok`、`LAUNCH v=1 … input=65545`。
- **显示与输入**：`RfbClient` 是最小 RFB 3.8 客户端（None 认证、32bpp little-endian RGB、Raw + DesktopSize），在 `Live` 页把帧缓冲画到 Compose Canvas；触摸映射到 virtio-tablet 绝对坐标（按下/移动/抬起），软键盘把字符/退格/回车/Esc 映射为 X11 keysym 发往 virtio-keyboard。输入写入放在单独写线程（Android 禁止主线程网络写）。
- **实测**：主页四图标与 Dock 正常显示；点“文件”打开 Files 应用并进入 apps 目录；点 Dock“终端”进入 `bsh>`；软键盘输入 `echo hi` 回车输出 `hi`；停止按钮杀掉 QEMU 进程并回到未运行状态。串口日志与 QEMU 输出实时进入应用日志页。
- **后台保活**：`BerryApplication` 持有进程级 `ContainerStore` / `BerryEngine`（引擎协程跑在自己的 `SupervisorJob` 作用域，不随 Activity 销毁取消）；QEMU 启动时拉起前台服务 `EngineService`（`foregroundServiceType=specialUse`，通知含“全部停止”动作）并持 `PARTIAL_WAKE_LOCK`；最后一个容器退出或通知“全部停止”后服务停止、WakeLock 释放。实测按 Home 回桌面 18 秒后 QEMU 进程仍在、通知仍在，从通知点“全部停止”QEMU/服务/WakeLock 全部清空。
- **x86_64 实测**：`core-preview-x86_64.img`（57 MiB）经 `-machine pc` + OVMF pflash + IDE（snapshot=on）；网络关闭默认 NIC 后用显式 e1000 netdev（开启用户态网络时）启动，8 秒进入 `BerryOS x86_64 | mini shell`；VNC 1280×800 正常显示，应用内软键盘输入 `help` 回车输出命令列表。默认内存 512 MiB（x86 也用 512 MiB）。
- **尚未完成**：音频、摄像头、传感器桥接（阶段 2，需 guest 驱动）；随包分发 QEMU/EDK2 时的许可证声明与源码获取说明；Termux 预编译二进制长期应改为自编译构建；x86_64 仅测了 `core-preview`（mini shell），`core-x86_64` 完整 shell 与带 `.data.img` 的 x86 桌面数据盘未测；没有旋转/手势菜单/性能浮层。

## 1. 不能只靠“打开权限”

Android 的运行时权限（`CAMERA`、`RECORD_AUDIO`、`ACCESS_FINE_LOCATION`…）控制的是**应用**能不能用某类系统 API，并不会凭空出现摄像头设备给 guest 用。要让镜像里的 BerryOS 用上摄像头，至少还需要：

- 应用内有一个 Android 侧桥接服务，调用 `Camera2` / `AudioRecord` / `LocationManager` 等把数据读出来；
- 一个 guest 能看见的虚拟设备（例如通过 `virtio-serial` 或自定义 virtio 设备暴露通道）；
- BerryOS 内核/用户态里有对应的驱动与系统调用路径去消费这个虚拟设备。

目前 BerryOS 的 ARM64 主线以 QEMU `virt` 形态为主，还没有面向手机摄像头的用户态驱动/API；QEMU `virt` 机器也没有摄像头设备。所以“镜像一装好、权限一开，系统就完整跑在上面”在现阶段不成立——权限只是第 0 步，桥接和 guest 驱动才是主体。这也是本应用把权限请求做成真实的运行时申请、但明确标注“还需要引擎与镜像内驱动”的原因。

## 2. 三条路线对比

### 路线 A（推荐）：内嵌 QEMU TCG 引擎

- **形态**：把为 Android `arm64-v8a` 交叉编译的 `qemu-system-aarch64` 与 `qemu-system-x86_64`（headless，TCG，可带 `-vnc` 或最小显示后端）以及 UEFI 固件（AAVMF_CODE/VARS、OVMF_CODE/VARS）打包进 APK 的 `jniLibs` 与 `assets`，由 `BerryEngine` 用与桌面版 `tools/berry/src/qemu.rs` 同形的参数启动。
- **优点**：
  - 镜像就是现有的 BerryOS 原始镜像，不改内核。
  - arm64 镜像可在 arm64 手机上跑，x86_64 镜像（`core-x86_64`、`core-preview-x86_64`、`diagnostics-x86_64`）也能跑（TCG 较慢）。
  - 桌面版 `tools/berry` 的 QEMU 参数、串口日志、VNC 协议都能直接复用；VNC 让 Android 端只需一个轻量 RFB 客户端即可显示画面与发送键鼠输入。
  - 安全边界清晰：一切在 guest 里，崩溃不影响手机。
- **代价**：
  - 需要把 QEMU 交叉编译成 Android 可用（glib/pixman 等依赖静态化或随包；Android 上 `exec` 应用私有二进制需放进 `nativeLibraryDir`，并以 `lib*.so` 命名）。
  - 性能是软件模拟：arm64 客户机由 TCG 翻译运行，启动比真机慢，桌面版可用（能跑 GUI/终端），长时间运行需要前台服务 + WakeLock + 温控/电量策略。
  - 显示延迟与触摸体验取决于显示通道（VNC over loopback 是最快的落地方式）。

### 路线 B：远程瘦客户端（远程 VNC）

- 应用不跑引擎，通过现有的 `tools/berry` 设备平台（VNC web / QEMU VNC）连接另一台电脑上的 BerryOS 实例。
- 优点是立刻可用、零引擎移植；缺点是离不开电脑，不是“手机上运行”。
- 可以作为后续附加模式（Live 页支持本地引擎 + 远程设备两种来源），但不是当前目标。

### 路线 C（长期）：Droidmony 式原生用户态运行时

- Droidmony 运行 HarmonyOS 的方式不是虚拟机：它把 HarmonyOS 的用户态进程直接跑在 arm64 Android 内核上，用一个 `runtime/`（syscall 过滤与翻译、binder、设备与网络桥接）和一组把 Android 硬件转成 HarmonyOS 设备节点的驱动替代“内核”。
- 对 BerryOS 而言，要做同类事情需要：
  - BerryOS arm64 用户态二进制与 Android 内核 ABI 的兼容层（系统调用翻译/过滤，BerryOS 现有 49 个已编号调用）；
  - 用 Android HAL / JNI / Binder 侧实现 BerryOS 的设备接口（块设备、显示、输入、网络、摄像头等）；
  - 一套在 Android 应用沙箱内管理 guest 进程与 rootfs（cpio 根文件系统）的容器层。
- 优点：没有 TCG 翻译开销，硬件接口可以做到很深的融合；缺点：工作量远大于路线 A，且需要 BerryOS 侧新增一条 Android 宿主目标分支。建议在路线 A 稳定之后再评估。

## 3. 路线 A 的分阶段计划

### 阶段 0（本版本已完成）

- Material 3 Expressive 界面：容器主页、设备页、导入/创建向手、设置页、全屏页。
- 镜像导入（复制到 `filesDir/berryos/images/`）、单遍流式解析：SHA-256、GPT、`BOOTAA64.EFI/BOOTX64.EFI`、`KERNEL.ELF`、`INITRD.BIN`、`ROOTFS.CPI`、`.berryver`（`ident|level n|vX.Y.Z`）。
- `ContainerStore` JSON 持久化（版本、架构、形态、内存、核数、加速、网络、时间戳）。
- `BerryEngine`：四步启动状态机、权限探测、宿主内存检查、QEMU 命令行构造、引擎二进制探测（`libberry-qemu-system-aarch64.so` / `libberry-qemu-system-x86_64.so`）、进程接入点与日志管道。当前二进制不存在时在“启动引擎”步骤如实失败并保留镜像。
- 权限请求：Camera / Microphone / Location 的 Android 运行时权限。
- 单元测试：`ImageInspector`（arm64/x86_64 识别、缺引导链拒绝、跨 4 MiB 分块边界的标记与 `.berryver` 识别）。

### 阶段 1：把引擎跑起来（显示 + 输入）

1. **交叉编译 QEMU**
   - 目标：`aarch64-linux-android`（API 31+），仅系统模式：`--target-list=aarch64-softmmu,x86_64-softmmu`，`--disable-werror --disable-docs --disable-tools --enable-vnc --disable-gtk --disable-sdl --disable-spice --disable-usb-redir --disable-curses --disable-brlapi --disable-opengl`（或按需裁剪）。
   - 产物以 `libberry-qemu-system-aarch64.so`、`libberry-qemu-system-x86_64.so` 放进 `app/src/main/jniLibs/arm64-v8a/`（与 `BerryEngine.engineBinaryName` 对应）。
   - 固件 `AAVMF_CODE.fd`、`AAVMF_VARS.fd`、`OVMF_CODE.fd`、`OVMF_VARS.fd` 放进 assets，首次启动释放到 `filesDir/berryos/engine/firmware/`（与 `qemuCommand` 的路径一致）。
2. **引擎进程**
   - `ProcessBuilder(cmd)` 启动；串口输出写到 `filesDir/berryos/logs/<id>.serial.log`，同时把关键行回填日志页。
   - 前台服务 + `PARTIAL_WAKE_LOCK`，通知栏显示“BerryOS 运行中”与停止按钮；应用退到后台不杀引擎。
3. **显示与输入**
   - QEMU 加 `-vnc 127.0.0.1:<port>`（Unix socket 或 loopback，仅本机可达）。
   - 应用内实现最小 RFB 3.8 客户端：握手（None 认证）→ FramebufferUpdateRequest → 解析 Raw/Tight 编码 → 画进 `SurfaceView`/Compose Canvas；指针/按键事件用 `PointerEvent` / `KeyEvent` 发回 QEMU。
   - 触摸映射：单指拖动 → 鼠标移动/点击，长按 → 右键，双指 → 滚轮；三指下滑 → 本地菜单（返回、停止、切换性能浮层）；全屏输入法桥接软键盘。
   - 可选：先用 x86_64 `core-preview` 镜像验证 VNC 画面（体积小、内含预览界面），再用 arm64 `desktop` 镜像验证完整桌面。
4. **生命周期与指标**
   - 轮询引擎进程与内存（`Debug.MemoryInfo` / `/proc`），显示运行时长、内存占用；停止时先发 QEMU monitor `quit`（需要 `-monitor unix:...` 或 QMP），超时再杀进程。
   - 温控/电量：低电量暂停提示、后台限速（可选）。

### 阶段 2：设备桥接（摄像头 / 麦克风 / 位置 / 传感器）

前置条件：BerryOS 镜像里存在消费这些虚拟设备的驱动。分两步走：

1. **Android 侧桥接服务**
   - 在应用进程里按需打开 `Camera2`（`ImageReader` YUV 帧）、`AudioRecord`（PCM 帧）、`LocationManager`、`SensorManager`。
   - 通过一个 virtio 串口设备（QEMU `-device virtio-serial-pci -chardev socket,...`）或共享内存通道，与 guest 约定一个小协议（帧头 + 类型 + 长度，控制命令与事件回传）。
2. **BerryOS 侧驱动**
   - 内核新增虚拟摄像头 / 音频 / 位置设备驱动（或在用户态 svcmgr 里做一个 bridge 客户端暴露给应用）；把帧缓冲/音频流交给现有图形与音频栈。
   - 摄像头分辨率/帧率由 Android 侧能力查询后协商；权限状态在 guest 请求时映射回 Android（如果用户未授权，桥接服务返回空流并触发应用内请求）。
3. **权限与隐私**
   - 每次容器启动后首次访问摄像头/麦克风/位置时再请求对应 Android 权限；状态栏隐私指示器正常显示；停止容器立即释放所有 Android 硬件句柄。
   - 应用权限只授予容器所需的最小集合；Manifest 只声明 CAMERA / RECORD_AUDIO / ACCESS_FINE_LOCATION，不申请后台定位、通讯录等无关权限。

### 阶段 3（可选）：原生运行时评估

只有当路线 A 的启动速度、功耗或硬件融合成为主要瓶颈时再启动。第一阶段可以只做“同一套容器/镜像抽象”下的另一后端（`BerryEngine` 接口已经隔离了启动命令与状态机，替换为原生运行时不需要改界面与容器数据）。

## 4. 在代码里的接口位置

- `engine/BerryEngine.kt`
  - `findEngineBinary(c)`：在 `applicationInfo.nativeLibraryDir` 查找 `libberry-qemu-system-aarch64.so` / `libberry-qemu-system-x86_64.so`。
  - `qemuCommand(c, fwDir, logFile)`：与 `tools/berry/src/qemu.rs` 同形的参数（`-machine virt`/`q35`、pflash 固件对、raw 镜像挂 `virtio`、串口日志）。
  - `runStart(c)`：四步状态机；第 4 步若找到二进制就走 `ProcessBuilder` 启动并把输出灌进日志，否则如实失败并说明下一步。
- 显示与输入：`ui/DevicePage.kt` 的 `LivePage` 是全屏承载点（当前为占位，阶段 1 在此接入 RFB framebuffer）。
- 权限：`ui/SetupPage.kt` / `ui/DevicePage.kt` / `ui/SettingsScreen.kt` 中的 `PermissionRow`、`DevicePermissionsGroup`。

## 5. 许可与致谢

- Droidmony 为 AGPL-3.0：本应用只参考其界面布局与交互形态，没有复用任何源码或资源。
- QEMU 为 GPL-2.0：打包进 APK 时需随附相应许可证文本与源码获取方式（阶段 1 执行时补充到应用“关于”页与仓库 `LICENSES/`）。
- UEFI 固件（edk2/AAVMF/OVMF）按其各自许可证随包分发。