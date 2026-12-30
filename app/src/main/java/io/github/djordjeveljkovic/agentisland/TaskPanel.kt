package io.github.djordjeveljkovic.agentisland

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.*
import java.util.Calendar
import kotlin.math.roundToInt

private const val white = 0xfff5f7fa.toInt()
private const val secondary = 0xffa5adbe.toInt()
private const val green = 0xff58e8c8.toInt()
private const val violet = 0xffc4a7ff.toInt()
private const val graphite = 0xff1a1e27.toInt()
private const val hairline = 0xff282d38.toInt()
private typealias Params = LinearLayout.LayoutParams
private fun Context.px(dp:Int)=(dp*resources.displayMetrics.density).roundToInt()
private fun tint(color:Int,alpha:Int)=Color.argb(alpha,Color.red(color),Color.green(color),Color.blue(color))
private fun Context.surface(fill:Int, radius:Int, line:Int=0)=GradientDrawable().apply {
    cornerRadius=px(radius).toFloat()
    setColor(fill)
    if(line!=0) setStroke(2,line)
}
private fun Context.ripple(fill:Int,radius:Int,line:Int=0)=RippleDrawable(
    ColorStateList.valueOf(0x20ffffff),surface(fill,radius,line),surface(Color.WHITE,radius))
private fun Context.textLine(value:String,sp:Int,color:Int,weight:Int=400)=TextView(this).apply {
    text=value
    setTextSize(TypedValue.COMPLEX_UNIT_SP,sp.toFloat())
    setTextColor(color)
    typeface=Typeface.create(Typeface.DEFAULT,weight,false)
    maxLines=1
    includeFontPadding=false
    ellipsize=TextUtils.TruncateAt.END
    gravity=Gravity.CENTER_VERTICAL
}
private fun Context.lineBox()=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
private fun Context.column()=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
private fun flexible()=Params(0,-2,1f)
private fun Context.square(dp:Int)=Params(px(dp),px(dp))
private fun Context.rule()=View(this).apply { setBackgroundColor(hairline) }
private fun Context.caption(s:String)=textLine(s,12,secondary,650).apply { letterSpacing=.09f }
private fun Context.actionText(title:String,callback:()->Unit)=textLine(title,14,violet,550).apply {
    setPadding(px(10),0,px(10),0)
    gravity=Gravity.CENTER
    background=ripple(Color.TRANSPARENT,12)
    setOnClickListener { callback() }
}
internal val Task.needsAction get()=phase in setOf("Input","Answer","Approval","Allow?","Approve")
private fun Task.glyph()=when {
    finished -> if(phase=="Done") "done" else if(phase=="Failed") "failed" else "stop"
    phase=="Approval" || phase=="Allow?" || phase=="Approve" -> "shield"
    needsAction -> "question"
    detail.contains("Searching") -> "search"
    detail.contains("Editing") -> "edit"
    detail.contains("command",ignoreCase=true) -> "terminal"
    else -> "wave"
}

// A small, consistent line icon set drawn in a 24-unit grid.
private class Mark(ctx:Context,val name:String,val color:Int):View(ctx) {
    private val brush=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style=Paint.Style.STROKE; strokeJoin=Paint.Join.ROUND
        strokeCap=Paint.Cap.ROUND; strokeWidth=2f; color=this@Mark.color
    }
    private val path=Path()
    override fun onDraw(c:Canvas) {
        c.scale(width/24f,height/24f)
        fun poly(vararg xy:Int) {
            path.rewind()
            path.moveTo(xy[0].toFloat(),xy[1].toFloat())
            for(i in 2 until xy.size step 2) path.lineTo(xy[i].toFloat(),xy[i+1].toFloat())
            c.drawPath(path,brush)
        }
        when(name) {
            "wave" -> poly(1,12,6,12,10,4,14,20,18,12,23,12)
            "bell" -> {
                path.rewind()
                path.moveTo(4f,17f)
                path.cubicTo(8f,14f,3f,4f,12f,4f)
                path.cubicTo(21f,4f,16f,14f,20f,17f)
                path.close()
                c.drawPath(path,brush)
                poly(10,20,12,21,14,20)
            }
            "close" -> { poly(6,6,18,18); poly(18,6,6,18) }
            "done" -> poly(4,12,10,18,20,7)
            "failed" -> { poly(12,4,12,13); poly(12,18,12,19) }
            "stop" -> c.drawRoundRect(5f,5f,19f,19f,3f,3f,brush)
            "search" -> { c.drawCircle(10f,10f,7f,brush); poly(15,15,21,21) }
            "edit" -> { poly(4,20,5,15,17,3,21,7,9,19,4,20); poly(14,6,18,10) }
            "shield" -> { poly(12,2,21,6,20,14,17,19,12,22,7,19,4,14,3,6,12,2); poly(8,12,11,15,16,9) }
            "question" -> {
                path.rewind(); path.moveTo(7f,8f); path.cubicTo(7f,1f,18f,2f,17f,8f)
                path.cubicTo(17f,11f,12f,11f,12f,15f); c.drawPath(path,brush)
                poly(12,20,12,20)
            }
            else -> { poly(4,6,10,12,4,18); poly(13,18,20,18) }
        }
    }
}
private fun Context.icon(name:String,color:Int,size:Int,inner:Int)=FrameLayout(this).apply {
    background=surface(tint(color,29),size/3)
    addView(Mark(context,name,color),FrameLayout.LayoutParams(px(inner),px(inner),Gravity.CENTER))
}

internal enum class PanelFilter { ALL, LIVE, RECENT }

internal fun Context.panelHeader(settings:()->Unit,close:()->Unit)=lineBox().apply {
    setPadding(px(16),px(7),px(7),px(5))
    addView(Mark(context,"wave",green),square(22))
    addView(textLine("Agent Island",18,white,680),flexible().apply { marginStart=px(10) })
    fun button(name:String,label:String,action:()->Unit) {
        addView(FrameLayout(context).apply {
            contentDescription=label
            background=ripple(Color.TRANSPARENT,22)
            setOnClickListener { action() }
            addView(icon(name,secondary,30,18),FrameLayout.LayoutParams(px(30),px(30),Gravity.CENTER))
        },square(44))
    }
    button("bell","Notification settings",settings)
    button("close","Close task list",close)
}

internal fun Context.filters(selected:PanelFilter,live:Int,recent:Int,attention:Int,select:(PanelFilter)->Unit)=lineBox().apply {
    background=surface(0xff151923.toInt(),16)
    setPadding(px(3),px(3),px(3),px(3))
    for(key in PanelFilter.entries) {
        val on=selected==key
        val label=when(key) {
            PanelFilter.ALL -> "All"
            PanelFilter.LIVE -> "Live  $live"
            PanelFilter.RECENT -> "Recent  $recent"
        }
        val accent=if(key==PanelFilter.LIVE && attention>0) 0xffffc269.toInt() else green
        addView(textLine(label,13,if(on || (key==PanelFilter.LIVE && attention>0)) accent else secondary,600).apply {
            gravity=Gravity.CENTER
            isSelected=on
            background=ripple(if(on) tint(accent,31) else Color.TRANSPARENT,13)
            setOnClickListener { select(key) }
        },Params(0,px(39),if(key==PanelFilter.ALL) .72f else 1f))
    }
}

private fun Task.whenFinished():String {
    val startOfDay=Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY,0); set(Calendar.MINUTE,0); set(Calendar.SECOND,0); set(Calendar.MILLISECOND,0)
    }
    if(end>=startOfDay.timeInMillis) return time
    return android.text.format.DateFormat.format("MMM d",end).toString()
}

private fun Context.taskRow(t:Task,open:(Task)->Unit):View {
    val row=lineBox()
    val recent=t.finished
    val size=if(recent) 28 else 32
    val accent=if(t.needsAction) t.color else if(recent) Color.TRANSPARENT else graphite
    row.background=ripple(if(t.needsAction) tint(accent,27) else accent,16,
        if(t.needsAction) tint(accent,85) else 0)
    val pad=if(recent) 8 else 12
    row.setPadding(px(pad),px(10),px(pad),px(10))
    row.addView(icon(t.glyph(),t.color,size,if(recent) 15 else 19),square(size))
    val info=column()
    info.addView(textLine(t.title,if(recent) 15 else 16,if(recent) 0xffe0e4ec.toInt() else white,590).apply {
        maxLines=if(recent) 1 else 2
    })
    val duration=if(recent && t.end>t.start && t.start>0) {
        val minutes=(t.end-t.start)/60000
        when {
            minutes==0L -> "  ·  <1 min"
            minutes<60 -> "  ·  $minutes min"
            else -> "  ·  ${minutes/60}h ${minutes%60}m"
        }
    } else ""
    val detail=t.detail.replace(" · ","  ·  ")+duration
    info.addView(textLine(detail,13,if(recent) secondary else t.color,450).apply {
        setPadding(0,px(4),0,0)
        if(!recent) maxLines=2
    })
    row.addView(info,flexible().apply { marginStart=px(10); marginEnd=px(6) })
    if(recent) row.addView(textLine(t.whenFinished(),13,secondary,450))
    else row.addView(Chronometer(this).apply {
        base=SystemClock.elapsedRealtime()-(System.currentTimeMillis()-t.start).coerceAtLeast(0)
        setTextSize(TypedValue.COMPLEX_UNIT_SP,13f)
        typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
        fontFeatureSettings="tnum"
        setTextColor(white)
        background=surface(0x55000000,9)
        setPadding(px(7),px(4),px(7),px(4))
        start()
    })
    row.setOnClickListener { open(t) }
    return row
}

internal fun Context.taskList(active:List<Task>,history:List<Task>,showAll:Boolean,historyOnly:Boolean,
                              open:(Task)->Unit,clear:()->Unit,more:()->Unit):ScrollView {
    val list=column().apply { setPadding(px(10),0,px(10),px(10)) }
    fun section(title:String,tasks:List<Task>,color:Int,recent:Boolean=false) {
        if(tasks.isEmpty()) return
        val bar=lineBox().apply { setPadding(px(8),0,0,0) }
        bar.addView(caption(title))
        bar.addView(textLine(tasks.size.toString(),12,color,650).apply {
            background=surface(tint(color,27),10)
            gravity=Gravity.CENTER; minWidth=px(21)
            setPadding(px(5),px(2),px(5),px(2))
        },Params(-2,-2).apply { marginStart=px(7) })
        bar.addView(Space(this),Params(0,1,1f))
        if(recent) {
            val button=actionText("Clear") {}
            button.contentDescription="Clear finished tasks"
            var armed=false
            button.setOnClickListener {
                if(armed) clear() else {
                    armed=true
                    button.text="Tap to clear"
                    button.setTextColor(0xffff818d.toInt())
                    button.postDelayed({
                        armed=false
                        button.text="Clear"
                        button.setTextColor(violet)
                    },3500)
                }
            }
            bar.addView(button,-2,px(44))
        }
        list.addView(bar,-1,px(if(recent) 44 else 36))
        val limit=listOf(1,3,5,10,30)[getSharedPreferences(prefs,0).getInt("rows",1)]
        val visible=if(recent && !historyOnly && !showAll) tasks.take(limit) else tasks
        visible.forEachIndexed { index,t ->
            if(recent && index>0) list.addView(rule(),Params(-1,1).apply { marginStart=px(43); marginEnd=px(8) })
            list.addView(taskRow(t,open),Params(-1,-2).apply { if(!recent) bottomMargin=px(6) })
        }
        if(recent && !historyOnly && tasks.size>limit) {
            list.addView(actionText(if(showAll) "Show fewer" else "Show all ${tasks.size} results",more),-1,px(44))
        }
    }
    val (waiting,running)=active.partition { it.needsAction }
    section("NEEDS YOU",waiting,waiting.firstOrNull()?.color ?: violet)
    section("RUNNING",running,green)
    section("RECENT",history,secondary,true)
    if(list.childCount==0) list.addView(textLine("No active tasks",15,secondary).apply {
        gravity=Gravity.CENTER
    },-1,px(76))
    val scroll=object:ScrollView(this) {
        override fun onMeasure(w:Int,h:Int) {
            super.onMeasure(w,MeasureSpec.makeMeasureSpec(resources.displayMetrics.heightPixels*53/100,MeasureSpec.AT_MOST))
        }
    }
    scroll.addView(list)
    return scroll
}
