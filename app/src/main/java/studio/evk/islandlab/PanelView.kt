package studio.evk.islandlab

import android.content.Context
import android.content.res.ColorStateList
import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Rect
import android.view.animation.AccelerateInterpolator
import android.view.animation.PathInterpolator
import androidx.core.animation.doOnEnd
import android.graphics.Color
import android.graphics.drawable.*
import android.text.TextUtils
import android.view.*
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import android.appwidget.AppWidgetHostView
import kotlinx.coroutines.*
import kotlin.math.*

@android.annotation.SuppressLint("ViewConstructor")
class PanelView(context:Context,private val config:Options,land:Boolean,startPage:Int,
    private val icons:Map<String,Pair<String,Drawable>>,private val widget:(Int)->AppWidgetHostView?,
    private val launch:(String,WindowSize?)->Unit,private val settings:(String)->Unit,
    private val close:()->Unit,private val changed:(Int)->Unit,
    private val rotationMode:RotationMode=RotationMode.SYSTEM,
    private val onQuickSearch:(String)->Unit={},
    private val onWeather:()->Unit={},
    private val onRotationChange:(RotationMode)->Unit={},
    private val onFocusRequest:(Boolean)->Unit={}):FrameLayout(context) {
    private val grid=config.grid
    private val drawerIcons=android.util.LruCache<String,Drawable>(64)
    private var page=startPage.coerceIn(0,grid.pages-1)
    private val scope=CoroutineScope(Dispatchers.Main.immediate+SupervisorJob())
    private val body=FrameLayout(context)
    private var drawer=false
    private fun dp(v:Int)=(v*resources.displayMetrics.density).roundToInt()
    private fun label(title:String,sp:Int)=TextView(context).apply {
        text=title
        gravity=Gravity.CENTER
        textSize=sp.toFloat()
        setTextColor(Color.WHITE)
        maxLines=1
        ellipsize=TextUtils.TruncateAt.END
    }
    private val back=ImageView(context)
    private val heading=label(tr(R.string.lab_all_apps),17)
    private val handle=FrameLayout(context)
    private val pages=grid.pages
    private var neighbor:Int?=null
    private var distance=0f
    private var carried=0f
    private var settle:ValueAnimator?=null
    private var drawerList:View?=null
    private var switching=false
    private val dots=object:View(context) {
        val ink=Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas:Canvas) {
            val count=min(9,pages)
            val point=(page-distance/body.width.coerceAtLeast(1)).coerceIn(0f,pages-1f)
            val start=(point.roundToInt()-count/2).coerceIn(0,pages-count)
            val step=dp(11)
            for(i in 0 until count) {
                val strength=(1f-abs(point-start-i)).coerceIn(0f,1f)
                ink.color=Color.WHITE
                ink.alpha=(79+166*strength).toInt()
                val edge=(i==0 && start>0 || i==count-1 && start+count<pages)
                val r=resources.displayMetrics.density*(if(edge) 1.5f else 2.45f+.48f*strength)
                canvas.drawCircle(width*.5f+(i-(count-1)*.5f)*step,height*.45f,r,ink)
            }
        }
    }
    private val short=land
    private val preferredIcon=dp(panelIconSide(short,config.labels,config.iconScale,66))
    private val popupLayer=FrameLayout(context)
    private var popupCard:View?=null
    private var popupOpen=false
    private var popupDismissing=false
    private var currentRotation=rotationMode
    private var rotationTile:IslandTileView?=null
    private var activeSearchInput:EditText?=null
    private var searchFocused=false
    init {
        addView(body,LayoutParams(-1,-1).apply {
            leftMargin=dp(12);rightMargin=dp(12);topMargin=dp(28);bottomMargin=dp(if(pages>1) 28 else 13)
        })
        handle.contentDescription=tr(R.string.lab_collapse_panel)
        handle.addView(View(context).apply {
            background=GradientDrawable().apply {cornerRadius=dp(2).toFloat();setColor(0x62ffffff)}
        },LayoutParams(dp(34),dp(4),Gravity.CENTER))
        addView(handle,LayoutParams(dp(96),dp(28),Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        handle.setOnClickListener { close() }
        addView(dots,LayoutParams(-1,dp(28),Gravity.BOTTOM))
        dots.visibility=if(pages>1) VISIBLE else GONE
        dots.contentDescription=tr(R.string.lab_page_of, page+1, pages)
        dots.setOnClickListener { if(!drawer && !popupOpen && settle==null && pages>1) {
            val direction=if(page+1<pages) -1 else 1
            drag(direction*body.width*.27f)
            release(0f,false)
        } }
        heading.typeface=android.graphics.Typeface.DEFAULT_BOLD
        addView(heading,LayoutParams(-1,dp(48),Gravity.TOP))
        back.contentDescription=tr(R.string.lab_to_panel)
        back.setImageDrawable(SymbolDrawable(Mark.BACK,Color.WHITE))
        back.setPadding(dp(13),dp(13),dp(13),dp(13))
        addView(back,LayoutParams(dp(48),dp(48),Gravity.TOP or Gravity.START).apply {leftMargin=dp(6)})
        back.setOnClickListener { setDrawer(false) }
        back.visibility=GONE
        heading.visibility=GONE
        body.addView(createPage(page),-1,-1)
        popupLayer.visibility=GONE
        popupLayer.isClickable=true
        popupLayer.isFocusable=true
        popupLayer.isHapticFeedbackEnabled=false
        popupLayer.setBackgroundColor(0x42000000)
        popupLayer.setOnClickListener { dismissPopup() }
        addView(popupLayer,LayoutParams(-1,-1))
    }
    override fun onDetachedFromWindow() {
        releaseSearchFocus()
        dismissPopup(immediate=true)
        settle?.removeAllListeners()
        settle?.cancel()
        scope.cancel()
        super.onDetachedFromWindow()
    }
    private fun releaseSearchFocus() {
        val input=activeSearchInput
        activeSearchInput=null
        if(input!=null) {
            runCatching {
                val imm=context.getSystemService(InputMethodManager::class.java)
                imm?.hideSoftInputFromWindow(input.windowToken,0)
                input.clearFocus()
            }
        }
        if(searchFocused) {
            searchFocused=false
            onFocusRequest(false)
        }
    }
    fun canDrag()=!drawer && !switching && !popupOpen && pages>1 && body.width>0
    private fun offset(x:Float) {
        distance=x
        body.getChildAt(0).translationX=x
        neighbor?.let { body.getChildAt(1).translationX=x+(it-page)*body.width }
        dots.invalidate()
    }
    fun beginDrag() {
        settle?.removeAllListeners()
        settle?.cancel()
        settle=null
        carried=distance
    }
    fun drag(delta:Float) {
        val dx=delta+carried
        if(!canDrag() || settle!=null) return
        val w=body.width.toFloat()
        val dest=(page+if(dx<0) 1 else -1).takeIf { it in 0 until pages }
        if(neighbor!=dest) {
            if(neighbor!=null) body.removeViewAt(1)
            neighbor=dest
            if(dest!=null) body.addView(createPage(dest),-1,-1)
        }
        offset(if(dest==null) dx.coerceIn(-w,w)*.13f else dx.coerceIn(-w,w))
    }
    fun release(speed:Float,cancel:Boolean) {
        if(!canDrag() || settle!=null) return
        val dest=if(cancel) page else pageDestination(page,pages,distance,speed,body.width)
        val advance=dest==neighbor
        val end=if(advance) (page-dest)*body.width.toFloat() else 0f
        carried=0f
        val anim=ValueAnimator.ofFloat(distance,end)
        settle=anim
        anim.duration=(150+155*abs(distance-end)/body.width).toLong()
        anim.interpolator=PathInterpolator(.18f,.72f,.22f,1f)
        anim.addUpdateListener { offset(it.animatedValue as Float) }
        anim.doOnEnd {
            if(advance) {
                body.removeViewAt(0)
                page=dest
                changed(dest)
                dots.contentDescription=tr(R.string.lab_page_of, page+1, pages)
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            } else if(neighbor!=null) body.removeViewAt(1)
            neighbor=null
            offset(0f)
            settle=null
        }
        anim.start()
    }
    private fun View.pressFeedback(amount:Float=.93f) {
        fun motion(scale:Float,ms:Long)=android.animation.ObjectAnimator.ofPropertyValuesHolder(
            this,
            android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X,scale),
            android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y,scale)
        ).apply {
            duration=ms
            interpolator=if(scale<1f) PathInterpolator(.2f,.65f,.3f,1f) else PathInterpolator(.16f,.85f,.24f,1.12f)
        }
        stateListAnimator=android.animation.StateListAnimator().apply {
            addState(intArrayOf(android.R.attr.state_pressed),motion(amount,95))
            addState(intArrayOf(),motion(1f,275))
        }
    }
    private fun shortcut(id:String,name:String,icon:Drawable?,inList:Boolean=false):LinearLayout {
        val size=if(inList) dp(iconSide(if(config.drawerLabels) 43 else 49,config.iconScale,66))
            .coerceAtMost((body.width/COLUMNS-dp(3)).coerceAtLeast(dp(24))) else preferredIcon
        return LinearLayout(context).apply {
            gravity=Gravity.CENTER
            orientation=LinearLayout.VERTICAL
            contentDescription=name
            pressFeedback()
            isHapticFeedbackEnabled=false
            addView(ImageView(context).apply {
                setImageDrawable(icon ?: SymbolDrawable(Mark.APPS,Color.WHITE))
            },size,size)
            val showTitle=if(inList) config.drawerLabels else config.labels
            if(showTitle) addView(label(name,if(short) 9 else 11).apply {
                setPadding(dp(2),dp(1),dp(2),0)
                includeFontPadding=false
            },-1,-2)
            setOnClickListener {
                if(popupOpen) { dismissPopup(); return@setOnClickListener }
                if(id==DRAWER) setDrawer(true) else launch(id,null)
            }
            setOnLongClickListener { view ->
                if(id==DRAWER) settings("favorites") else showLaunchPopup(view,id)
                true
            }
        }
    }
    private val selectionBlue=0xff75baff.toInt()
    private val menuInk=0xfff4f4f7.toInt()
    private val menuBlur by lazy {
        val radius=dp(5).coerceAtLeast(1).toFloat()
        android.graphics.RenderEffect.createBlurEffect(radius,radius,android.graphics.Shader.TileMode.CLAMP)
    }
    private fun menuCard(search:Boolean=false)=LinearLayout(context).apply {
        orientation=LinearLayout.VERTICAL
        isClickable=true
        isFocusable=true
        isHapticFeedbackEnabled=false
        val pad=dp(if(search) 6 else 8)
        setPadding(pad,pad,pad,pad)
        elevation=dp(13).toFloat()
        val tone=androidx.core.graphics.ColorUtils.blendARGB(0xff1c1c20.toInt(),config.tint,.13f)
        background=GradientDrawable(GradientDrawable.Orientation.TL_BR,
            if(config.glass) intArrayOf(0xf539393e.toInt(),0xf1242428.toInt(),tone)
            else intArrayOf(Color.BLACK,Color.BLACK)).apply {
            cornerRadius=dp(if(search) 30 else 26).toFloat()
            setStroke(max(1,dp(1)),if(config.glass) 0x38ffffff else 0x26ffffff)
        }
    }

    private fun menuRow(title:String,icon:Drawable,selected:Boolean,action:()->Unit)=LinearLayout(context).apply {
        gravity=Gravity.CENTER_VERTICAL
        setPadding(dp(13),0,dp(12),0)
        val shape=GradientDrawable().apply {
            cornerRadius=dp(17).toFloat()
            setColor(if(selected) 0x2c388aff else Color.TRANSPARENT)
        }
        val mask=GradientDrawable().apply { cornerRadius=dp(17).toFloat(); setColor(Color.WHITE) }
        background=RippleDrawable(ColorStateList.valueOf(0x26ffffff),shape,mask)
        addView(ImageView(context).apply {
            setImageDrawable(icon)
            if(selected) setColorFilter(selectionBlue)
        },LinearLayout.LayoutParams(dp(22),dp(22)))
        addView(TextView(context).apply {
            text=title
            textSize=14.5f
            typeface=android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL)
            setTextColor(if(selected) selectionBlue else menuInk)
            setPadding(dp(12),0,dp(4),0)
            gravity=Gravity.CENTER_VERTICAL
            maxLines=2
            ellipsize=TextUtils.TruncateAt.END
        },LinearLayout.LayoutParams(0,-1,1f))
        if(selected) addView(ImageView(context).apply {
            setImageDrawable(SymbolDrawable(Mark.CHECK,selectionBlue))
        },LinearLayout.LayoutParams(dp(18),dp(18)))
        pressFeedback(.965f)
        setOnClickListener { action() }
    }

    private fun presentMenu(anchor:View,card:View,search:Boolean=false) {
        val source=Rect()
        anchor.getDrawingRect(source)
        offsetDescendantRectToMyCoords(anchor,source)
        val edge=dp(13)
        val maxH=(height-2*edge).coerceAtLeast(1)
        val w=min(dp(if(search) 350 else 274),(width-2*edge).coerceAtLeast(1))
        card.measure(MeasureSpec.makeMeasureSpec(w,MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(maxH,MeasureSpec.AT_MOST))
        val h=card.measuredHeight
        val x=(if(search) (width-w)/2 else source.centerX()-w/2).coerceIn(edge,max(edge,width-w-edge))
        val y=when {
            search -> source.centerY()-h/2
            source.bottom+dp(6)+h<=height-edge -> source.bottom+dp(6)
            source.top-dp(6)-h>=edge -> source.top-dp(6)-h
            else -> source.centerY()-h/2
        }.coerceIn(edge,max(edge,height-h-edge))
        popupLayer.removeAllViews()
        popupLayer.addView(card,LayoutParams(w,h).apply { leftMargin=x;topMargin=y })
        popupLayer.bringToFront()
        popupCard=card
        popupOpen=true
        popupDismissing=false
        popupLayer.animate().cancel()
        popupLayer.visibility=VISIBLE
        popupLayer.alpha=0f
        card.pivotX=(source.centerX()-x).coerceIn(0,w).toFloat()
        card.pivotY=(source.centerY()-y).coerceIn(0,h).toFloat()
        card.scaleX=if(search) (source.width().toFloat()/w).coerceIn(.48f,.98f) else .76f
        card.scaleY=if(search) .8f else .62f
        card.translationY=(source.centerY()-y-h/2)*.12f
        if(config.panelBlur) (if(drawer) drawerList else body)?.setRenderEffect(menuBlur)
        popupLayer.animate().alpha(1f).setDuration(155).start()
        card.animate().scaleX(1f).scaleY(1f).translationY(0f)
            .setDuration(390).setInterpolator(PathInterpolator(.17f,.89f,.24f,1.075f)).start()
    }

    private fun showOptions(anchor:View,title:String,icon:Drawable?,rows:List<View>) {
        if(width<=0 || height<=0 || switching) return
        if(popupOpen || popupDismissing) dismissPopup(immediate=true)
        val card=menuCard()
        val header=LinearLayout(context).apply {
            gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(11),0,dp(11),0)
            if(icon!=null) addView(ImageView(context).apply { setImageDrawable(icon) },
                LinearLayout.LayoutParams(dp(29),dp(29)).apply { rightMargin=dp(10) })
            addView(TextView(context).apply {
                text=title
                textSize=16f
                typeface=android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(menuInk)
                maxLines=1
                ellipsize=TextUtils.TruncateAt.END
            },LinearLayout.LayoutParams(0,-2,1f))
        }
        card.addView(header,LinearLayout.LayoutParams(-1,dp(44)))
        val list=LinearLayout(context).apply { orientation=LinearLayout.VERTICAL }
        val rowHeight=((height-dp(86))/rows.size).coerceIn(dp(42),dp(51))
        for(row in rows) list.addView(row,LinearLayout.LayoutParams(-1,rowHeight))
        card.addView(ScrollView(context).apply {
            isVerticalScrollBarEnabled=false
            isVerticalFadingEdgeEnabled=true
            setFadingEdgeLength(dp(9))
            addView(list)
        },LinearLayout.LayoutParams(-1,-2))
        presentMenu(anchor,card)
    }

    private fun showLaunchPopup(anchor:View,id:String) {
        val selected=WindowSize.selected(config.s("launch."+id))
        val icon=((anchor as? LinearLayout)?.getChildAt(0) as? ImageView)?.drawable
            ?.constantState?.newDrawable(resources)
        val rows=WindowSize.entries.map { option ->
            menuRow(option.label,WindowSizeIconDrawable(option,resources.displayMetrics.density),option==selected) {
                dismissPopup(immediate=true)
                launch(id,option)
            }
        }
        showOptions(anchor,anchor.contentDescription?.toString() ?: id.substringBefore('/'),icon,rows)
    }

    private fun dismissPopup(immediate:Boolean=false) {
        releaseSearchFocus()
        if(!popupOpen && !popupDismissing) return
        val card=popupCard
        body.setRenderEffect(null)
        drawerList?.setRenderEffect(null)
        popupOpen=false
        popupLayer.animate().cancel()
        card?.animate()?.cancel()
        if(immediate || card==null) {
            popupDismissing=false
            popupCard=null
            popupLayer.removeAllViews()
            popupLayer.visibility=GONE
            popupLayer.alpha=1f
            return
        }
        popupDismissing=true
        popupLayer.animate().alpha(0f).setDuration(130).start()
        card.animate().alpha(0f).scaleX(0.84f).scaleY(0.84f)
            .setDuration(130)
            .setInterpolator(AccelerateInterpolator())
            .withEndAction {
                if(popupCard===card) {
                    popupDismissing=false
                    popupCard=null
                    popupLayer.removeAllViews()
                    popupLayer.visibility=GONE
                    popupLayer.alpha=1f
                }
            }.start()
    }
    private fun showSearchPopup(anchor:View) {
        if(width<=0 || height<=0 || switching) return
        if(popupOpen || popupDismissing) dismissPopup(immediate=true)
        val card=menuCard(search=true)
        val row=LinearLayout(context).apply {
            gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(11),0,0,0)
            addView(ImageView(context).apply {
                setImageDrawable(SearchIconDrawable(0xccffffff.toInt()))
            },LinearLayout.LayoutParams(dp(20),dp(20)))
        }
        val input=EditText(context).apply {
            hint=tr(R.string.lab_search_173, config.searchEngine.label)
            setTextColor(Color.WHITE)
            setHintTextColor(0x88ffffff.toInt())
            textSize=15f
            isSingleLine=true
            imeOptions=EditorInfo.IME_ACTION_SEARCH
            background=null
            setPadding(dp(9),0,dp(2),0)
            gravity=Gravity.START or Gravity.CENTER_VERTICAL
            textAlignment=View.TEXT_ALIGNMENT_GRAVITY
            setHorizontallyScrolling(true)
        }
        fun submit() {
            val query=input.text?.toString().orEmpty()
            dismissPopup(immediate=true)
            onQuickSearch(query)
        }
        input.setOnEditorActionListener { _,actionId,_ ->
            if(actionId==EditorInfo.IME_ACTION_SEARCH || actionId==EditorInfo.IME_ACTION_DONE) {
                submit(); true
            } else false
        }
        input.setOnKeyListener { _,keyCode,event ->
            if(keyCode==KeyEvent.KEYCODE_BACK && event.action==KeyEvent.ACTION_UP) {
                dismissPopup(); true
            } else false
        }
        val goBtn=ImageView(context).apply {
            contentDescription=tr(R.string.lab_search_174)
            setImageDrawable(SymbolDrawable(Mark.NEXT,Color.WHITE))
            val pad=dp(10)
            setPadding(pad,pad,pad,pad)
            background=GradientDrawable().apply {
                shape=GradientDrawable.OVAL
                colors=intArrayOf(0xff40adff.toInt(),0xff2376fc.toInt())
                orientation=GradientDrawable.Orientation.TL_BR
            }
            setOnClickListener { submit() }
        }
        row.addView(input,LinearLayout.LayoutParams(0,dp(42),1f).apply { rightMargin=dp(8) })
        row.addView(goBtn,LinearLayout.LayoutParams(dp(42),dp(42)))
        card.addView(row,LinearLayout.LayoutParams(-1,-2))
        presentMenu(anchor,card,search=true)
        activeSearchInput=input
        searchFocused=true
        onFocusRequest(true)
        input.postDelayed({
            if(activeSearchInput===input && isAttachedToWindow) {
                input.requestFocus()
                context.getSystemService(InputMethodManager::class.java)
                    ?.showSoftInput(input,0)
            }
        },60)
    }
    private fun showRotationPopup(anchor:View) {
        val rows=RotationMode.entries.map { mode ->
            menuRow(mode.label,RotationIconDrawable(mode,menuInk),mode==currentRotation) {
                currentRotation=mode
                rotationTile?.setMode(mode)
                onRotationChange(mode)
                dismissPopup()
            }
        }
        showOptions(anchor,tr(R.string.lab_screen_orientation),null,rows)
    }
    private fun builtInTile(key:String):View {
        val tile=IslandTileView(context,key).apply { iconScale=config.iconScale; engine=config.searchEngine }
        if(key==ROTATION_KEY) {
            rotationTile=tile
            tile.setMode(currentRotation)
        }
        return FrameLayout(context).apply {
            val pad=dp(3)
            setPadding(pad,pad,pad,pad)
            pressFeedback(if(key==QUICK_SEARCH_KEY) .975f else .94f)
            contentDescription=tile.contentDescription
            addView(tile,LayoutParams(-1,-1))
            setOnClickListener { anchor ->
                if(popupOpen) { dismissPopup(); return@setOnClickListener }
                when(key) {
                    ROTATION_KEY -> showRotationPopup(anchor)
                    QUICK_SEARCH_KEY -> showSearchPopup(anchor)
                    WEATHER_KEY -> onWeather()
                    else -> {
                        val intent=when(key) {
                            STORAGE_KEY -> android.content.Intent(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
                            SUMMARY_KEY -> android.content.Intent(android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS)
                            BATTERY_KEY -> android.content.Intent(android.content.Intent.ACTION_POWER_USAGE_SUMMARY)
                            CALENDAR_KEY -> android.content.Intent.makeMainSelectorActivity(
                                android.content.Intent.ACTION_MAIN,android.content.Intent.CATEGORY_APP_CALENDAR)
                            else -> android.content.Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)
                        }
                        close()
                        runCatching { context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            .onFailure { Toast.makeText(context,tr(R.string.lab_widget_unavailable),Toast.LENGTH_SHORT).show() }
                    }
                }
            }
            setOnLongClickListener { settings("favorites"); true }
        }
    }
    private fun createPhotoTile(photoId:String,spanW:Int,spanH:Int):View {
        val container=FrameLayout(context).apply {
            isHapticFeedbackEnabled=false
            pressFeedback(.96f)
            contentDescription=tr(R.string.lab_photo)
            val pad=dp(3)
            setPadding(pad,pad,pad,pad)
            setOnLongClickListener { settings("favorites"); true }
        }
        val radiusPx=dp(15).toFloat()
        val frame=FrameLayout(context).apply {
            clipToOutline=true
            outlineProvider=object:ViewOutlineProvider() {
                override fun getOutline(view:View,outline:Outline) {
                    outline.setRoundRect(0,0,view.width,view.height,radiusPx)
                }
            }
            background=GradientDrawable().apply {
                cornerRadius=radiusPx
                setColor(0x22ffffff)
            }
        }
        val image=ImageView(context).apply {
            scaleType=ImageView.ScaleType.CENTER_CROP
            tag=photoId
            contentDescription=tr(R.string.lab_photo)
        }
        val placeholder=ImageView(context).apply {
            scaleType=ImageView.ScaleType.CENTER
            setImageDrawable(PhotoPlaceholderDrawable(0xb3ffffff.toInt(),dp(26)))
        }
        frame.addView(placeholder,LayoutParams(-1,-1))
        frame.addView(image,LayoutParams(-1,-1))
        container.addView(frame,LayoutParams(-1,-1))
        val panelW=if(body.width>0) body.width else min(dp(392),(resources.displayMetrics.widthPixels*0.926f).roundToInt())
        val reqW=(panelW*spanW/COLUMNS).coerceIn(96,960)
        val reqH=(panelW*spanH/ROWS).coerceIn(96,960)
        scope.launch {
            val bmp=withContext(Dispatchers.IO) { PhotoTiles.decode(context,photoId,reqW,reqH) }
            if(bmp!=null && image.tag==photoId) {
                image.setImageBitmap(bmp)
                placeholder.visibility=GONE
            }
        }
        return container
    }
    private fun createPage(page:Int):View {
        val entries=grid.tiles.filter {it.page==page}
        if(entries.isEmpty()) return label(tr(R.string.lab_customize_panel),16).apply {setOnClickListener {settings("favorites")}}
        val cells=object:ViewGroup(context) {
            override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int) {
                val w=MeasureSpec.getSize(widthMeasureSpec)
                val h=MeasureSpec.getSize(heightMeasureSpec)
                setMeasuredDimension(w,h)
                entries.forEachIndexed { index,t ->
                    val width=(t.x+t.w)*w/COLUMNS-t.x*w/COLUMNS
                    val height=(t.y+t.h)*h/ROWS-t.y*h/ROWS
                    val item=getChildAt(index)
                    if(t.singleCell) {
                        val icon=(item as LinearLayout).getChildAt(0)
                        val labelHeight=if(config.labels) item.getChildAt(1).let { label ->
                            label.measure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),
                                MeasureSpec.makeMeasureSpec(height,MeasureSpec.AT_MOST))
                            label.measuredHeight
                        } else 0
                        val dim=minOf(preferredIcon,width-dp(3),height-labelHeight-dp(2)).coerceAtLeast(1)
                        if(icon.layoutParams.width!=dim) {
                            icon.layoutParams.width=dim
                            icon.layoutParams.height=dim
                            icon.forceLayout()
                            item.forceLayout()
                        }
                    }
                    item.measure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY))
                }
            }
            override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int) {
                entries.forEachIndexed { index,tile ->
                    getChildAt(index).layout(tile.x*width/COLUMNS,tile.y*height/ROWS,
                        (tile.x+tile.w)*width/COLUMNS,(tile.y+tile.h)*height/ROWS)
                }
            }
        }
        for(t in entries) {
            val id=t.widget
            val photoId=t.photo
            val item=when {
                photoId!=null -> createPhotoTile(photoId,t.w,t.h)
                t.key==DRAWER -> shortcut(DRAWER,tr(R.string.lab_all_apps),SymbolDrawable(Mark.APPS,Color.WHITE))
                t.tool!=null -> builtInTile(t.key)
                id!=null -> {
                    val host=widget(id)
                    if(host==null) label(tr(R.string.lab_widget_unavailable),11) else {
                        (host.parent as? ViewGroup)?.removeView(host)
                        host.addOnLayoutChangeListener(object:OnLayoutChangeListener {
                            override fun onLayoutChange(v:View,l:Int,top:Int,r:Int,b:Int,ol:Int,ot:Int,or:Int,ob:Int) {
                                host.removeOnLayoutChangeListener(this)
                                val d=resources.displayMetrics.density
                                val w=(v.width/d).roundToInt()
                                val h=(v.height/d).roundToInt()
                                if(w>0 && h>0) runCatching {host.updateAppWidgetSize(android.os.Bundle(),listOf(android.util.SizeF(w.toFloat(),h.toFloat())))}
                            }
                        })
                        host
                    }
                }
                else -> shortcut(t.key,icons[t.key]?.first ?: t.key.substringBefore('/').substringAfterLast('.'),icons[t.key]?.second)
            }
            if(t.singleCell && !t.app && t.key!=DRAWER) {
                val name=when {
                    photoId!=null -> tr(R.string.lab_photo)
                    id!=null -> (item as? AppWidgetHostView)?.appWidgetInfo?.loadLabel(context.packageManager)
                        ?: tr(R.string.lab_widget)
                    else -> toolLabel(t.key)
                }
                if(id==null) item.setPadding(0,0,0,0)
                cells.addView(LinearLayout(context).apply {
                    orientation=LinearLayout.VERTICAL
                    gravity=Gravity.CENTER
                    addView(item,preferredIcon,preferredIcon)
                    if(config.labels) addView(label(name,if(short) 9 else 11).apply {
                        setPadding(dp(2),dp(1),dp(2),0)
                        includeFontPadding=false
                    },-1,-2)
                    if(item.isClickable) setOnClickListener { item.performClick() }
                    if(item.isLongClickable) setOnLongClickListener { item.performLongClick() }
                })
            } else cells.addView(item)
        }
        return cells
    }
    private fun setDrawer(open:Boolean) {
        if(switching || settle!=null || drawer==open) return
        if(popupOpen || popupDismissing) dismissPopup(immediate=true)
        switching=true
        val list=drawerList ?: createDrawer().also {
            drawerList=it
            addView(it,LayoutParams(-1,-1).apply {
                leftMargin=dp(12);rightMargin=dp(12);topMargin=dp(48);bottomMargin=dp(12)
            })
            popupLayer.bringToFront()
        }
        drawer=open
        val incoming=if(open) list else body
        val outgoing=if(open) body else list
        handle.visibility=if(open) GONE else VISIBLE
        dots.visibility=if(open || pages==1) GONE else VISIBLE
        for(control in listOf(back,heading)) {
            control.visibility=if(open) VISIBLE else GONE
            if(open) {
                control.alpha=0f
                control.animate().alpha(1f).setDuration(200).start()
            }
        }
        outgoing.animate().alpha(0f).scaleX(.94f).scaleY(.94f).setDuration(125)
            .withEndAction { outgoing.visibility=GONE }.start()
        incoming.alpha=0f
        incoming.visibility=VISIBLE
        incoming.translationY=dp(15)*(if(open) 1f else -1f)
        incoming.scaleX=.95f
        incoming.scaleY=.95f
        incoming.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
            .setStartDelay(74).setDuration(255).setInterpolator(PathInterpolator(.2f,.7f,.16f,1f))
            .withEndAction { switching=false; incoming.animate().setStartDelay(0) }.start()
    }
    private fun createDrawer():View {
        val holder=FrameLayout(context)
        holder.addView(label(tr(R.string.lab_loading),14),-1,-1)
        scope.launch {
            val targets=withContext(Dispatchers.IO) { runCatching {context.launchTargets()}.getOrDefault(emptyList()) }
            holder.removeAllViews()
            if(targets.isEmpty()) { holder.addView(label(tr(R.string.lab_no_apps),14),-1,-1);return@launch }
            val list=GridView(context).apply {
                isVerticalFadingEdgeEnabled=true
                setFadingEdgeLength(dp(23))
                isVerticalScrollBarEnabled=false
                numColumns=COLUMNS
                verticalSpacing=dp(10)
                clipToPadding=false
                setPadding(0,dp(7),0,dp(8))
                adapter=object:BaseAdapter() {
                    override fun getCount()=targets.size
                    override fun getItem(position:Int)=targets[position]
                    override fun getItemId(position:Int)=position.toLong()
                    override fun getView(position:Int,convertView:View?,parent:ViewGroup):View {
                        val t=targets[position]
                        val cached=icons[t.id]?.second?.let { it.constantState?.newDrawable(resources) ?: it } ?: drawerIcons.get(t.id)
                        val entry=(convertView as? LinearLayout) ?: shortcut(t.id,t.name,cached,true)
                        entry.tag=t.id
                        entry.contentDescription=t.name
                        entry.isHapticFeedbackEnabled=false
                        entry.setOnClickListener {
                            if(popupOpen) { dismissPopup(); return@setOnClickListener }
                            launch(t.id,null)
                        }
                        entry.setOnLongClickListener { view ->
                            showLaunchPopup(view,t.id)
                            true
                        }
                        (entry.getChildAt(1) as? TextView)?.text=t.name
                        (entry.getChildAt(0) as ImageView).setImageDrawable(cached ?: SymbolDrawable(Mark.APPS,Color.WHITE))
                        if(cached==null) scope.launch {
                            val icon=withContext(Dispatchers.IO) { runCatching {
                                context.packageManager.getActivityIcon(android.content.ComponentName.unflattenFromString(t.id)!!)
                            }.getOrNull() }
                            if(icon!=null && entry.tag==t.id) {
                                drawerIcons.put(t.id,icon)
                                (entry.getChildAt(0) as ImageView).setImageDrawable(icon)
                            }
                        }
                        return entry
                    }
                }
            }
            holder.addView(list,-1,-1)
        }
        return holder
    }
    fun inDrawer()=drawer || popupOpen
}
