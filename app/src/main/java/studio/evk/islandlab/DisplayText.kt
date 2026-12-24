package studio.evk.islandlab

import android.content.res.Resources
import androidx.annotation.StringRes

object DisplayText {
    private var resources: Resources? = null
    private val language=androidx.compose.runtime.mutableStateOf("")

    fun changed(configuration:android.content.res.Configuration) {
        language.value=configuration.locales.toLanguageTags()
    }
    fun init(app: IslandApp) {
        resources = app.resources
        changed(app.resources.configuration)
    }

    fun get(@StringRes id: Int, args: Array<out Any?>): String {
        if(language.value.isEmpty()) return ""
        val app = resources ?: return ""
        return if (args.isEmpty()) app.getString(id) else app.getString(id, *args)
    }
}

fun tr(@StringRes id: Int, vararg args: Any?) = DisplayText.get(id, args)
