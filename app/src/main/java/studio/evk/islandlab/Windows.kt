package studio.evk.islandlab

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process
import android.os.UserManager

fun Context.recoverWindow(id:String): String {
    val target=ComponentName.unflattenFromString(id) ?: return tr(R.string.lab_choose_an_app)
    return runCatching {
        val metrics=getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics
        val bounds=metrics.bounds
        val bars=metrics.windowInsets.getInsetsIgnoringVisibility(
            android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout())
        val area=WindowBox(bounds.left+bars.left,bounds.top+bars.top,
            bounds.right-bars.right,bounds.bottom-bars.bottom)
        val box=centeredWindow(area,resources.displayMetrics.density)
        val options=android.app.ActivityOptions.makeBasic()
            .setLaunchBounds(android.graphics.Rect(box.left,box.top,box.right,box.bottom))
        val info=packageManager.getActivityInfo(target,PackageManager.ComponentInfoFlags.of(0))
        require(info.exported && info.enabled)
        val intent=Intent.makeMainActivity(target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        intent.addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        startActivity(intent,options.toBundle())
        tr(R.string.lab_centered_launch_requested_hyperos_may_keep_the)
    }.getOrElse { tr(R.string.lab_couldn_t_request_centered_launch) }
}

data class Target(val id: String, val name: String)
fun Context.launchTargets(): List<Target> {
    val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return packageManager.queryIntentActivities(query, PackageManager.ResolveInfoFlags.of(0))
        .filter { it.activityInfo.exported && it.activityInfo.packageName != packageName }
        .mapNotNull { info ->
            runCatching {
                Target(ComponentName(info.activityInfo.packageName, info.activityInfo.name).flattenToString(),
                    info.loadLabel(packageManager).toString())
            }.getOrNull()
        }.distinctBy { it.id }.sortedBy { it.name.lowercase() }
}

fun Context.floatingLauncher(): ComponentName? = listOf("com.farmerbb.taskbar", "com.farmerbb.taskbar.paid")
    .map { ComponentName(it, "com.farmerbb.taskbar.activity.PersistentShortcutLaunchActivity") }
    .firstOrNull { name ->
        runCatching {
            val info = packageManager.getActivityInfo(name, PackageManager.ComponentInfoFlags.of(0))
            info.exported && info.enabled
        }.getOrDefault(false)
    }

fun Context.launchTarget(id: String, size: WindowSize): String {
    val target = ComponentName.unflattenFromString(id) ?: return tr(R.string.lab_choose_an_app)
    val helper = if(size==WindowSize.APP) null else floatingLauncher()
    val direct = size==WindowSize.APP
    return try {
        val info = packageManager.getActivityInfo(target, PackageManager.ComponentInfoFlags.of(0))
        require(info.exported && info.enabled) { tr(R.string.lab_app_unavailable) }
        val intent = if (direct) Intent.makeMainActivity(target) else {
            val entry = requireNotNull(helper) { tr(R.string.lab_no_app_set_for_floating_windows) }
            Intent().setComponent(entry)
                .putExtra("package_name", target.packageName)
                .putExtra("component_name", target.flattenToString())
                .putExtra("window_size", size.code)
                .putExtra("user_id", getSystemService(UserManager::class.java)
                    .getSerialNumberForUser(Process.myUserHandle()))
        }
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        if (direct) tr(R.string.lab_request_sent) else tr(R.string.lab_request_sent_367) + size.label
    } catch (e: Exception) {
        when (e) {
            is IllegalArgumentException -> e.message ?: tr(R.string.lab_invalid_parameters)
            is SecurityException -> tr(R.string.lab_os_blocked_launch)
            else -> tr(R.string.lab_couldn_t_open, e.javaClass.simpleName)
        }
    }
}
