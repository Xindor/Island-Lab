package studio.evk.islandlab

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import org.json.JSONObject
import top.yukonga.miuix.kmp.preference.ArrowPreference

private val limits = mapOf(
    "recordTap" to 0..2, "width" to 48..180, "height" to 18..52, "offset" to -20..60, "xOffset" to -90..90,
    "in" to 0..1200, "out" to 0..600, "wait" to 0..2000, "panel" to 0..1600,
    "chargeMode" to 0..3, "chargeFallback" to 1..3, "charge" to 2000..15000,
    "fastCharge" to 2000..15000, "maxCharge" to 2000..15000, "torchStart" to 0..500,
    "headset" to 1500..15000, "pulse" to 400..7000, "curve" to 0..2, "iconScale" to 85..135,
    "tint" to Int.MIN_VALUE..Int.MAX_VALUE, "amount" to 0..100, "blur" to 0..52
)
private val flags = setOf("callIncoming","callActive","expand","labels","glass","drawerLabels","panelBlur","landscape")
fun transferable(key:String, value:Any): Boolean {
    if (key=="searchEngine" && value is String) return SearchEngine.entries.any { it.code==value }
    if (key=="headsetDefaultShape" && value is String) return HeadsetShape.entries.any { it.code==value }
    if (key=="headsetDefaultColor" && value is String) return HeadsetColor.entries.any { it.code==value }
    if(key.startsWith("launch.") && key.length in 9..520 && value is String)
        return WindowSize.entries.any { it.name==value }
    val base = key.substringBefore('.')
    val event = key.substringAfter('.', "")
    if(event.isNotEmpty() && (base !in setOf("in","out","wait","enabled","cardWidth") ||
        Kind.entries.none { it.name == event })) return false
    return when(value) {
        is Boolean -> key in flags || base=="enabled" && event.isNotEmpty()
        is Int -> if(base=="cardWidth") value in 128..260 else limits[base]?.contains(value)==true
        else -> false
    }
}

private fun exportSettings(c: Options): String {
    val data = JSONObject()
    c.data.forEach { (key,value) -> if(transferable(key,value)) data.put(key,value) }
    val grid = PanelGrid(c.grid.tiles.filter { it.widget==null && it.photo==null })
    return JSONObject().put("islandLab",1).put("settings",data).put("grid",grid.encode()).toString()
}

private fun decodeSettings(text:String):Map<String,Any> {
    val doc=JSONObject(text)
    require(doc.getInt("islandLab")==1)
    val prefs=doc.getJSONObject("settings")
    val grid=doc.getString("grid")
    require(grid.count { it=='|' }<1024)
    val layout=PanelGrid.decode(grid)
    require(layout.encode()==grid && layout.tiles.all { it.page<1000 && it.widget==null && it.photo==null && it.key.length<512 })
    return buildMap {
        for(key in prefs.keys()) {
            val value=prefs.get(key)
            if(transferable(key,value)) put(key,value)
        }
        put("grid",grid)
    }
}

@Composable
fun SettingsTransfer() {
    val model=app
    val scope=rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<Map<String,Any>?>(null) }
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri:Uri? ->
        if(uri!=null) scope.launch {
            val current=model.config
            status=runCatching {
                withContext(Dispatchers.IO) {
                    requireNotNull(model.contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use { it.write(exportSettings(current)) }
                }
                tr(R.string.lab_settings_saved)
            }.getOrElse { tr(R.string.lab_couldn_t_save_settings) }
        }
    }
    val load=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri:Uri? ->
        if(uri!=null) scope.launch {
            pending=runCatching {
                withContext(Dispatchers.IO) {
                    val bytes=requireNotNull(model.contentResolver.openInputStream(uri)).use { it.readNBytes(262145) }
                    require(bytes.size<=262144)
                    decodeSettings(bytes.decodeToString())
                }
            }.getOrNull()
            status=if(pending==null) tr(R.string.lab_couldn_t_read_settings) else ""
        }
    }
    Lead(tr(R.string.lab_backup_restore))
    Hint(tr(R.string.lab_saves_animation_settings_style_and_app_layout))
    Group {
        ArrowPreference(title=tr(R.string.lab_save_settings),onClick={save.launch("IslandLab.json")})
        ArrowPreference(title=tr(R.string.lab_load_settings),onClick={load.launch(arrayOf("application/json","text/plain","application/octet-stream"))})
    }
    pending?.let { data ->
        Hint(tr(R.string.lab_replace_layout_and_apply_settings_from_file))
        Action(tr(R.string.lab_apply)) {
            val old=model.config.grid
            data.forEach { (k,v) -> model.set(k,v) }
            for(tile in old.tiles) {
                tile.widget?.let { model.widgetHost.deleteId(it) }
                tile.photo?.let { id -> scope.launch(Dispatchers.IO) { PhotoTiles.delete(model,id) } }
            }
            pending=null
            status=tr(R.string.lab_settings_loaded)
        }
        Action(tr(R.string.lab_cancel),true) { pending=null }
    }
    if(status.isNotEmpty()) Hint(status)
}
