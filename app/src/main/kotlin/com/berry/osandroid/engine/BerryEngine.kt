package com.berry.osandroid.engine

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import com.berry.osandroid.EngineService
import com.berry.osandroid.data.Container
import com.berry.osandroid.data.DataDisk
import com.berry.osandroid.data.DisplayModes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class Stage { OFF, VERIFYING, PREPARING, STARTING, RUNNING, STOPPING, FAILED }

enum class StepState { PENDING, RUNNING, DONE, FAILED }

data class RuntimeStep(
    val zh: String,
    val en: String,
    val state: StepState = StepState.PENDING,
    val ms: Long? = null,
)

data class RuntimeState(
    val stage: Stage = Stage.OFF,
    val steps: List<RuntimeStep> = emptyList(),
    val log: List<String> = emptyList(),
    val startedAt: Long? = null,
    val vncDisplay: Int? = null,
    val errorZh: String? = null,
    val errorEn: String? = null,
) {
    val busy: Boolean get() = stage == Stage.VERIFYING || stage == Stage.PREPARING || stage == Stage.STARTING || stage == Stage.STOPPING

    /** Index of the step currently running (or failed); when all are done, steps.size. */
    val activeStep: Int
        get() {
            val i = steps.indexOfFirst { it.state == StepState.RUNNING || it.state == StepState.FAILED }
            return if (i >= 0) i else steps.count { it.state == StepState.DONE }.coerceAtMost(steps.size)
        }

    val fraction: Float
        get() {
            if (steps.isEmpty()) return 0f
            val done = steps.count { it.state == StepState.DONE }
            val running = if (steps.any { it.state == StepState.RUNNING }) 0.5f else 0f
            return ((done + running) / steps.size).coerceIn(0f, 1f)
        }
}

/**
 * QEMU-TCG engine for BerryOS raw images on Android.
 *
 * The executables ship as jniLibs (`libberry-qemu-system-aarch64.so`, `libberry-qemu-system-x86_64.so`)
 * extracted by the package manager into the read-only nativeLibraryDir, which is the only place
 * Android lets an app exec from. Their Termux-built shared-library closure and firmware live in
 * assets and are extracted on first start by [EngineAssets]; `LD_LIBRARY_PATH` points QEMU at them.
 *
 * Command line mirrors BerryOS `tools/berry/src/qemu.rs` for arm64 (virt + AAVMF pflash, XHCI USB
 * storage with snapshot=on, virtio gpu before ramfb, virtio tablet/keyboard, fw_cfg demo-face/rtc)
 * and `docs/x86-shell-data.md` for x86_64 (pc + OVMF pflash, IDE disk). Display goes to a loopback
 * VNC server (`-vnc 127.0.0.1:<display>`) that the in-app RFB client renders on the Live page.
 */
class BerryEngine(private val ctx: Context) {
    private val _states = MutableStateFlow<Map<String, RuntimeState>>(emptyMap())
    val states: StateFlow<Map<String, RuntimeState>> = _states.asStateFlow()

    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val processes = ConcurrentHashMap<String, Process>()

    val assets = EngineAssets(ctx)

    fun stateOf(id: String): RuntimeState = _states.value[id] ?: RuntimeState()

    fun hasActiveWork(): Boolean = processes.isNotEmpty() || jobs.values.any { it.isActive }

    /** Names of the engine binaries looked up in the APK's native library directory. */
    fun engineBinaryName(c: Container): String =
        if (c.abi == "x86_64") "libberry-qemu-system-x86_64.so" else "libberry-qemu-system-aarch64.so"

    fun findEngineBinary(c: Container): File? {
        val dir = File(ctx.applicationInfo.nativeLibraryDir)
        val f = File(dir, engineBinaryName(c))
        return f.takeIf { it.isFile }
    }

    fun engineBundled(c: Container): Boolean = findEngineBinary(c) != null

    fun serialLogFile(id: String): File =
        File(ctx.filesDir, "berryos/logs/${id}.serial.log").also { it.parentFile?.mkdirs() }

    /**
     * QEMU command line for a BerryOS raw image. `vncDisplay` is the VNC display number
     * (loopback port 5900 + display). `-L` points at the extracted share/qemu directory.
     */
    fun qemuCommand(c: Container, assets: EngineAssets, logFile: File, vncDisplay: Int, dataDisk: File?): List<String> {
        // ProcessBuilder needs the absolute path into the read-only nativeLibraryDir; a bare name is not on PATH.
        val emu = File(ctx.applicationInfo.nativeLibraryDir, engineBinaryName(c)).absolutePath
        val display = DisplayModes.parse(c.displayMode) ?: DisplayModes.DEFAULT
        val ram = "${c.ramMiB}M"
        val vnc = "127.0.0.1:$vncDisplay"
        val fw = assets.firmwareDir
        val share = assets.shareDir.absolutePath
        return if (c.abi == "x86_64") {
            buildList {
                add(emu)
                addAll(
                    listOf(
                        "-machine", "pc",
                        "-accel", if (c.cpus > 1) "tcg,thread=multi" else "tcg",
                        "-m", ram,
                        "-smp", "${c.cpus}",
                        "-display", "none",
                        "-monitor", "none",
                        "-serial", "file:${logFile.absolutePath}",
                        "-vnc", vnc,
                        "-L", share,
                    ),
                )
                addAll(listOf("-nic", "none"))
                if (c.netUser) addAll(listOf("-netdev", "user,id=net0", "-device", "e1000,netdev=net0"))
                addAll(
                    listOf(
                        "-drive", "if=pflash,format=raw,readonly=on,file=${File(fw, "OVMF_CODE.fd").absolutePath}",
                        "-drive", "if=pflash,format=raw,file=${File(fw, "OVMF_VARS.fd").absolutePath}",
                        "-drive", "if=none,id=os,format=raw,snapshot=on,file=${c.imagePath}",
                        "-device", "ide-hd,bus=ide.0,unit=0,drive=os,bootindex=0",
                        "-fw_cfg", "name=opt/berry/display,string=$display",
                        "-fw_cfg", "name=opt/berry/noktest,string=1",
                        "-fw_cfg", "name=opt/berry/demo-face,string=off",
                        "-fw_cfg", "name=opt/berry/rtc,string=${System.currentTimeMillis() / 1000}",
                    ),
                )
            }
        } else {
            buildList {
                add(emu)
                addAll(
                    listOf(
                        "-machine", "virt",
                        "-accel", if (c.cpus > 1) "tcg,thread=multi" else "tcg",
                        "-cpu", "cortex-a72",
                        "-m", ram,
                        "-smp", "${c.cpus}",
                        "-display", "none",
                        "-monitor", "none",
                        "-serial", "file:${logFile.absolutePath}",
                        "-vnc", vnc,
                        "-L", share,
                        "-global", "virtio-mmio.force-legacy=false",
                    ),
                )
                addAll(listOf("-nic", "none"))
                if (c.netUser) addAll(listOf("-netdev", "user,id=net0", "-device", "virtio-net-device,netdev=net0"))
                addAll(
                    listOf(
                        "-drive", "if=pflash,format=raw,readonly=on,file=${File(fw, "AAVMF_CODE.fd").absolutePath}",
                        "-drive", "if=pflash,format=raw,file=${File(fw, "AAVMF_VARS.fd").absolutePath}",
                        "-drive", "if=none,id=bb,format=raw,snapshot=on,file=${c.imagePath}",
                        "-device", "qemu-xhci",
                        "-device", "usb-storage,drive=bb",
                    ),
                )
                if (dataDisk != null) {
                    addAll(
                        listOf(
                            "-drive", "if=none,id=dd,format=raw,file=${dataDisk.absolutePath},cache.writeback=off",
                            "-device", "virtio-blk-device,drive=dd",
                        ),
                    )
                }
                addAll(
                    listOf(
                        "-device", "virtio-tablet-device",
                        "-device", "virtio-keyboard-device",
                        "-device", "virtio-gpu-device",
                        "-device", "ramfb",
                        "-fw_cfg", "name=opt/berry/display,string=$display",
                        "-fw_cfg", "name=opt/berry/noktest,string=1",
                        "-fw_cfg", "name=opt/berry/demo-face,string=off",
                        "-fw_cfg", "name=opt/berry/rtc,string=${System.currentTimeMillis() / 1000}",
                    ),
                )
            }
        }
    }

    /**
     * Starts a container on the engine's own scope (not the activity's) so the VM keeps
     * running while the foreground [EngineService] holds the process.
     */
    fun start(c: Container) {
        if (jobs[c.id]?.isActive == true) return
        jobs[c.id] = engineScope.launch { runStart(c) }
    }

    /** Stops every running or starting container (notification action / app exit). */
    fun stopAll() {
        val running = processes.keys.toList()
        for (id in running) {
            processes.remove(id)?.let { runCatching { it.destroy() } }
            update(id) { it.copy(stage = Stage.STOPPING, log = it.log + stamp("stopping engine")) }
        }
        for (id in jobs.keys.filter { it !in running }) {
            jobs.remove(id)?.cancel()
            update(id) {
                it.copy(
                    stage = Stage.OFF,
                    vncDisplay = null,
                    steps = it.steps.map { s -> if (s.state == StepState.RUNNING) s.copy(state = StepState.PENDING) else s },
                    log = it.log + stamp("stopped by user"),
                    errorZh = null,
                    errorEn = null,
                )
            }
        }
        if (running.isEmpty()) EngineService.stopIfIdle(ctx)
    }

    fun stop(id: String) {
        val proc = processes.remove(id)
        if (proc != null) {
            update(id) { it.copy(stage = Stage.STOPPING, log = it.log + stamp("stopping engine")) }
            runCatching { proc.destroy() }
            return
        }
        val job = jobs.remove(id)
        if (job != null && job.isActive) job.cancel()
        val prev = stateOf(id)
        if (prev.stage != Stage.OFF) {
            update(id) {
                it.copy(
                    stage = Stage.OFF,
                    vncDisplay = null,
                    steps = it.steps.map { s -> if (s.state == StepState.RUNNING) s.copy(state = StepState.PENDING) else s },
                    log = it.log + stamp("stopped by user"),
                    errorZh = null,
                    errorEn = null,
                )
            }
        }
    }

    fun forget(id: String) {
        processes.remove(id)?.let { runCatching { it.destroy() } }
        jobs.remove(id)?.cancel()
        _states.update { it - id }
        if (processes.isEmpty()) EngineService.stopIfIdle(ctx)
    }

    private fun pickVncDisplay(): Int {
        for (i in 0 until 100) {
            val free = runCatching {
                ServerSocket().use { s ->
                    s.reuseAddress = true
                    s.bind(InetSocketAddress("127.0.0.1", 5900 + i))
                    true
                }
            }.getOrDefault(false)
            if (free) return i
        }
        return 0
    }

    private suspend fun runStart(c: Container) {
        val steps = listOf(
            RuntimeStep("校验镜像完整性", "Verify image"),
            RuntimeStep("准备虚拟设备", "Prepare virtual devices"),
            RuntimeStep("分配内存与处理器", "Allocate memory and CPUs"),
            RuntimeStep("准备引擎与固件", "Prepare engine and firmware"),
            RuntimeStep("启动引擎", "Start engine"),
        )
        val started = System.currentTimeMillis()
        _states.update {
            it + (c.id to RuntimeState(
                stage = Stage.VERIFYING,
                steps = steps.mark(0),
                log = listOf(stamp("start ${c.name} (${c.edition}, ${c.abi}, ${c.versionLabelSafe()})")),
                startedAt = started,
            ))
        }

        // Step 0 — verify the image on disk.
        val t0 = System.currentTimeMillis()
        val image = File(c.imagePath)
        val verifyError: Pair<String, String>? = when {
            !image.isFile -> "镜像文件已丢失" to "image file is missing"
            !c.valid -> "镜像缺少引导链文件" to "image is missing boot-chain files"
            image.length() != c.sizeBytes -> "镜像大小与导入时不一致" to "image size changed since import"
            else -> null
        }
        if (verifyError != null) return fail(c, steps, 0, t0, verifyError.first, verifyError.second)
        delay(120)
        appendLog(c.id, stamp("image ok: ${c.sizeBytes} bytes sha256 ${c.sha256.take(16)}…"))
        stepDone(c.id, 0, System.currentTimeMillis() - t0)

        // Step 1 — look at the device interfaces the container will use.
        _states.update { it + (c.id to stateOf(c.id).copy(stage = Stage.PREPARING, steps = stateOf(c.id).steps.mark(1))) }
        val t1 = System.currentTimeMillis()
        val perms = listOf(
            "android.permission.CAMERA" to "camera",
            "android.permission.RECORD_AUDIO" to "microphone",
            "android.permission.ACCESS_FINE_LOCATION" to "location",
        ).map { (p, n) ->
            val granted = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
            "${n}=${if (granted) "granted" else "not granted"}"
        }
        delay(120)
        appendLog(c.id, stamp("device interfaces: ${perms.joinToString(" ")}"))
        stepDone(c.id, 1, System.currentTimeMillis() - t1)

        // Step 2 — host memory & CPU headroom, then build the exact command line.
        _states.update { it + (c.id to stateOf(c.id).copy(stage = Stage.STARTING, steps = stateOf(c.id).steps.mark(2))) }
        val t2 = System.currentTimeMillis()
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mem = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mem)
        val ramBytes = c.ramMiB.toLong() * 1024L * 1024L
        if (mem.availMem < ramBytes && mem.availMem < mem.totalMem / 2) {
            return fail(c, steps, 2, t2, "可用内存不足（需要 ${c.ramMiB} MiB）", "not enough free memory (${c.ramMiB} MiB requested)")
        }
        val logFile = serialLogFile(c.id)
        val vncDisplay = pickVncDisplay()
        val dataDisk = if (c.abi == "x86_64") null else DataDisk.ensure(ctx, c.id)
        if (dataDisk != null) appendLog(c.id, stamp("data disk ready: ${dataDisk.absolutePath} (${DataDisk.MIB} MiB FAT16)"))
        val cmd = qemuCommand(c, assets, logFile, vncDisplay, dataDisk)
        delay(100)
        appendLog(c.id, stamp("$ ${cmd.joinToString(" ")}"))
        stepDone(c.id, 2, System.currentTimeMillis() - t2)

        // Step 3 — extract the bundled engine payload (first run only).
        _states.update { it + (c.id to stateOf(c.id).copy(stage = Stage.STARTING, steps = stateOf(c.id).steps.mark(3))) }
        val t3 = System.currentTimeMillis()
        try {
            assets.ensureExtracted { count, name ->
                if (count > 0 && (count % 25 == 0 || name.endsWith(".fd"))) {
                    appendLog(c.id, stamp("extract engine files: $count ($name)"))
                }
            }
        } catch (e: Exception) {
            return fail(c, steps, 3, t3, "释放引擎文件失败：${e.message ?: e.javaClass.simpleName}", "could not extract engine files: ${e.message ?: e.javaClass.simpleName}")
        }
        appendLog(c.id, stamp("engine files ready: ${assets.root.absolutePath}"))
        stepDone(c.id, 3, System.currentTimeMillis() - t3)

        // Step 4 — launch QEMU.
        _states.update { it + (c.id to stateOf(c.id).copy(stage = Stage.STARTING, steps = stateOf(c.id).steps.mark(4))) }
        val t4 = System.currentTimeMillis()
        if (findEngineBinary(c) == null) {
            return fail(
                c, steps, 4, t4,
                "引擎二进制缺失：${engineBinaryName(c)}",
                "engine binary missing: ${engineBinaryName(c)}",
            )
        }
        try {
            val pb = ProcessBuilder(cmd)
                .directory(assets.root)
                .redirectErrorStream(true)
            pb.environment()["LD_LIBRARY_PATH"] = assets.libsDir.absolutePath
            pb.environment()["HOME"] = ctx.filesDir.absolutePath
            pb.environment()["TMPDIR"] = ctx.cacheDir.absolutePath
            val proc = pb.start()
            processes[c.id] = proc
            if (processes.isNotEmpty()) runCatching { EngineService.start(ctx) }
            if (!currentCoroutineContext().isActive) {
                runCatching { proc.destroy() }
                processes.remove(c.id)
                return
            }
            stepDone(c.id, 4, System.currentTimeMillis() - t4)
            update(c.id) {
                it.copy(
                    stage = Stage.RUNNING,
                    vncDisplay = 5900 + vncDisplay,
                    steps = it.steps.map { s -> if (s.state == StepState.RUNNING || s.state == StepState.PENDING) s.copy(state = StepState.DONE) else s },
                )
            }
            appendLog(c.id, stamp("engine running, VNC 127.0.0.1:${5900 + vncDisplay}, serial ${logFile.absolutePath}"))
            coroutineScope {
                val outJob = launch(Dispatchers.IO) {
                    runCatching {
                        proc.inputStream.bufferedReader().useLines { lines ->
                            lines.forEach { line ->
                                if (line.isNotBlank()) appendLog(c.id, "qemu: ${line.take(240)}")
                            }
                        }
                    }
                }
                val serialJob = launch(Dispatchers.IO) { tailSerial(c.id, logFile) }
                val code = withContext(Dispatchers.IO) { proc.waitFor() }
                outJob.cancel()
                serialJob.cancel()
                processes.remove(c.id)
                update(c.id) {
                    it.copy(
                        stage = Stage.OFF,
                        vncDisplay = null,
                        log = it.log + stamp("engine exited with code $code"),
                    )
                }
                if (processes.isEmpty()) EngineService.stopIfIdle(ctx)
            }
        } catch (e: Exception) {
            fail(c, steps, 4, t4, "无法启动引擎：${e.message ?: e.javaClass.simpleName}", "could not start the engine: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /** Follows the QEMU serial log file and mirrors guest console lines into the in-app log. */
    private suspend fun tailSerial(id: String, file: File) {
        var offset = 0L
        val pending = StringBuilder()
        while (currentCoroutineContext().isActive) {
            val text = runCatching {
                if (!file.isFile) return@runCatching null
                val len = file.length()
                if (len <= offset) return@runCatching null
                RandomAccessFile(file, "r").use { raf ->
                    raf.seek(offset)
                    val buf = ByteArray((len - offset).coerceAtMost(65536).toInt())
                    val n = raf.read(buf)
                    if (n > 0) {
                        offset += n
                        String(buf, 0, n, Charsets.UTF_8)
                    } else null
                }
            }.getOrNull()
            if (text != null) {
                pending.append(text)
                val parts = pending.toString().split("\n")
                val complete = parts.dropLast(1)
                pending.setLength(0)
                pending.append(parts.last())
                val lines = complete
                    .map { it.trimEnd('\r').trim() }
                    .filter { it.isNotEmpty() }
                    .map { "serial: ${it.take(240)}" }
                if (lines.isNotEmpty()) appendLogs(id, lines)
            }
            delay(350)
        }
    }

    private fun fail(c: Container, steps: List<RuntimeStep>, index: Int, stepStart: Long, zh: String, en: String) {
        val elapsed = System.currentTimeMillis() - stepStart
        val next = stateOf(c.id).steps.ifEmpty { steps }.mapIndexed { i, s ->
            when {
                i == index -> s.copy(state = StepState.FAILED, ms = elapsed)
                i > index -> s.copy(state = StepState.PENDING, ms = null)
                else -> if (s.state == StepState.DONE) s else s.copy(state = StepState.DONE)
            }
        }
        update(c.id) {
            it.copy(
                stage = Stage.FAILED,
                vncDisplay = null,
                steps = next,
                errorZh = zh,
                errorEn = en,
                log = it.log + stamp("failed: $en"),
            )
        }
    }

    private fun stepDone(id: String, index: Int, ms: Long) {
        update(id) { st ->
            st.copy(steps = st.steps.mapIndexed { i, s ->
                when {
                    i == index -> s.copy(state = StepState.DONE, ms = ms)
                    i == index + 1 -> s.copy(state = StepState.RUNNING)
                    else -> s
                }
            })
        }
    }

    private fun appendLog(id: String, line: String) = appendLogs(id, listOf(line))

    private fun appendLogs(id: String, lines: List<String>) {
        update(id) { it.copy(log = (it.log + lines).takeLast(500)) }
    }

    private fun update(id: String, change: (RuntimeState) -> RuntimeState) {
        _states.update { cur -> cur + (id to change(cur[id] ?: RuntimeState())) }
    }

    private fun List<RuntimeStep>.mark(index: Int): List<RuntimeStep> = mapIndexed { i, s ->
        when {
            i < index -> s.copy(state = StepState.DONE)
            i == index -> s.copy(state = StepState.RUNNING)
            else -> s
        }
    }

    private fun stamp(msg: String): String =
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date()) + " " + msg

    private fun Container.versionLabelSafe(): String = semver?.let { "v$it" } ?: "unknown"
}
