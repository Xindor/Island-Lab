package studio.evk.islandlab

const val COLUMNS=5
const val ROWS=4
const val DRAWER="@drawer"
const val PHOTO_PREFIX="@photo:"
const val ANALOG_KEY="@tool:analog"
const val CALENDAR_KEY="@tool:calendar"
const val STORAGE_KEY="@tool:storage"
const val SUMMARY_KEY="@tool:summary"

data class BuiltIn(val key:String,val w:Int,val h:Int)
val builtIns=listOf(
    BuiltIn(CLOCK_KEY,2,1), BuiltIn(WEATHER_KEY,1,1),
    BuiltIn(ANALOG_KEY,1,1), BuiltIn(PHOTO_PREFIX,2,2),
    BuiltIn(SUMMARY_KEY,3,1), BuiltIn(BATTERY_KEY,1,1),
    BuiltIn(STORAGE_KEY,1,1), BuiltIn(QUICK_SEARCH_KEY,3,1),
    BuiltIn(CALENDAR_KEY,1,1), BuiltIn(ROTATION_KEY,1,1), BuiltIn(DRAWER,1,1)
)

fun tileSizes(key:String):List<Pair<Int,Int>> = when(key) {
    ANALOG_KEY,CALENDAR_KEY -> listOf(1 to 1,2 to 2,3 to 3)
    QUICK_SEARCH_KEY -> (1..COLUMNS).map { it to 1 }
    SUMMARY_KEY -> listOf(3 to 1,4 to 1,4 to 2,5 to 2)
    ROTATION_KEY -> listOf(1 to 1,2 to 1)
    CLOCK_KEY,WEATHER_KEY,BATTERY_KEY,STORAGE_KEY -> listOf(1 to 1,2 to 1,2 to 2)
    else -> emptyList()
}

fun String.isSafePhotoId():Boolean =
    isNotEmpty() && length<=64 && all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it=='_' || it=='-' }

fun photoKey(id:String):String {
    require(id.isSafePhotoId()) { "Unsafe photo id" }
    return PHOTO_PREFIX+id
}

fun panelPage(previous:Face?,next:Face,page:Int)=
    if(previous==Face.PANEL && next==Face.PANEL) page else 0

fun pageSwipe(dx:Float,dy:Float,threshold:Int):Int {
    if(kotlin.math.abs(dx)<threshold || kotlin.math.abs(dx)<kotlin.math.abs(dy)*1.25f) return 0
    return if(dx<0) 1 else -1
}

fun pageDestination(page:Int,count:Int,dx:Float,speed:Float,width:Int):Int {
    if(width<=0 || count<2) return page
    val traveled=kotlin.math.abs(dx)>width*.25f
    val flick=kotlin.math.abs(dx)>width*.035f && kotlin.math.abs(speed)>width*1.25f && speed*dx>0
    if(!traveled && !flick || dx*speed<0 && kotlin.math.abs(speed)>width*1.5f) return page
    return (page+if(dx<0) 1 else -1).coerceIn(0,count-1)
}

fun iconSide(base:Int,scale:Int,limit:Int)=
    ((base*scale+50)/100).coerceIn(1,limit.coerceAtLeast(1))
fun panelIconSide(landscape:Boolean,labels:Boolean,scale:Int,limit:Int):Int {
    val base=if(landscape) (if(labels) 30 else 39) else (if(labels) 43 else 49)
    return iconSide(base,scale,limit)
}

data class SearchPlacement(val iconCenter:Float,val textStart:Float,val textWidth:Float)
fun searchPlacement(width:Float,height:Float):SearchPlacement {
    val inset=height*.32f
    val icon=height*.45f
    val start=inset+icon+height*.18f
    return SearchPlacement(inset+icon*.5f,start,(width-start-inset).coerceAtLeast(0f))
}

data class Tile(val key:String,val page:Int,val x:Int,val y:Int,val w:Int=1,val h:Int=1) {
    val singleCell get()=w==1 && h==1
    val widget get()=key.removePrefix("@widget:").takeIf { key.startsWith("@widget:") }?.toIntOrNull()
    val photo get()=key.removePrefix(PHOTO_PREFIX).takeIf { key.startsWith(PHOTO_PREFIX) && it.isSafePhotoId() }
    val tool get()=key.removePrefix(TOOL_PREFIX).takeIf { key.startsWith(TOOL_PREFIX) && it.isNotEmpty() }
    val isQuickSearch get()=key==QUICK_SEARCH_KEY
    val isWeather get()=key==WEATHER_KEY
    val isRotation get()=key==ROTATION_KEY
    val app get()=key!=DRAWER && widget==null && !key.startsWith(PHOTO_PREFIX) && tool==null
    fun overlaps(other:Tile)=page==other.page && x<other.x+other.w && x+w>other.x && y<other.y+other.h && y+h>other.y
    fun fits()=page>=0 && x in 0 until COLUMNS && y in 0 until ROWS &&
        w in 1..(COLUMNS-x) && h in 1..(ROWS-y) &&
        (widget!=null || photo!=null || (tool!=null && builtIns.any { it.key==key } && (key!=SUMMARY_KEY || w>=3)) ||
            (w==1 && h==1 && !key.startsWith(PHOTO_PREFIX) && !key.startsWith(TOOL_PREFIX)))
}

data class PanelGrid(val tiles:List<Tile> = emptyList()) {
    val pages get()=(tiles.maxOfOrNull { it.page } ?: 0)+1
    fun find(key:String)=tiles.find { it.key==key }
    fun remove(key:String)=PanelGrid(tiles.filterNot { it.key==key })
    fun place(tile:Tile):PanelGrid? {
        if (!tile.fits()) return null
        val old=find(tile.key)
        val remaining=tiles.filterNot { it.key==tile.key }
        val hits=remaining.filter { it.overlaps(tile) }
        if(hits.isEmpty()) return PanelGrid(remaining+tile)
        val hit=hits.singleOrNull() ?: return null
        if(old==null || old.w!=tile.w || old.h!=tile.h || hit.w!=tile.w || hit.h!=tile.h) return null
        val swapped=hit.copy(page=old.page,x=old.x,y=old.y)
        if(tile.overlaps(swapped)) return null
        return PanelGrid(remaining.filterNot { it==hit } + swapped + tile)
    }
    fun transfer(key:String,page:Int,x:Int?=null,y:Int?=null):PanelGrid? {
        val old=find(key) ?: return null
        if(page !in 0..pages) return null
        val candidates=buildList {
            for(row in 0..ROWS-old.h) for(col in 0..COLUMNS-old.w) {
                val candidate=old.copy(page=page,x=col,y=row)
                if(tiles.none { it.key!=key && it.overlaps(candidate) }) add(candidate)
            }
        }
        val target=candidates.minByOrNull {
            kotlin.math.abs(it.x-(x ?: old.x))+kotlin.math.abs(it.y-(y ?: old.y))
        } ?: return null
        return place(target)
    }
    fun add(key:String,width:Int=1,height:Int=1,page:Int=0):PanelGrid {
        if(find(key)!=null) return this
        val w=width.coerceIn(1,COLUMNS)
        val h=height.coerceIn(1,ROWS)
        for(p in page..maxOf(pages,page)) for(y in 0..ROWS-h) for(x in 0..COLUMNS-w) {
            val t=Tile(key,p,x,y,w,h)
            if(tiles.none { it.overlaps(t) }) return PanelGrid(tiles+t)
        }
        return this
    }
    fun encode()=tiles.joinToString("|") { listOf(it.page,it.x,it.y,it.w,it.h,it.key).joinToString(",") }
    companion object {
        fun decode(value:String):PanelGrid {
            var grid=PanelGrid()
            for(record in value.split('|')) {
                val f=record.split(',',limit=6)
                if(f.size!=6 || f.last().isEmpty()) continue
                val n=f.take(5).mapNotNull { it.toIntOrNull() }
                if(n.size!=5 || n[0]==Int.MAX_VALUE || grid.find(f.last())!=null) continue
                grid=grid.place(Tile(f.last(),n[0],n[1],n[2],n[3],n[4])) ?: grid
            }
            return grid
        }
        fun migrate(favorites:String,widget:Int):PanelGrid {
            var grid=PanelGrid()
            favorites.split('|').filter { it.isNotBlank() }.forEach { grid=grid.add(it) }
            if(widget>0) grid=grid.add("@widget:$widget",3,2)
            return grid.add(DRAWER)
        }
    }
}
