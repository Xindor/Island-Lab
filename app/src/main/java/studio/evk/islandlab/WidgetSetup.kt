package studio.evk.islandlab

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

const val EXTRA_RECONFIGURE = "studio.evk.islandlab.RECONFIGURE"
const val RESULT_SETUP_FAILED = Activity.RESULT_FIRST_USER + 7
private const val REQUEST_CONFIG = 41

fun widgetSetupIntent(context: Context, id: Int, reconfigure: Boolean = false): Intent =
    Intent(context, WidgetSetup::class.java)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        .putExtra(EXTRA_RECONFIGURE, reconfigure)

class WidgetSetup : Activity() {
    private var widgetId: Int = -1
    private var reconfigure: Boolean = false
    private var launched: Boolean = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        widgetId = state?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
            ?: intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        reconfigure = state?.getBoolean(EXTRA_RECONFIGURE, false)
            ?: intent.getBooleanExtra(EXTRA_RECONFIGURE, false)
        launched = state?.getBoolean("launched", false) ?: false
        if (launched) return

        val manager = AppWidgetManager.getInstance(this)
        val info = if (widgetId > 0) manager.getAppWidgetInfo(widgetId) else null
        val component = info?.configure
        if (info == null || component == null) {
            Toast.makeText(this, tr(R.string.lab_app_didn_t_provide_widget_settings), Toast.LENGTH_SHORT).show()
            setResult(RESULT_SETUP_FAILED)
            finish()
            return
        }
        launched = true
        val host = AppWidgetHost(this, HOST_ID)
        runCatching {
            host.startAppWidgetConfigureActivityForResult(this, widgetId, 0, REQUEST_CONFIG, null)
        }.recoverCatching {
            val actionIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
                .setComponent(component)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            startActivityForResult(actionIntent, REQUEST_CONFIG)
        }.recoverCatching {
            val directIntent = Intent()
                .setComponent(component)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            startActivityForResult(directIntent, REQUEST_CONFIG)
        }.onFailure {
            Toast.makeText(this, tr(R.string.lab_app_didn_t_allow_configuring_this_widget), Toast.LENGTH_LONG).show()
            setResult(RESULT_SETUP_FAILED)
            finish()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        outState.putBoolean(EXTRA_RECONFIGURE, reconfigure)
        outState.putBoolean("launched", launched)
        super.onSaveInstanceState(outState)
    }

    @Deprecated("AppWidgetHost returns the result by request code")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CONFIG) {
            if (resultCode == RESULT_OK && widgetId > 0) {
                lab.widgetRevision++
                lab.overlay?.refreshWidget(widgetId)
            }
            setResult(resultCode)
            finish()
        }
    }
}
