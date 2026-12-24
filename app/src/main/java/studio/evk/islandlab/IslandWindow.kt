package studio.evk.islandlab

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import java.util.function.Consumer

class IslandWindow(private val context:Context,private val wm:WindowManager,
                   private val outside:()->Unit,private val onBlur:(Float)->Unit) {
    private var dialog:Dialog?=null
    private var root:View?=null
    private var radius=0
    private val outline=GradientDrawable().apply { setColor(Color.TRANSPARENT) }
    private var available=false
    private var fade:android.animation.ValueAnimator?=null
    var mix=0f
        private set
    private var hasBlur=false
        private set
    private var corner=0f
    private var listening=false
    private val enabled=Consumer<Boolean> { available=it;applyBlur(it) }
    private fun applyBlur(available:Boolean) {
        val window=dialog?.window
        val px=if(available) radius else 0
        val ok=window!=null && runCatching {
            window.setBackgroundBlurRadius(px)
        }.isSuccess
        hasBlur=ok && px>0
        if(!hasBlur) publish(0f)
        else if(fade==null) publish(1f)
    }
    private fun publish(value:Float) {
        if(mix==value) return
        mix=value
        onBlur(value)
    }
    private fun stopFade() {
        fade?.cancel()
        fade=null
    }
    private fun soften(target:Int,round:Float) {
        stopFade()
        val start=radius
        val from=mix
        val ramp=android.animation.ValueAnimator.ofFloat(0f,1f)
        fade=ramp
        ramp.duration=245
        ramp.interpolator=android.view.animation.AccelerateDecelerateInterpolator()
        ramp.addUpdateListener {
            if(fade!==it) return@addUpdateListener
            val progress=it.animatedValue as Float
            blur((start+(target-start)*progress).toInt().coerceAtLeast(1),round)
            if(hasBlur) publish(from+(1f-from)*progress)
            if(progress>=1f) fade=null
        }
        ramp.start()
    }
    fun blur(px:Int,round:Float=0f) {
        if(px==0) stopFade()
        val window=dialog?.window ?: return
        if(px==radius && (px==0 || corner==round)) return
        val changed=radius!=px
        radius=px
        if(px>0 && corner!=round) {
            corner=round
            outline.cornerRadius=round
            if(window.decorView.background!==outline) window.setBackgroundDrawable(outline)
        }
        if(px>0 && !listening) {
            available=runCatching { wm.isCrossWindowBlurEnabled }.getOrDefault(false)
            listening=runCatching { wm.addCrossWindowBlurEnabledListener(enabled) }.isSuccess
        } else if(px==0) unsubscribe()
        if(changed) applyBlur(px>0 && available)
    }
    private val clip=android.graphics.Rect()
    private var viewport=false
    private var cropSupported=true
    private fun cropBlur():Boolean {
        val layers=outline.callback as? android.graphics.drawable.LayerDrawable ?: return false
        if(layers.numberOfLayers!=2 || layers.getDrawable(1)!==outline) return false
        val background=layers.getDrawable(0) ?: return false
        if(background.bounds!=clip) background.bounds=clip
        return true
    }
    fun viewport(rect:android.graphics.RectF?,px:Int,round:Float) {
        if(rect!=null || px==0) stopFade()
        if(rect==null && px>0 && (!cropSupported || radius==0 || fade!=null)) {
            viewport=false
            clip.set(0,0,root?.width ?: 0,root?.height ?: 0)
            runCatching { cropBlur() }
            soften(px,round)
            return
        }
        viewport=rect!=null && px>0
        if(viewport) requireNotNull(rect).round(clip)
        if(viewport && !cropSupported) { blur(0); return }
        blur(px,round)
        if(!hasBlur) return
        if(!viewport) {
            clip.set(0,0,root?.width ?: 0,root?.height ?: 0)
            cropBlur()
        }
    }
    private fun unsubscribe() {
        if(listening) runCatching { wm.removeCrossWindowBlurEnabledListener(enabled) }
        listening=false
    }
    private fun attach(view:View,params:WindowManager.LayoutParams) {
        val host=object:Dialog(context,R.style.IslandOverlay) {
            override fun dispatchTouchEvent(event:MotionEvent):Boolean {
                if(event.actionMasked==MotionEvent.ACTION_OUTSIDE) {
                    outside()
                    return true
                }
                return super.dispatchTouchEvent(event)
            }
        }
        dialog=host
        val window=requireNotNull(host.window)
        window.setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window,false)
        host.setCancelable(false)
        host.setContentView(view,ViewGroup.LayoutParams(-1,-1))
        window.attributes=params
        host.show()
        view.viewTreeObserver.addOnPreDrawListener {
            if(viewport && hasBlur && dialog===host && !runCatching { cropBlur() }.getOrDefault(false)) {
                cropSupported=false
                blur(0)
            }
            true
        }
    }
    fun update(view:View,params:WindowManager.LayoutParams) {
        if(root==null) {
            try {
                attach(view,params)
            } catch (_:RuntimeException) {
                runCatching { dialog?.dismiss() }
                dialog=null
                (view.parent as? ViewGroup)?.removeView(view)
                wm.addView(view,params)
            }
            root=view
        } else {
            val window=dialog?.window
            if(window!=null) window.attributes=params else wm.updateViewLayout(view,params)
        }
    }
    fun disableTouches() {
        val view=root ?: return
        val params=dialog?.window?.attributes ?: (view.layoutParams as WindowManager.LayoutParams)
        params.flags=params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        update(view,params)
    }
    fun remove() {
        stopFade()
        unsubscribe()
        cropSupported=true
        mix=0f
        viewport=false
        val old=root
        val host=dialog
        root=null
        hasBlur=false
        dialog=null
        radius=0
        corner=0f
        if(host!=null) host.dismiss() else if(old!=null) wm.removeViewImmediate(old)
    }
}
