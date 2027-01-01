package com.berry.osandroid.engine

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import com.berry.osandroid.data.Container
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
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
 * Engine contract and (stage 1) orchestration for running a BerryOS raw image.
 *
 * This slice ships the honest state machine, the verification/prepare checks and
 * the exact QEMU argument list BerryOS uses on the desktop (tools/berry/src/qemu.rs).
 * The emulator binary itself is NOT bundled yet: [findEngineBinary] returns null on a
 * stock build, so "Start engine" fails with a clear message after the checks pass.
 * When the Android QEMU port is packaged into jniLibs (see docs/engine-plan.md),
 * the same code path launches it with [qemuCommand] and pipes its output into the log.
 */
class BerryEngine(private val ctx: Context) {
    private val _states = MutableStateFlow<Map<String, RuntimeState>>(emptyMap())
    val states: StateFlow<Map<String, RuntimeState>> = _states.asStateFlow()

    private val jobs = ConcurrentHashMap<String, Job>()

    fun stateOf(id: String): RuntimeState = _states.value[id] ?: RuntimeState()

    /** Names of the engine binaries looked up in the APK's native library directory. */
    fun engineBinaryName(c: Container): String =
        if (c.abi == "x86_64") "libberry-qemu-system-x86_64.so" else "libberry-qemu-system-aarch64.so"

    fun findEngineBinary(c: Container): File? {
        val dir = File(ctx.applicationInfo.nativeLibraryDir)
        val f = File(dir, engineBinaryName(c))
        return f.takeIf { it.isFile }
    }

    fun engineBundled(c: Container): Boolean = findEngineBinary(c) != null

    /**
     * QEMU command line for a BerryOS raw image, mirroring tools/berry/src/qemu.rs:
     * UEFI pflash pair + raw disk at virtio, headless serial for logs.
     * `fwDir` is where the ported engine keeps its firmware blobs.
     */
    fun qemuCommand(c: Container, fwDir: File, logFile: File): List<String> {
        val emu = engineBinaryName(c)
        val common = listOf(
            "-m", "${c.ramMiB}M",
            "-smp", "${c.cpus}",
            "-accel", "tcg,thread=multi",
            "-display", "none",
            "-monitor", "none",
            "-serial", "file:${logFile.absolutePath}",
            "-drive", "file=${c.imagePath},format=raw,if=virtio",
        )
        val machine = if (c.abi == "x86_64") {
            listOf(
                "-machine", "q35",
                "-cpu", "max",
                "-drive", "if=pflash,format=raw,readonly=on,file=${File(fwDir, "OVMF_CODE.fd").absolutePath}",
                "-drive", "if=pflash,format=raw,file=${File(fwDir, "OVMF_VARS.fd").absolutePath}",
            )
        } else {
            listOf(
                "-machine", "virt",
                "-cpu", "max",
                "-global", "virtio-mmio.force-legacy=false",
                "-drive", "if=pflash,format=raw,readonly=on,file=${File(fwDir, "AAVMF_CODE.fd").absolutePath}",
                "-drive", "if=pflash,format=raw,file=${File(fwDir, "AAVMF_VARS.fd").absolutePath}",
            )
        }
        return listOf(emu) + machine + common
    }

    fun start(scope: CoroutineScope, c: Container) {
        if (jobs[c.id]?.isActive == true) return
        jobs[c.id] = scope.launch { runStart(c) }
    }

    fun stop(id: String) {
        val job = jobs.remove(id)
        val prev = stateOf(id)
        if (job != null && job.isActive) {
            job.cancel()
            update(id) {
                it.copy(
                    stage = Stage.OFF,
                    steps = it.steps.map { s -> if (s.state == StepState.RUNNING) s.copy(state = StepState.PENDING) else s },
                    log = it.log + stamp("stopped by user"),
                    errorZh = null,
                    errorEn = null,
                )
            }
        } else if (prev.stage == Stage.FAILED || prev.stage == Stage.RUNNING || prev.stage == Stage.STOPPING) {
            update(id) { it.copy(stage = Stage.OFF, log = it.log + stamp("reset")) }
        }
    }

    fun forget(id: String) {
        jobs.remove(id)?.cancel()
        _states.value = _states.value - id
    }

    private suspend fun runStart(c: Container) {
        val steps = listOf(
            RuntimeStep("校验镜像完整性", "Verify image"),
            RuntimeStep("准备虚拟设备", "Prepare virtual devices"),
            RuntimeStep("分配内存与处理器", "Allocate memory and CPUs"),
            RuntimeStep("启动引擎", "Start engine"),
        )
        val started = System.currentTimeMillis()
        _states.value = _states.value + (c.id to RuntimeState(
            stage = Stage.VERIFYING,
            steps = steps.mark(0),
            log = listOf(stamp("start ${c.name} (${c.edition}, ${c.abi}, ${c.versionLabelSafe()})")),
            startedAt = started,
        ))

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
        delay(180)
        appendLog(c.id, stamp("image ok: ${c.sizeBytes} bytes sha256 ${c.sha256.take(16)}…"))
        stepDone(c.id, 0, System.currentTimeMillis() - t0)

        // Step 1 — look at the device interfaces the container will use.
        _states.value = _states.value + (c.id to stateOf(c.id).copy(stage = Stage.PREPARING, steps = stateOf(c.id).steps.mark(1)))
        val t1 = System.currentTimeMillis()
        val perms = listOf(
            "android.permission.CAMERA" to "camera",
            "android.permission.RECORD_AUDIO" to "microphone",
            "android.permission.ACCESS_FINE_LOCATION" to "location",
        ).map { (p, n) ->
            val granted = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
            "${n}=${if (granted) "granted" else "not granted"}"
        }
        delay(180)
        appendLog(c.id, stamp("device interfaces: ${perms.joinToString(" ")}"))
        stepDone(c.id, 1, System.currentTimeMillis() - t1)

        // Step 2 — host memory & CPU headroom, then build the exact command line.
        _states.value = _states.value + (c.id to stateOf(c.id).copy(stage = Stage.STARTING, steps = stateOf(c.id).steps.mark(2)))
        val t2 = System.currentTimeMillis()
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mem = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mem)
        val ramBytes = c.ramMiB.toLong() * 1024L * 1024L
        if (mem.availMem < ramBytes && mem.availMem < mem.totalMem / 2) {
            return fail(c, steps, 2, t2, "可用内存不足（需要 ${c.ramMiB} MiB）", "not enough free memory (${c.ramMiB} MiB requested)")
        }
        val fwDir = File(ctx.filesDir, "engine/firmware").also { it.mkdirs() }
        val serial = File(ctx.filesDir, "berryos/logs/${c.id}.serial.log").also { it.parentFile?.mkdirs() }
        val cmd = qemuCommand(c, fwDir, serial)
        delay(160)
        appendLog(c.id, stamp("$ ${cmd.joinToString(" ")}"))
        stepDone(c.id, 2, System.currentTimeMillis() - t2)

        // Step 3 — the engine binary.
        _states.value = _states.value + (c.id to stateOf(c.id).copy(stage = Stage.STARTING, steps = stateOf(c.id).steps.mark(3)))
        val t3 = System.currentTimeMillis()
        val bin = findEngineBinary(c)
        if (bin == null) {
            appendLog(c.id, stamp("engine binary not found: ${engineBinaryName(c)}"))
            appendLog(c.id, stamp("image verified and kept; UI is ready, the emulator port is the next milestone"))
            return fail(
                c, steps, 3, t3,
                "引擎内核尚未打包进本版本：镜像已通过校验并保存在设备上，界面与容器管理可用；下一步将 QEMU 引擎与设备桥接打包（见 docs/engine-plan.md）。",
                "The engine core is not bundled yet: the image passed verification and stays on this device. UI and container management work; bundling the QEMU engine and device bridges is the next milestone (see docs/engine-plan.md).",
            )
        }
        try {
            val proc = ProcessBuilder(cmd)
                .directory(fwDir)
                .redirectErrorStream(true)
                .start()
            stepDone(c.id, 3, System.currentTimeMillis() - t3)
            _states.value = _states.value + (c.id to stateOf(c.id).copy(stage = Stage.RUNNING))
            appendLog(c.id, stamp("engine process running"))
            withContext(Dispatchers.IO) {
                proc.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line -> appendLog(c.id, line) }
                }
            }
            val code = proc.waitFor()
            update(c.id) {
                it.copy(
                    stage = Stage.OFF,
                    log = it.log + stamp("engine exited with code $code"),
                )
            }
        } catch (e: Exception) {
            fail(c, steps, 3, t3, "无法启动引擎：${e.message ?: e.javaClass.simpleName}", "could not start the engine: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun fail(c: Container, steps: List<RuntimeStep>, index: Int, stepStart: Long, zh: String, en: String) {
        val elapsed = System.currentTimeMillis() - stepStart
        val next = steps.mapIndexed { i, s ->
            when {
                i == index -> s.copy(state = StepState.FAILED, ms = elapsed)
                i > index -> s
                else -> {
                    val cur = stateOf(c.id).steps.getOrNull(i) ?: s
                    if (cur.state == StepState.DONE) cur else cur.copy(state = StepState.DONE)
                }
            }
        }
        _states.value = _states.value + (c.id to stateOf(c.id).copy(
            stage = Stage.FAILED,
            steps = next,
            errorZh = zh,
            errorEn = en,
            log = stateOf(c.id).log + stamp("failed: $en"),
        ))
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

    private fun appendLog(id: String, line: String) {
        update(id) { it.copy(log = (it.log + line).takeLast(400)) }
    }

    private fun update(id: String, change: (RuntimeState) -> RuntimeState) {
        val cur = _states.value
        val st = cur[id] ?: RuntimeState()
        _states.value = cur + (id to change(st))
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