package com.berry.osandroid

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import com.berry.osandroid.data.Container
import com.berry.osandroid.data.ContainerStore
import com.berry.osandroid.data.DownloadManager
import com.berry.osandroid.data.ImageEntry
import com.berry.osandroid.data.PendingImport
import com.berry.osandroid.data.UpdateManager
import com.berry.osandroid.engine.BerryEngine
import com.berry.osandroid.ui.AppState
import com.berry.osandroid.ui.BerryTheme
import com.berry.osandroid.ui.ContainersPage
import com.berry.osandroid.ui.CreateChooserPage
import com.berry.osandroid.ui.DevicePage
import com.berry.osandroid.ui.DownloadPage
import com.berry.osandroid.ui.ImagesPage
import com.berry.osandroid.ui.ImportSetupPage
import com.berry.osandroid.ui.L
import com.berry.osandroid.ui.SettingsScreen
import com.berry.osandroid.ui.Sign
import com.berry.osandroid.ui.appVersionName
import java.io.File

sealed interface Route {
    data object Home : Route
    data class Import(val uri: Uri, val displayName: String) : Route
    data class ImageSetup(val imageId: String) : Route
    data class DownloadSetup(val downloadId: String) : Route
    data object CreateChooser : Route
    data class Device(val id: String, val page: String = "") : Route
}

/** A key [rememberSaveableStateHolder] can store in the saved instance state (plain strings only). */
private fun Route.stateKey(): String = when (this) {
    Route.Home -> "home"
    is Route.Import -> "import:$uri"
    is Route.ImageSetup -> "image-setup:$imageId"
    is Route.DownloadSetup -> "download-setup:$downloadId"
    Route.CreateChooser -> "create"
    is Route.Device -> "device:$id" + if (page.isNotEmpty()) "/$page" else ""
}

class MainActivity : ComponentActivity() {
    private lateinit var store: ContainerStore
    private lateinit var engine: BerryEngine
    private lateinit var downloads: DownloadManager
    private lateinit var updates: UpdateManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppState.load(this)
        val app = application as BerryApplication
        store = app.store
        engine = app.engine
        downloads = app.downloads
        updates = app.updates

        setContent {
            BerryTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
                    BerryApp()
                }
            }
        }
    }

    private fun displayNameOf(uri: Uri): String {
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (i >= 0 && !c.isNull(i)) return c.getString(i)
                }
            }
        }
        return uri.lastPathSegment ?: "image.img"
    }

    @Composable
    private fun BerryApp() {
        val ctx = LocalContext.current
        val containers by store.containers.collectAsState()
        val images by store.images.collectAsState()
        val updateInfo by updates.info.collectAsState()
        val stack = remember { mutableStateListOf<Route>(Route.Home) }
        var tab by rememberSaveable { mutableIntStateOf(0) }
        var showUpdateDialog by remember { mutableStateOf(false) }
        // One saved-state bucket per route: Home keeps its scroll and tab state across pushes, and
        // a popped route is forgotten so it starts anew next time.
        val hold = rememberSaveableStateHolder()
        val push: (Route) -> Unit = { r -> if (stack.lastOrNull() != r) stack.add(r) }
        val pop: () -> Unit = {
            if (stack.size > 1) {
                hold.removeState(stack.last().stateKey())
                stack.removeAt(stack.lastIndex)
            }
        }

        // Automatic update check against GitHub on every launch; surfaces a dialog when a newer APK exists.
        LaunchedEffect(Unit) { updates.autoCheck() }
        val availableRelease = updateInfo.available
        LaunchedEffect(availableRelease?.version) {
            if (availableRelease != null) showUpdateDialog = true
        }
        if (showUpdateDialog && availableRelease != null) {
            AlertDialog(
                onDismissRequest = { showUpdateDialog = false },
                icon = { Sign(R.drawable.ic_download) },
                title = { Text(L.z("发现新版本 v${availableRelease.version}", "Update v${availableRelease.version} available")) },
                text = {
                    val current = updateInfo.currentVersion.ifBlank { appVersionName(ctx) }
                    val notes = availableRelease.notes.take(600).trim()
                    Text(
                        buildString {
                            append(L.z("当前版本 v$current，GitHub 上已有 v${availableRelease.version}。", "Installed v$current; v${availableRelease.version} is available on GitHub."))
                            if (notes.isNotEmpty()) append("\n\n").append(notes)
                            append("\n\n").append(L.z("下载进度可在「设置 → 应用更新」中查看。", "Download progress is shown in Settings → App updates."))
                        },
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showUpdateDialog = false
                            updates.downloadAndInstall()
                        },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(L.z("下载并安装", "Download and install")) }
                },
                dismissButton = {
                    TextButton(onClick = { showUpdateDialog = false }, shapes = ButtonDefaults.shapes()) {
                        Text(L.z("稍后", "Later"))
                    }
                },
            )
        }

        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                runCatching {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                push(Route.Import(uri, displayNameOf(uri)))
            }
        }

        // A pushed page takes back first; inside other tabs, back returns to the Containers tab.
        BackHandler(enabled = stack.size > 1) { pop() }
        BackHandler(enabled = stack.size == 1 && tab != 0) { tab = 0 }

        // After a wizard creates a container: drop the wizard (and the transient create chooser if
        // it is right underneath) and open the new device page.
        val finishSetup: (Container) -> Unit = { c ->
            pop()
            if (stack.lastOrNull() is Route.CreateChooser) pop()
            push(Route.Device(c.id))
        }

        val startContainer: (Container) -> Unit = { c ->
            engine.start(c)
            store.update(c.id) { it.copy(lastStartedAt = System.currentTimeMillis()) }
        }
        val stopContainer: (Container) -> Unit = { c -> engine.stop(c.id) }

        // The same page transition as Droidmony: the new page slides in from the end of the stack,
        // the old one slips out the other way while both fade.
        val m = MaterialTheme.motionScheme
        val space = m.defaultSpatialSpec<IntOffset>()
        val fade = m.defaultEffectsSpec<Float>()
        AnimatedContent(
            stack.toList(),
            Modifier.fillMaxSize(),
            transitionSpec = {
                val d = if (targetState.size >= initialState.size) 1 else -1
                (slideInHorizontally(space) { d * it / 4 } + fadeIn(fade)) togetherWith
                    (slideOutHorizontally(space) { -d * it / 4 } + fadeOut(fade))
            },
            contentKey = { it.last().stateKey() },
            label = "route",
        ) { st ->
            val route = st.last()
            hold.SaveableStateProvider(route.stateKey()) {
                when (route) {
                    Route.Home -> Tabs(
                        tab = tab,
                        setTab = { tab = it },
                        containers = containers,
                        images = images,
                        store = store,
                        engine = engine,
                        downloads = downloads,
                        onImportLocal = { picker.launch(arrayOf("*/*")) },
                        onNewContainer = { push(Route.CreateChooser) },
                        onOpen = { c -> push(Route.Device(c.id)) },
                        onShow = { c -> push(Route.Device(c.id, "live")) },
                        onReview = { id -> push(Route.DownloadSetup(id)) },
                        onOpenImage = { id -> push(Route.ImageSetup(id)) },
                        startContainer = startContainer,
                        stopContainer = stopContainer,
                    )
                    Route.CreateChooser -> CreateChooserPage(
                        images = images,
                        store = store,
                        downloads = downloads,
                        onBack = pop,
                        onImport = {
                            pop()
                            picker.launch(arrayOf("*/*"))
                        },
                        onCreate = { entry -> push(Route.ImageSetup(entry.id)) },
                        onReviewDownload = { id -> push(Route.DownloadSetup(id)) },
                        onOnlinePage = {
                            pop()
                            tab = 2
                        },
                    )
                    is Route.Import -> ImportSetupPage(
                        uri = route.uri,
                        displayName = route.displayName,
                        store = store,
                        engine = engine,
                        onCancel = pop,
                        onCreated = finishSetup,
                    )
                    is Route.ImageSetup -> {
                        val entry = images.firstOrNull { it.id == route.imageId }
                        if (entry == null) {
                            LaunchedEffect(route.imageId) { if (stack.lastOrNull() == route) pop() }
                        } else {
                            val pending = remember(entry.id, entry.report.sha256) {
                                PendingImport(
                                    id = entry.id,
                                    displayName = entry.fileName,
                                    sourceUri = entry.sourceUrl ?: "library:${entry.id}",
                                    file = File(entry.filePath),
                                    report = entry.report,
                                )
                            }
                            ImportSetupPage(
                                uri = null,
                                displayName = entry.fileName,
                                store = store,
                                engine = engine,
                                preloaded = pending,
                                onCancel = pop,
                                onCreated = finishSetup,
                            )
                        }
                    }
                    is Route.DownloadSetup -> {
                        val pending = downloads.pendingOf(route.downloadId)
                        if (pending == null) {
                            LaunchedEffect(route) { if (stack.lastOrNull() == route) pop() }
                        } else {
                            ImportSetupPage(
                                uri = null,
                                displayName = pending.displayName,
                                store = store,
                                engine = engine,
                                preloaded = pending,
                                onCancel = pop,
                                onCreated = { c ->
                                    downloads.consume(route.downloadId)
                                    finishSetup(c)
                                },
                            )
                        }
                    }
                    is Route.Device -> {
                        val c = containers.firstOrNull { it.id == route.id }
                        if (c == null) {
                            // Only leave when this page is still the top one; an outgoing page during a
                            // transition must not pop the next page off the stack.
                            LaunchedEffect(route.id) { if (stack.lastOrNull() == route) pop() }
                        } else {
                            DevicePage(
                                c = c,
                                engine = engine,
                                store = store,
                                onBack = pop,
                                onStart = { startContainer(c) },
                                onStop = { stopContainer(c) },
                                initialPage = route.page,
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Tabs(
        tab: Int,
        setTab: (Int) -> Unit,
        containers: List<Container>,
        images: List<ImageEntry>,
        store: ContainerStore,
        engine: BerryEngine,
        downloads: DownloadManager,
        onImportLocal: () -> Unit,
        onNewContainer: () -> Unit,
        onOpen: (Container) -> Unit,
        onShow: (Container) -> Unit,
        onReview: (String) -> Unit,
        onOpenImage: (String) -> Unit,
        startContainer: (Container) -> Unit,
        stopContainer: (Container) -> Unit,
    ) {
        // Each tab keeps its own scroll position and in-tab route (e.g. Settings → Licenses).
        val hold = rememberSaveableStateHolder()
        val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        val below = WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)
        Column(Modifier.fillMaxSize()) {
            AnimatedContent(
                tab,
                Modifier.weight(1f).consumeWindowInsets(below),
                transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) },
                label = "tab",
            ) { k ->
                hold.SaveableStateProvider(k) {
                    when (k) {
                        0 -> ContainersPage(
                            containers = containers,
                            engine = engine,
                            onOpen = onOpen,
                            onCreate = onNewContainer,
                            onStart = startContainer,
                            onStop = stopContainer,
                            onShow = onShow,
                            onDownload = { setTab(2) },
                        )
                        1 -> ImagesPage(
                            store = store,
                            onImport = onImportLocal,
                            onDownload = { setTab(2) },
                            onCreate = { entry -> onOpenImage(entry.id) },
                        )
                        2 -> DownloadPage(downloads = downloads, onReview = onReview)
                        else -> SettingsScreen()
                    }
                }
            }
            ShortNavigationBar {
                ShortNavigationBarItem(
                    tab == 0,
                    { setTab(0) },
                    { Sign(R.drawable.ic_layers, L2("容器", "Containers")) },
                    { Text(L2("容器", "Containers")) },
                )
                ShortNavigationBarItem(
                    tab == 1,
                    { setTab(1) },
                    { Sign(R.drawable.ic_image, L2("镜像", "Images")) },
                    { Text(L2("镜像", "Images")) },
                )
                ShortNavigationBarItem(
                    tab == 2,
                    { setTab(2) },
                    { Sign(R.drawable.ic_download, L2("下载", "Download")) },
                    { Text(L2("下载", "Download")) },
                )
                ShortNavigationBarItem(
                    tab == 3,
                    { setTab(3) },
                    { Sign(R.drawable.ic_settings, L2("设置", "Settings")) },
                    { Text(L2("设置", "Settings")) },
                )
            }
        }
    }
}

@Composable
private fun L2(zh: String, en: String): String = L.z(zh, en)