package studio.evk.islandlab

import kotlin.math.roundToInt

fun windowBounds(
    size: WindowSize,
    area: WindowBox,
    density: Float,
    landscapeApp: Boolean = false
): WindowBox {
    val width = area.right - area.left
    val height = area.bottom - area.top
    require(width > 0 && height > 0 && density > 0f)
    fun inset(divisor: Int) = WindowBox(
        area.left + width / divisor, area.top + height / divisor,
        area.right - width / divisor, area.bottom - height / divisor
    )
    return when (size) {
        WindowSize.STANDARD -> inset(4)
        WindowSize.LARGE -> inset(8)
        WindowSize.MAX -> area
        WindowSize.SQUARE -> if (width > height) {
            area.copy(left = area.left + width / 2)
        } else {
            area.copy(top = area.top + height / 2)
        }
        WindowSize.PHONE -> {
            val w = ((if (landscapeApp) 480 else 320) * density).roundToInt().coerceIn(1, width)
            val h = ((if (landscapeApp) 320 else 480) * density).roundToInt().coerceIn(1, height)
            val left = area.left + (width - w) / 2
            val top = area.top + (height - h) / 2
            WindowBox(left, top, left + w, top + h)
        }
        WindowSize.APP -> error("Normal launches have no window bounds")
    }
}
