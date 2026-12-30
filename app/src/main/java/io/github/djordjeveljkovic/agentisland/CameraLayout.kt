package io.github.djordjeveljkovic.agentisland

internal enum class Shape(val label:String) {
    AUTO("Automatic"), CIRCLE("Circle"), PILL("Pill"), NOTCH("Notch"), BAR("No cutout · slim bar")
}
internal enum class Anchor(val label:String) {
    AUTO("Follow cutout"), LEFT("Left"), CENTER("Center"), RIGHT("Right")
}
internal data class Opening(val centerX:Int,val centerY:Int,val width:Int,val height:Int,val top:Int)
internal data class CameraLayout(
    val shape:Shape,val x:Int,val y:Int,val width:Int,val height:Int,val stroke:Int,
    val touchX:Int,val touchY:Int,val touchWidth:Int,val touchHeight:Int,val screen:Int
) {
    val bottom get()=touchY+touchHeight
    val radius get()=if(shape==Shape.NOTCH) height*.36f else height*.5f
}

// Coordinates in physical pixels. Only the separate touch window consumes taps.
internal fun placeCamera(
    screen:Int, bar:Int, cutout:Opening?, mode:Shape, anchor:Anchor,
    diameter:Int, span:Int, thickness:Int, dx:Int, dy:Int, tapWidth:Int, tapHeight:Int
):CameraLayout {
    val shape=when {
        mode!=Shape.AUTO -> mode
        cutout==null -> Shape.BAR
        cutout.width*10 <= cutout.height*13 -> Shape.CIRCLE
        cutout.top<=1 && cutout.width>cutout.height*3 -> Shape.NOTCH
        else -> Shape.PILL
    }
    val fit=if(mode==Shape.AUTO) cutout else null
    val line=thickness.coerceIn(2,12)
    val pad=2*line+6
    val h=when(shape) {
        Shape.BAR -> (diameter/4).coerceIn(12,40)
        Shape.CIRCLE -> fit?.let { maxOf(it.width,it.height)+pad } ?: diameter
        else -> fit?.let { it.height+pad } ?: diameter
    }.coerceIn(10,minOf(300,screen))
    val w=when(shape) {
        Shape.CIRCLE -> h
        else -> maxOf(h,fit?.let { it.width+pad } ?: span)
    }.coerceAtMost(screen)
    val center=when(anchor) {
        Anchor.AUTO -> if(shape==Shape.BAR) screen/2 else cutout?.centerX ?: screen/2
        Anchor.LEFT -> w/2+bar/2
        Anchor.RIGHT -> screen-w/2-bar/2
        Anchor.CENTER -> screen/2
    }
    val top=when(shape) {
        Shape.NOTCH -> 0
        Shape.BAR -> bar+4
        else -> (cutout?.centerY ?: bar/2)-h/2
    }
    val x=(center+dx-w/2).coerceIn(0,screen-w)
    val y=(top+dy).coerceAtLeast(0)
    val tw=tapWidth.coerceIn(1,screen)
    val tx=(x+w/2-tw/2).coerceIn(0,screen-tw)
    return CameraLayout(shape,x,y,w,h,minOf(line,h/3),tx,
        if(shape==Shape.BAR) maxOf(bar,y) else maxOf(bar,y+h),
        tw,if(shape==Shape.BAR) maxOf(tapHeight,h) else tapHeight,screen)
}
