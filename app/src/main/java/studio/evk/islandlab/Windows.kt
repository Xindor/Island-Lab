package studio.evk.islandlab

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.app.ActivityOptions
import android.graphics.Rect
import android.view.WindowInsets
import android.view.WindowManager

private const val WINDOWING_MODE = "android.activity.windowingMode"
private const val FREEFORM = 5

private fun Context.usableDisplay(): WindowBox {
    val metrics = getSystemService(WindowManager::class.java).maximumWindowMetrics
    val bounds = metrics.bounds
    val inset = metrics.windowInsets.getInsetsIgnoringVisibility(
        WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
    )
    return WindowBox(bounds.left + inset.left, bounds.top + inset.top,
        bounds.right - inset.right, bounds.bottom - inset.bottom)
}

private fun Context.startWindow(intent: Intent, box: WindowBox) {
    val options = ActivityOptions.makeBasic()
        .setLaunchBounds(Rect(box.left, box.top, box.right, box.bottom))
        .toBundle()
    // The AOSP freeform hint is optional. Some firmware accepts only public launch bounds.
    options.putInt(WINDOWING_MODE, FREEFORM)
    try {
        startActivity(intent, options)
    } catch (_: IllegalArgumentException) {
        options.remove(WINDOWING_MODE)
        startActivity(intent, options)
    } catch (_: SecurityException) {
        options.remove(WINDOWING_MODE)
        startActivity(intent, options)
    }
}

private fun Context.launchInfo(target: ComponentName): ActivityInfo {
    val info = packageManager.getActivityInfo(target, PackageManager.ComponentInfoFlags.of(0))
    require(info.exported && info.enabled) { tr(R.string.lab_app_unavailable) }
    return info
}

fun Context.recoverWindow(id: String): String {
    val target = ComponentName.unflattenFromString(id) ?: return tr(R.string.lab_choose_an_app)
    return runCatching {
        launchInfo(target)
        val intent = Intent.makeMainActivity(target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        startWindow(intent, centeredWindow(usableDisplay(), resources.displayMetrics.density))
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

fun Context.launchTarget(id: String, size: WindowSize): String {
    val target = ComponentName.unflattenFromString(id) ?: return tr(R.string.lab_choose_an_app)
    return try {
        val info = launchInfo(target)
        val intent = Intent.makeMainActivity(target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (size == WindowSize.APP) {
            startActivity(intent)
            tr(R.string.lab_request_sent)
        } else {
            val landscape = when (info.screenOrientation) {
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
                ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE,
                ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE,
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE -> true
                else -> false
            }
            val box = windowBounds(size, usableDisplay(), resources.displayMetrics.density, landscape)
            intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            if (info.launchMode == ActivityInfo.LAUNCH_SINGLE_TASK || info.launchMode == ActivityInfo.LAUNCH_SINGLE_INSTANCE) {
                intent.addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
            }
            startWindow(intent, box)
            tr(R.string.lab_request_sent_367) + size.label
        }
    } catch (e: Exception) {
        when (e) {
            is IllegalArgumentException -> e.message ?: tr(R.string.lab_invalid_parameters)
            is SecurityException -> tr(R.string.lab_os_blocked_launch)
            else -> tr(R.string.lab_couldn_t_open, e.javaClass.simpleName)
        }
    }
}
