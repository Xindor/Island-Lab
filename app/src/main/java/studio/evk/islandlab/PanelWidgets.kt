package studio.evk.islandlab

import androidx.compose.ui.unit.dp
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.preference.ArrowPreference

const val HOST_ID = 103

@Composable
fun WidgetSettings(id: Int, info: AppWidgetProviderInfo) {
    if (info.configure == null) return
    val context = LocalContext.current
    val model = app
    val reconfigurable = info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0
    val configure = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        when (result.resultCode) {
            Activity.RESULT_OK -> {
                model.widgetRevision++
                model.overlay?.refreshWidget(id)
            }
            RESULT_SETUP_FAILED -> {
                Toast.makeText(
                    context,
                    tr(R.string.lab_couldn_t_open_settings_screen_tap_the),
                    Toast.LENGTH_LONG
                ).show()
            }
            else -> Unit
        }
    }
    ArrowPreference(
        title = tr(R.string.lab_widget_settings),
        summary = if (reconfigurable) tr(R.string.ui_widget_reconfigure_summary) else tr(R.string.ui_widget_configure_fallback_summary),
        startAction = { Badge(Mark.WINDOW, 0xff267af7) },
        onClick = {
            runCatching {
                configure.launch(widgetSetupIntent(context, id, reconfigure = true))
            }.onFailure {
                Toast.makeText(
                    context,
                    tr(R.string.lab_couldn_t_open_settings_tap_the_preview),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    )
}

@Composable
fun WidgetPicker(page: Int, onAdded: (Tile) -> Unit) {
    val context = LocalContext.current
    val model = app
    val px = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val manager = remember { AppWidgetManager.getInstance(context) }
    var destination by rememberSaveable { mutableIntStateOf(0) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var pending by rememberSaveable { mutableIntStateOf(-1) }
    var importing by remember { mutableStateOf(false) }

    fun release(id: Int) {
        if (id > 0) model.widgetHost.deleteId(id)
    }

    fun finishAdd(accept: Boolean) {
        val id = pending
        pending = -1
        val info = if (accept && id > 0) manager.getAppWidgetInfo(id) else null
        if (info == null) {
            release(id)
            return
        }
        val (w, h) = info.gridSpan(px)
        runCatching { manager.updateAppWidgetOptions(id, widgetSizeOptions(w, h)) }
        val key = "@widget:$id"
        val current = model.config.grid
        if (current.find(key) != null) {
            release(id)
            return
        }
        val grid = current.add(key, w, h, destination)
        val added = grid.find(key)
        if (added == null) {
            release(id)
            Toast.makeText(context, tr(R.string.lab_not_enough_space_on_panel), Toast.LENGTH_SHORT).show()
            return
        }
        model.widgetRevision++
        model.layout(grid)
        model.overlay?.refreshWidget(id)
        onAdded(added)
    }

    fun unavailable() {
        finishAdd(false)
        Toast.makeText(context, tr(R.string.lab_couldn_t_attach_widget), Toast.LENGTH_SHORT).show()
    }

    fun addBuiltIn(key: String, w: Int, h: Int, targetPage: Int = page) {
        val current = model.config.grid
        val existing = current.find(key)
        if (existing != null) {
            Toast.makeText(context, tr(R.string.lab_tile_already_on_panel), Toast.LENGTH_SHORT).show()
            onAdded(existing)
            return
        }
        val next = current.add(key, w, h, targetPage)
        val added = next.find(key)
        if (added == null) {
            Toast.makeText(context, tr(R.string.lab_not_enough_space_on_panel), Toast.LENGTH_SHORT).show()
            return
        }
        model.layout(next)
        onAdded(added)
    }

    val configure = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val id = pending
        val info = if (id > 0) manager.getAppWidgetInfo(id) else null
        val optional = info != null &&
            (info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0)
        when (result.resultCode) {
            Activity.RESULT_OK -> finishAdd(true)
            RESULT_SETUP_FAILED -> {
                if (optional) {
                    Toast.makeText(
                        context,
                        tr(R.string.lab_widget_added_tap_its_preview_to_configure),
                        Toast.LENGTH_LONG
                    ).show()
                    finishAdd(true)
                } else {
                    Toast.makeText(
                        context,
                        tr(R.string.lab_the_app_didn_t_allow_configuring_this),
                        Toast.LENGTH_LONG
                    ).show()
                    finishAdd(false)
                }
            }
            else -> finishAdd(false)
        }
    }

    fun afterBind(id: Int) {
        val provider = manager.getAppWidgetInfo(id)
        val component = provider?.configure
        if (provider == null) {
            unavailable()
            return
        }
        if (component == null) {
            finishAdd(true)
            return
        }
        runCatching {
            configure.launch(widgetSetupIntent(context, id, reconfigure = false))
        }.onFailure {
            val optional = provider.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
            if (optional) {
                Toast.makeText(
                    context,
                    tr(R.string.lab_widget_added_tap_its_preview_to_configure_195),
                    Toast.LENGTH_LONG
                ).show()
                finishAdd(true)
            } else {
                unavailable()
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK || pending <= 0) finishAdd(false)
        else afterBind(pending)
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null || importing) return@rememberLauncherForActivityResult
        importing = true
        val targetPage = destination
        val appContext = context.applicationContext
        scope.launch {
            try {
                val id = PhotoTiles.newId()
                val ok = withContext(Dispatchers.IO) {
                    PhotoTiles.importFromUri(appContext, uri, id)
                }
                if (!ok) {
                    Toast.makeText(context, tr(R.string.lab_couldn_t_load_photo), Toast.LENGTH_SHORT).show()
                    return@launch
                }
                PhotoTiles.markUpdated(id)
                val key = photoKey(id)
                val grid = model.config.grid.add(key, 2, 2, targetPage)
                val added = grid.find(key)
                if (added == null) {
                    PhotoTiles.evict(id)
                    withContext(Dispatchers.IO) { PhotoTiles.delete(appContext, id) }
                    Toast.makeText(context, tr(R.string.lab_couldn_t_add_photo), Toast.LENGTH_SHORT).show()
                    return@launch
                }
                model.layout(grid)
                onAdded(added)
            } finally {
                importing = false
            }
        }
    }

    Group {
        ArrowPreference(
            title = tr(R.string.lab_add_widget),
            summary = tr(R.string.lab_app_drawer_including_xiaomi_apps),
            startAction = { Badge(Mark.WINDOW, 0xff317dff) },
            onClick = { destination = page; choosing = true }
        )
    }

    if (choosing) {
        WidgetCatalogue(
            manager = manager,
            close = { choosing = false },
            choose = { info ->
                choosing = false
                runCatching {
                    release(pending)
                    val id = model.widgetHost.allocateId()
                    pending = id
                    val (w, h) = info.gridSpan(px)
                    val bindOptions = widgetSizeOptions(w, h)
                    val bound = runCatching {
                        manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, bindOptions)
                    }.getOrDefault(false)
                    if (bound) {
                        afterBind(id)
                    } else {
                        picker.launch(
                            Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
                                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS, bindOptions)
                        )
                    }
                }.onFailure { unavailable() }
            },
            onBuiltIn = { key ->
                choosing = false
                when (key) {
                    PHOTO_PREFIX -> if(!importing) runCatching {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }.onFailure {
                        Toast.makeText(context,tr(R.string.lab_photo_picker_unavailable),Toast.LENGTH_SHORT).show()
                    }
                    else -> builtIns.firstOrNull { it.key==key }?.let { addBuiltIn(key,it.w,it.h,destination) }
                }
            }
        )
    }
}
