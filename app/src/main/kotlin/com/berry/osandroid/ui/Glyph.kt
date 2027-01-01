package com.berry.osandroid.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.berry.osandroid.R

/** Material Symbols (rounded/outlined) used across the UI, matching Droidmony's icon language. */
enum class Glyph(val res: Int) {
    Layers(R.drawable.ic_layers),
    Settings(R.drawable.ic_settings),
    Add(R.drawable.ic_add),
    Play(R.drawable.ic_play_arrow),
    Stop(R.drawable.ic_power_settings_new),
    Open(R.drawable.ic_open_in_full),
    Back(R.drawable.ic_arrow_back),
    Terminal(R.drawable.ic_terminal),
    Folder(R.drawable.ic_folder),
    Info(R.drawable.ic_info),
    Storage(R.drawable.ic_storage),
    Bolt(R.drawable.ic_bolt),
    Chevron(R.drawable.ic_expand_more),
    Check(R.drawable.ic_check_circle),
    Close(R.drawable.ic_close),
    Delete(R.drawable.ic_delete),
    Camera(R.drawable.ic_camera),
    Mic(R.drawable.ic_mic),
    Location(R.drawable.ic_wifi),
    Memory(R.drawable.ic_memory),
    Cpu(R.drawable.ic_memory),
    Shield(R.drawable.ic_lock),
    Wifi(R.drawable.ic_wifi),
    Image(R.drawable.ic_palette),
    Edit(R.drawable.ic_edit),
    Warning(R.drawable.ic_warning),
    More(R.drawable.ic_more_vert),
    Copy(R.drawable.ic_content_copy),
    Logs(R.drawable.ic_description),
    Phone(R.drawable.ic_phone_android),
    Speed(R.drawable.ic_speed),
    Refresh(R.drawable.ic_refresh),
    Lan(R.drawable.ic_lan),
    Tune(R.drawable.ic_tune),
    Eye(R.drawable.ic_visibility),
    Laptop(R.drawable.ic_laptop_mac),
    License(R.drawable.ic_license),
    Notifications(R.drawable.ic_notifications),
    Contrast(R.drawable.ic_contrast),
    Keyboard(R.drawable.ic_keyboard),
    Download(R.drawable.ic_download),
    Upload(R.drawable.ic_upload_file),
    External(R.drawable.ic_open_in_new),
}

@Composable
fun GlyphIcon(
    glyph: Glyph,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    iconSize: Dp = 24.dp,
) {
    Icon(painterResource(glyph.res), contentDescription = null, modifier = modifier.size(iconSize), tint = tint)
}

/** Material drawable by resource id (Droidmony's Sign). */
@Composable
fun Sign(id: Int, label: String? = null, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    Icon(painterResource(id), label, modifier, tint)
}

@Composable
fun Sign(id: Int, label: String? = null, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current, size: Dp) {
    Icon(painterResource(id), label, modifier.size(size), tint)
}