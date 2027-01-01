package com.berry.osandroid

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.berry.osandroid.data.ContainerStore
import com.berry.osandroid.engine.BerryEngine
import com.berry.osandroid.ui.AppState
import com.berry.osandroid.ui.BerryTheme
import com.berry.osandroid.ui.ContainersPage
import com.berry.osandroid.ui.DevicePage
import com.berry.osandroid.ui.ImportSetupPage

sealed interface Route {
    data object Home : Route
    data class Import(val uri: Uri, val displayName: String) : Route
    data class Device(val id: String, val page: String = "") : Route
}

class MainActivity : ComponentActivity() {
    private lateinit var store: ContainerStore
    private lateinit var engine: BerryEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppState.load(this)
        store = ContainerStore(applicationContext)
        engine = BerryEngine(applicationContext)

        setContent {
            BerryTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
                    BerryApp(store = store, engine = engine)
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

    @androidx.compose.runtime.Composable
    private fun BerryApp(store: ContainerStore, engine: BerryEngine) {
        val scope = rememberCoroutineScope()
        val containers by store.containers.collectAsState()
        val stack = remember { mutableStateListOf<Route>(Route.Home) }
        val push: (Route) -> Unit = { r -> stack.add(r) }
        val pop: () -> Unit = { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                runCatching {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                push(Route.Import(uri, displayNameOf(uri)))
            }
        }

        BackHandler(enabled = stack.size > 1) { pop() }

        val startContainer: (com.berry.osandroid.data.Container) -> Unit = { c ->
            engine.start(scope, c)
            store.update(c.id) { it.copy(lastStartedAt = System.currentTimeMillis()) }
        }
        val stopContainer: (com.berry.osandroid.data.Container) -> Unit = { c -> engine.stop(c.id) }

        when (val route = stack.last()) {
            Route.Home -> ContainersPage(
                containers = containers,
                engine = engine,
                onOpen = { c -> push(Route.Device(c.id)) },
                onImport = { picker.launch(arrayOf("*/*")) },
                onSettings = {
                    startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
                },
                onStart = startContainer,
                onStop = stopContainer,
                onShow = { c -> push(Route.Device(c.id, "live")) },
                onLogs = { c -> push(Route.Device(c.id, "logs")) },
            )
            is Route.Import -> ImportSetupPage(
                uri = route.uri,
                displayName = route.displayName,
                store = store,
                engine = engine,
                onCancel = pop,
                onCreated = { c ->
                    pop()
                    push(Route.Device(c.id))
                },
            )
            is Route.Device -> {
                val c = containers.firstOrNull { it.id == route.id }
                if (c == null) {
                    LaunchedEffect(route.id) { pop() }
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
