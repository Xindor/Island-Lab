package studio.evk.islandlab

import android.bluetooth.BluetoothDevice
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

enum class HeadsetShape(val code: String, private val labelText: () -> String) {
    STEM("stem", { tr(R.string.lab_stemmed) }),
    BUD("bud", { tr(R.string.lab_small) }),
    FULL("full", { tr(R.string.lab_over_ear) });

    val label: String get() = labelText()

    companion object {
        fun fromCode(code: String): HeadsetShape =
            entries.firstOrNull { it.code == code } ?: STEM
    }
}

enum class HeadsetColor(val code: String, private val labelText: () -> String, val swatch: Long) {
    WHITE("white", { tr(R.string.lab_white) }, 0xFFF2F5FA),
    BLACK("black", { tr(R.string.lab_black) }, 0xFF23272F),
    PINK("pink", { tr(R.string.lab_pink) }, 0xFFF5A7C2);

    val label: String get() = labelText()

    companion object {
        fun fromCode(code: String): HeadsetColor =
            entries.firstOrNull { it.code == code } ?: WHITE
    }
}

data class HeadsetProfile(
    val id: String,
    val name: String,
    val shape: HeadsetShape = HeadsetShape.STEM,
    val color: HeadsetColor = HeadsetColor.WHITE,
    val lastSeen: Long = 0L
)

object HeadsetProfiles {
    private const val DUMMY_ADDRESS = "02:00:00:00:00:00"
    private const val MAX_PROFILES = 40

    fun deviceKey(device: BluetoothDevice): Pair<String, String>? {
        val address = runCatching { device.address?.trim()?.uppercase().orEmpty() }.getOrDefault("")
        val alias = try { device.alias?.trim().orEmpty() } catch (_: SecurityException) { return null }
        val rawName = try { device.name?.trim().orEmpty() } catch (_: SecurityException) { return null }
        val display = alias.ifBlank { rawName }
        val id = when {
            address.isNotEmpty() && address != DUMMY_ADDRESS -> "bt:$address"
            display.isNotEmpty() -> "name:${display.lowercase()}"
            else -> return null
        }
        return id to display.ifBlank { tr(R.string.lab_bluetooth_earbuds) }
    }

    fun decode(raw: String): List<HeadsetProfile> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val seen = mutableSetOf<String>()
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    if (id.isEmpty() || !seen.add(id)) continue
                    val name = obj.optString("name").trim().ifBlank { tr(R.string.lab_bluetooth_earbuds) }
                    val shape = HeadsetShape.fromCode(obj.optString("shape"))
                    val color = HeadsetColor.fromCode(obj.optString("color"))
                    val lastSeen = obj.optLong("lastSeen", 0L)
                    add(HeadsetProfile(id, name, shape, color, lastSeen))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encode(list: List<HeadsetProfile>): String {
        val array = JSONArray()
        for (item in list.take(MAX_PROFILES)) {
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("shape", item.shape.code)
                    .put("color", item.color.code)
                    .put("lastSeen", item.lastSeen)
            )
        }
        return array.toString()
    }

    fun record(
        existing: List<HeadsetProfile>,
        id: String,
        name: String,
        defaultShape: HeadsetShape,
        defaultColor: HeadsetColor,
        now: Long = System.currentTimeMillis()
    ): List<HeadsetProfile> {
        val cleanId = id.trim()
        if (cleanId.isEmpty()) return existing
        val cleanName = name.trim().ifBlank { tr(R.string.lab_bluetooth_earbuds) }
        val legacyNameId = "name:${cleanName.lowercase()}"
        val matchIndex = existing.indexOfFirst {
            it.id == cleanId || (cleanId.startsWith("bt:") && it.id == legacyNameId)
        }
        val next = existing.toMutableList()
        if (matchIndex >= 0) {
            val old = next[matchIndex]
            next.removeAt(matchIndex)
            next.add(
                0,
                old.copy(
                    id = cleanId,
                    name = if (cleanName == tr(R.string.lab_bluetooth_earbuds) && old.name.isNotBlank()) old.name else cleanName,
                    lastSeen = now
                )
            )
        } else {
            next.add(0, HeadsetProfile(cleanId, cleanName, defaultShape, defaultColor, now))
        }
        return next.distinctBy { it.id }.take(MAX_PROFILES)
    }

    fun update(
        existing: List<HeadsetProfile>,
        id: String,
        shape: HeadsetShape,
        color: HeadsetColor
    ): List<HeadsetProfile> = existing.map { item ->
        if (item.id == id) item.copy(shape = shape, color = color) else item
    }

    fun remove(existing: List<HeadsetProfile>, id: String): List<HeadsetProfile> =
        existing.filterNot { it.id == id }

    fun resolveStyle(
        existing: List<HeadsetProfile>,
        deviceId: String?,
        defaultShape: HeadsetShape,
        defaultColor: HeadsetColor
    ): Pair<HeadsetShape, HeadsetColor> {
        val profile = deviceId?.let { id -> existing.firstOrNull { it.id == id } }
        return if (profile != null) profile.shape to profile.color else defaultShape to defaultColor
    }
}

@Composable
private fun HeadsetColorRow(selected: HeadsetColor, onSelect: (HeadsetColor) -> Unit) {
    val accent = MiuixTheme.colorScheme.primary
    val text = MiuixTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (item in HeadsetColor.entries) {
            val active = item == selected
            Row(
                Modifier.weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (active) accent.copy(alpha = 0.16f) else text.copy(alpha = 0.05f))
                    .border(
                        width = if (active) 1.5.dp else 0.75.dp,
                        color = if (active) accent else text.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable { onSelect(item) }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    Modifier.size(18.dp)
                        .clip(CircleShape)
                        .background(Color(item.swatch))
                        .border(1.dp, Color.Gray.copy(alpha = 0.4f), CircleShape)
                )
                Text(
                    item.label,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (active) accent else text
                )
            }
        }
    }
}

@Composable
private fun HeadsetPreviewCard(shape: HeadsetShape, color: HeadsetColor, title: String) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Box(
            Modifier.fillMaxWidth()
                .height(62.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF0A0B0E)),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                modifier = Modifier.size(width = 196.dp, height = 38.dp),
                factory = { ctx ->
                    BudsView(ctx).apply {
                        setStyle(shape, color)
                        setLevel(84)
                    }
                },
                update = { view ->
                    view.setStyle(shape, color)
                }
            )
        }
    }
}

@Composable
fun HeadsetProfileSettings() {
    val model = app
    val c = model.config
    val profiles = model.headsetProfiles
    var selectedDeviceId by rememberSaveable { mutableStateOf("") }
    val selectedProfile = profiles.firstOrNull { it.id == selectedDeviceId }
    val previewShape = selectedProfile?.shape ?: c.headsetDefaultShape
    val previewColor = selectedProfile?.color ?: c.headsetDefaultColor
    val previewTitle = selectedProfile?.name ?: tr(R.string.lab_default_style)

    Box(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)
            .height(0.5.dp).background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f))
    )
    HeadsetPreviewCard(previewShape, previewColor, previewTitle)
    Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
        Strip(HeadsetShape.entries.map { it.label }, c.headsetDefaultShape.ordinal) { idx ->
            model.set("headsetDefaultShape", HeadsetShape.entries[idx].code)
        }
    }
    HeadsetColorRow(c.headsetDefaultColor) { chosen ->
        model.set("headsetDefaultColor", chosen.code)
    }
    Text(
        tr(R.string.lab_saved_devices),
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium
    )
    if (profiles.isEmpty()) {
        Hint(tr(R.string.lab_connect_bluetooth_earbuds_and_they_ll_appear))
    } else {
        for (profile in profiles) {
            val expanded = selectedDeviceId == profile.id
            ArrowPreference(
                title = profile.name,
                summary = "${profile.shape.label} · ${profile.color.label}",
                startAction = {
                    Box(
                        Modifier.size(28.dp)
                            .clip(CircleShape)
                            .background(Color(profile.color.swatch))
                            .border(1.dp, Color.Gray.copy(alpha = 0.4f), CircleShape)
                    )
                },
                onClick = { selectedDeviceId = if (expanded) "" else profile.id }
            )
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(160)),
                exit = shrinkVertically(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(120))
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                        Strip(HeadsetShape.entries.map { it.label }, profile.shape.ordinal) { idx ->
                            model.updateHeadset(profile.id, HeadsetShape.entries[idx], profile.color)
                        }
                    }
                    HeadsetColorRow(profile.color) { chosen ->
                        model.updateHeadset(profile.id, profile.shape, chosen)
                    }
                    Box(
                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                if (selectedDeviceId == profile.id) selectedDeviceId = ""
                                model.removeHeadset(profile.id)
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(
                            tr(R.string.lab_remove_device_from_list),
                            fontSize = 13.sp,
                            color = Color(0xFFFF4B4B)
                        )
                    }
                }
            }
        }
    }
}
