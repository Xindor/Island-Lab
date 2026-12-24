package studio.evk.islandlab

import kotlin.math.*

fun springProgress(fraction:Float):Float {
    if (fraction<=0f) return 0f
    if (fraction>=1f) return 1f
    val t=fraction.toDouble()
    val displacement=exp(-6.6*t)*(cos(6.0*t)+1.1*sin(6.0*t))
    val settle=((1-t)*5).coerceIn(0.0,1.0)
    return (1-displacement*settle*settle*(3-2*settle)).toFloat()
}

fun revealProgress(fraction:Float):Float {
    val t=((fraction-.12f)/.52f).coerceIn(0f,1f)
    return t*t*(3f-2f*t)
}

fun closeDuration(openMs:Int)=(openMs*.66f).roundToInt().coerceIn(0,950)

fun surfaceProgress(from:Float,opening:Boolean,fraction:Float):Float {
    val f=fraction.coerceIn(0f,1f)
    return if(opening) from+(1f-from)*f else from*(1f-f)*(1f-f)
}
