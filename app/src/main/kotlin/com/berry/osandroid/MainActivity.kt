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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
import com.berry.osandroid.ui.LicensesScreen
import com.berry.osandroid.ui.LocalPrismDockInset
import com.berry.osandroid.ui.LocalPrismNavHighlight
import com.berry.osandroid.ui.LocalPrismScreenActive
import com.berry.osandroid.ui.Prism
import com.berry.osandroid.ui.PrismAlert
import com.berry.osandroid.ui.PrismAlertActions
import com.berry.osandroid.ui.PrismButton
import com.berry.osandroid.ui.PrismButtonKind
import com.berry.osandroid.ui.PrismDialog
import com.berry.osandroid.ui.PrismNavHighlightStore
import com.berry.osandroid.ui.PrismNavigationDock
import com.berry.osandroid.ui.PrismType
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
    data object Licenses : Route
}

/** A key [rememberSaveableStateHolder] can store in the saved instance state (plain strings only). */
private fun Route.stateKey(): String = when (this) {
    Route.Home -> "home"
    is Route.Import -> "import:$uri"
    is Route.ImageSetup -> "image-setup:$imageId"
    is Route.DownloadSetup -> "download-setup:$downloadId"
    Route.CreateChooser -> "create"
    is Route.Device -> "device:$id" + if (page.isNotEmpty()) "/$page" else ""
    Route.Licenses -> "licenses"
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
                Box(Modifier.fillMaxSize().background(Prism.colors.page)) {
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
            val current = updateInfo.currentVersion.ifBlank { appVersionName(ctx) }
            val notes = availableRelease.notes.take(900).trim()
            PrismDialog(onDismiss = { showUpdateDialog = false }) {
                Sign(R.drawable.ic_download, null, Modifier.size(34.dp), Prism.colors.primary)
                Spacer(Modifier.size(10.dp))
                Text(
                    L.z("发现新版本 v${availableRelease.version}", "Update v${availableRelease.version} available"),
                    style = PrismType.headline,
                    color = Prism.colors.text,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.size(8.dp))
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        buildString {
                            append(L.z("当前版本 v$current，GitHub 上已有 v${availableRelease.version}。", "Installed v$current; v${availableRelease.version} is available on GitHub."))
                            if (notes.isNotEmpty()) append("\n\n").append(notes)
                            append("\n\n").append(L.z("下载进度可在「设置 → 应用更新」中查看。", "Download progress is shown in Settings → App updates."))
                        },
                        style = PrismType.subheadline,
                        color = Prism.colors.secondaryText,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.size(18.dp))
                PrismAlertActions(
                    confirmText = L.z("下载并安装", "Download and install"),
                    onConfirm = {
                        showUpdateDialog = false
                        updates.downloadAndInstall()
                    },
                    dismissText = L.z("稍后", "Later"),
                    onDismiss = { showUpdateDialog = false },
                )
            }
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

        // prism_ui 风格页面转场：边缘推入 + 柔和的淡入淡出。
        val navHighlightStore = remember { PrismNavHighlightStore() }
        val fade = tween<Float>(220)
        val slide = tween<IntOffset>(320)
        CompositionLocalProvider(LocalPrismNavHighlight provides navHighlightStore) {
        AnimatedContent(
            stack.toList(),
            Modifier.fillMaxSize(),
            transitionSpec = {
                val d = if (targetState.size >= initialState.size) 1 else -1
                (slideInHorizontally(slide) { d * it / 3 } + fadeIn(fade)) togetherWith
                    (slideOutHorizontally(slide) { -d * it / 4 } + fadeOut(tween(180)))
            },
            contentKey = { it.last().stateKey() },
            label = "route",
        ) { st ->
            val route = st.last()
            val isTopRoute = stack.lastOrNull() == route
            CompositionLocalProvider(LocalPrismScreenActive provides isTopRoute) {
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
                        onOpenLicenses = { push(Route.Licenses) },
                        startContainer = startContainer,
                        stopContainer = stopContainer,
                    )
                    Route.Licenses -> LicensesScreen(onBack = pop)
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
        onOpenLicenses: () -> Unit,
        startContainer: (Container) -> Unit,
        stopContainer: (Container) -> Unit,
    ) {
        // Each tab keeps its own scroll position and in-tab route (e.g. Settings → Licenses).
        val hold = rememberSaveableStateHolder()
        val items = listOf(
            R.drawable.ic_layers to L2("容器", "Containers"),
            R.drawable.ic_image to L2("镜像", "Images"),
            R.drawable.ic_download to L2("下载", "Download"),
            R.drawable.ic_settings to L2("设置", "Settings"),
        )
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        var measuredDockHeight by remember { mutableStateOf(82.dp + navBottom) }
        val dockInset = measuredDockHeight.coerceAtLeast(82.dp + navBottom)
        CompositionLocalProvider(LocalPrismDockInset provides dockInset) {
            Box(Modifier.fillMaxSize().background(Prism.colors.page)) {
                AnimatedContent(
                    tab,
                    Modifier.fillMaxSize(),
                    transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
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
                            else -> SettingsScreen(onOpenLicenses = onOpenLicenses)
                        }
                    }
                }
                PrismNavigationDock(
                    items = items,
                    selected = tab,
                    onSelected = setTab,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    onMeasuredHeight = { h -> measuredDockHeight = h + 6.dp },
                )
            }
        }
    }
}

@Composable
private fun L2(zh: String, en: String): String = L.z(zh, en)
