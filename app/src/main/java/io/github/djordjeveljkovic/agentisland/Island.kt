package io.github.djordjeveljkovic.agentisland

import android.app.*
import android.animation.ValueAnimator
import android.view.animation.PathInterpolator
import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.util.TypedValue
import android.view.*
import android.widget.*
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.*

private val mint=0xff58e8c8.toInt()
private val amber=0xffffc269.toInt()
private val muted=0xffa9b3c2.toInt()
private val ink=0xff0b0d12.toInt()
private fun now()=SystemClock.elapsedRealtime()

enum class SizeSetting(val label:String,val low:Int,val high:Int,val initial:Int) {
    Diameter("Height / diameter",24,200,64),
    Span("Pill, notch or bar width",48,780,176),
    Stroke("Outline thickness",2,12,4),
    TouchWidth("Tap width",120,320,152),
    TouchHeight("Tap height",32,144,62);
    fun read(store:SharedPreferences)=store.getInt(name,initial).coerceIn(low,high)
}

class Task(val row:JSONArray,val tap:PendingIntent?=null) {
    val phase=row.getString(0)
    val title=row.getString(1)
    val path=row.getString(2)
    val start=row.getLong(3)
    val detail=row.optString(4,phase)
    val end=row.optLong(5)
    val id=row.optString(6,"preview")
    val finished=end>0
    val color get()=when(phase) {
        "Working","Done","Connecting" -> mint
        "Failed" -> 0xffff818d.toInt()
        "Approval","Approve","Allow?" -> amber
        "Input","Answer" -> 0xffc4a7ff.toInt()
        else -> amber
    }
    val time get()=SimpleDateFormat("HH:mm",Locale.getDefault()).format(Date(if(finished) end else start))
}

class Island private constructor(ctx:Context):ContextWrapper(ctx) {
    companion object {
        private var instance:Island?=null
        fun get(ctx:Context)=instance ?: Island(ctx.applicationContext).also { instance=it }
    }
    private val main=Handler(Looper.getMainLooper())
    private val prefs=getSharedPreferences("display",0)
    private val wm=getSystemService(WindowManager::class.java)!!
    private val lock=getSystemService(KeyguardManager::class.java)!!
    private val history=mutableListOf<Task>()
    private val seen=LinkedHashSet<String>()
    private var direct=listOf<Task>()
    private var pushes=listOf<Task>()
    private var directUntil=0L
    private var pushUntil=0L
    private var active=listOf<Task>()
    private var root:LinearLayout?=null
    private var head:Header?=null
    private var expanded=false
    private var unread=prefs.getBoolean("resultDot",false)
    private var sheet:LinearLayout?=null
    private var animation:ValueAnimator?=null
    private var signature=""
    private var showAll=false
    private var filter=PanelFilter.ALL
    private val widthPx get()=minOf((420*resources.displayMetrics.density).toInt(),camera.screen-48)
    private val barHeight get()=camera.touchY
    private val targetBottom get()=camera.bottom
    private fun measureCamera():CameraLayout {
        val metrics=wm.maximumWindowMetrics
        val insets=metrics.windowInsets
        val bar=insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
            .coerceAtLeast((24*resources.displayMetrics.density).toInt())
        val rect=insets.displayCutout?.boundingRectTop?.takeUnless { it.isEmpty }
        val opening=rect?.let { Opening(it.centerX(),it.centerY(),it.width(),it.height(),it.top) }
        return placeCamera(metrics.bounds.width(),bar,opening,
            Shape.entries[prefs.getInt("shape",0)],Anchor.entries[prefs.getInt("anchor",0)],
            SizeSetting.Diameter.read(prefs),SizeSetting.Span.read(prefs),SizeSetting.Stroke.read(prefs),
            prefs.getInt("ringX",0),prefs.getInt("ringY",0),
            SizeSetting.TouchWidth.read(prefs),SizeSetting.TouchHeight.read(prefs))
    }
    internal var camera=measureCamera()
        private set
    private fun window(label:String)=WindowManager.LayoutParams(1,1,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT).apply {
        gravity=Gravity.LEFT or Gravity.TOP
        layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        setFitInsetsTypes(0)
        title=label
    }
    private val params=window("Agent Island")
    private val drawing=window("Activity indicator").apply {
        flags=flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
    }
    private fun position() {
        params.x=camera.touchX
        params.y=camera.touchY
        params.width=camera.touchWidth
        params.height=camera.touchHeight
        drawing.x=minOf(camera.x,camera.touchX)
        drawing.width=maxOf(camera.x+camera.width,camera.touchX+camera.touchWidth)-drawing.x
        drawing.height=targetBottom
    }
    init {
        val saved=JSONArray(prefs.getString("recent","[]"))
        for(i in 0 until saved.length()) history.add(Task(saved.getJSONArray(i)))
        seen.addAll(prefs.getString("seen","").orEmpty().split('\n'))
    }
    private fun save() {
        val data=JSONArray()
        history.forEach { data.put(it.row) }
        prefs.edit().putString("recent",data.toString()).putString("seen",seen.joinToString("\n")).apply()
    }
    private fun retain(tasks:List<Task>) {
        var changed=false
        for(t in tasks.filter { it.finished }) {
            if(!seen.add(t.id)) continue
            changed=true
            val duplicate=history.firstOrNull { it.title==t.title && it.path.isEmpty()!=t.path.isEmpty() && kotlin.math.abs(t.end-it.end)<60000 }
            if(duplicate!=null) {
                if(t.path.isEmpty()) continue
                history.remove(duplicate)
            }
            history.add(t)
        }
        if(changed) {
            history.sortByDescending { it.end }
            while(history.size>30) history.removeLast()
            while(seen.size>200) seen.remove(seen.first())
            save()
        }
    }
    fun recentResults():List<Task> = history.toList()
    fun markResults() {
        if(!expanded && !unread) {
            unread=true
            prefs.edit().putBoolean("resultDot",true).apply()
            head?.invalidate()
        }
    }
    fun local(tasks:List<Task>) {
        retain(tasks)
        direct=tasks.filterNot { it.finished }
        directUntil=now()+45000
        update()
    }
    fun remote(tasks:List<Task>,ttl:Long) {
        retain(tasks)
        pushes=tasks.filterNot { it.finished }
        pushUntil=now()+ttl
        update()
    }
    fun alert(task:Task,ttl:Long) {
        if(task.finished) { retain(listOf(task)); update() } else remote(listOf(task),ttl)
    }
    private var calibrating=false
    fun calibrate(enabled:Boolean) {
        calibrating=enabled
        update()
    }
    private val tick=Runnable { update() }
    private fun update() {
        main.removeCallbacks(tick)
        active=when {
            now()<directUntil -> direct
            now()<pushUntil -> pushes
            else -> emptyList()
        }
        if(!calibrating && active.isEmpty() && (history.isEmpty() || !prefs.getBoolean("idleRing",true) || !prefs.getBoolean("showRecent",true))) { hide(); return }
        val previous=camera
        camera=measureCamera()
        if(!lock.isKeyguardLocked && resources.configuration.orientation==1 && prefs.getBoolean("island",true)
            && Settings.canDrawOverlays(this)) {
            if(root==null) attach()
            else if(previous!=camera) {
                position()
                wm.updateViewLayout(root!!,params)
                wm.updateViewLayout(head!!,drawing)
                sheet?.let { panel ->
                    val layout=panel.layoutParams as WindowManager.LayoutParams
                    layout.y=targetBottom
                    layout.width=widthPx
                    wm.updateViewLayout(panel,layout)
                }
            }
            if(expanded) populate()
            head?.invalidate()
        } else hide()
        main.postDelayed(tick,700)
    }
    private fun hide() {
        removeSheet()
        root?.let { wm.removeViewImmediate(it) }
        head?.let { wm.removeViewImmediate(it) }
        head=null; root=null; expanded=false; signature=""
    }
    private fun rounded(color:Int,r:Float)=GradientDrawable().apply { setColor(color); cornerRadius=r }
    private fun attach() {
        position()
        val panel=LinearLayout(this).apply {
            contentDescription="Agent Island, expand or collapse"
            setOnClickListener { if(prefs.getBoolean("touchFeedback",true)) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); toggle() }
        }
        val visual=Header()
        try {
            wm.addView(visual,drawing)
            head=visual
            wm.addView(panel,params)
            root=panel
        } catch(_:WindowManager.BadTokenException) { hide() }
          catch(_:SecurityException) { hide() }
    }
    private fun removeSheet() {
        animation?.cancel()
        animation=null
        sheet?.let { wm.removeViewImmediate(it) }
        sheet=null
        signature=""
    }
    private fun reveal(panel:View,opening:Boolean) {
        animation?.cancel()
        val initial=panel.clipBounds?.bottom?.toFloat()?.div(panel.height.coerceAtLeast(1)) ?: if(opening) 0f else 1f
        animation=ValueAnimator.ofFloat(initial, if(opening) 1f else 0f).apply {
            duration=if(!prefs.getBoolean("animatePanel",true)) 0L else if(opening) 270L else 195L
            interpolator=PathInterpolator(.22f,.75f,.22f,1f)
            addUpdateListener {
                val f=it.animatedValue as Float
                panel.clipBounds=Rect(0,0,panel.width,(panel.height*f).toInt())
                panel.alpha=0.5f+f*0.5f
                if(f>=1f) panel.clipBounds=null
                if(f==0f && !opening) panel.post { if(!expanded && sheet===panel) removeSheet() }
            }
            start()
        }
    }
    fun showFromNotification():Boolean {
        update()
        if(root==null || (active.isEmpty() && (history.isEmpty() || !prefs.getBoolean("idleRing",true) || !prefs.getBoolean("showRecent",true)))) return false
        if(!expanded) toggle()
        return sheet!=null
    }
    private fun toggle() {
        if(root==null || (active.isEmpty() && (history.isEmpty() || !prefs.getBoolean("idleRing",true) || !prefs.getBoolean("showRecent",true)))) return
        expanded=!expanded
        head?.invalidate()
        if(!expanded) { sheet?.let { reveal(it,false) }; return }
        removeSheet()
        val panel=object:LinearLayout(this@Island) {
            override fun dispatchTouchEvent(e:MotionEvent):Boolean {
                if(e.action==MotionEvent.ACTION_OUTSIDE && expanded &&
                    (e.rawY<=0 || e.rawY>targetBottom || e.rawX<camera.touchX || e.rawX>camera.touchX+camera.touchWidth)) toggle()
                return super.dispatchTouchEvent(e)
            }
        }
        panel.orientation=LinearLayout.VERTICAL
        panel.background=rounded(ink,68f).apply { setStroke(2,0xff30343e.toInt()) }
        panel.clipToOutline=true
        panel.addView(panelHeader({
            hide()
            startActivity(Intent(this,Home::class.java).putExtra("alerts",true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        }) { if(expanded) toggle() },-1,-2)
        filter=PanelFilter.ALL
        showAll=false
        panel.clipBounds=Rect()
        sheet=panel
        populate()
        val layout=WindowManager.LayoutParams().apply {
            copyFrom(params)
            gravity=Gravity.CENTER_HORIZONTAL or Gravity.TOP; x=0
            width=widthPx; height=-2; y=targetBottom
            flags=flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
            title="Agent Tasks"
        }
        try {
            wm.addView(panel,layout)
            unread=false
            prefs.edit().putBoolean("resultDot",false).apply()
            head?.invalidate()
            panel.post { if(sheet===panel && expanded) reveal(panel,true) }
        } catch(_:RuntimeException) { sheet=null; expanded=false; signature="" }
    }
    private fun open(t:Task) {
        if(expanded) toggle()
        try {
            if(t.tap!=null) t.tap.send()
            else {
                val uri=if(t.path.isBlank()) "t3code:///" else "t3code:///threads/"+t.path
                startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(uri)).setPackage("com.t3tools.t3code").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        } catch(_:Exception) { Toast.makeText(this,"Open T3 Code to view this thread",Toast.LENGTH_SHORT).show() }
    }
    private fun populate() {
        val panel=sheet ?: return
        val recent=if(prefs.getBoolean("showRecent",true)) history else emptyList()
        if(recent.isEmpty() || active.isEmpty()) filter=PanelFilter.ALL
        val key="$filter:$showAll:"+(active+recent).joinToString { it.row.toString() }
        if(signature==key) return
        val offset=if(signature.isEmpty()) 0 else panel.getChildAt(panel.childCount-1)?.scrollY ?: 0
        signature=key
        if(panel.childCount>1) panel.removeViews(1,panel.childCount-1)
        if(recent.isNotEmpty() && active.isNotEmpty()) {
            val tabs=filters(filter,active.size,recent.size,active.count { it.needsAction }) { selected ->
                if(filter!=selected) {
                    filter=selected
                    showAll=false
                    signature=""
                    populate()
                }
            }
            val inset=(resources.displayMetrics.density*10).toInt()
            panel.addView(tabs,LinearLayout.LayoutParams(-1,-2).apply { setMargins(inset,0,inset,inset/2) })
        }
        val scroll=taskList(if(filter==PanelFilter.RECENT) emptyList() else active,
            if(filter==PanelFilter.LIVE) emptyList() else recent,showAll,filter==PanelFilter.RECENT,::open,
            { history.clear(); save(); update() },
            { showAll=!showAll; populate() })
        panel.addView(scroll,-1,-2)
        scroll.post { scroll.scrollTo(0,offset) }
    }
    inner class Header:View(this@Island) {
        private val p=Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap=Paint.Cap.ROUND }
        private val path=Path()
        private val segment=Path()
        private val measure=PathMeasure()
        private val box=RectF()
        override fun onDraw(c:Canvas) {
            val t=active.firstOrNull { it.needsAction } ?: active.firstOrNull() ?: history.firstOrNull()
            if(!calibrating && t==null) return
            val g=camera
            if(calibrating && prefs.getBoolean("previewArea",true)) {
                p.style=Paint.Style.FILL
                p.color=0x554171df
                val left=(g.touchX-drawing.x).toFloat()
                c.drawRect(left,0f,left+g.touchWidth,barHeight.toFloat(),p)
                p.color=0x8058e8c8.toInt()
                c.drawRect(left,barHeight.toFloat(),left+g.touchWidth,height.toFloat(),p)
            }
            val x=(g.x-drawing.x).toFloat()
            box.set(x,g.y.toFloat(),x+g.width,g.y+g.height.toFloat())
            val line=g.stroke.toFloat()
            box.inset(line*.65f,line*.65f)
            val r=(g.radius-line*.65f).coerceAtLeast(0f)
            path.rewind()
            if(g.shape==Shape.NOTCH) {
                path.addRoundRect(box,floatArrayOf(0f,0f,0f,0f,r,r,r,r),Path.Direction.CW)
            } else path.addRoundRect(box,r,r,Path.Direction.CW)
            if(prefs.getBoolean("fill",true)) {
                p.style=Paint.Style.FILL
                p.color=Color.BLACK
                c.drawPath(path,p)
            }
            p.style=Paint.Style.STROKE
            p.strokeWidth=line
            p.color=0xff233331.toInt()
            c.drawPath(path,p)
            p.color=t?.color ?: mint
            if(calibrating || t==null || t.finished || !prefs.getBoolean("motion",true)) {
                c.drawPath(path,p)
            } else if(t.needsAction) {
                val pulse=(1f+kotlin.math.sin((now()%1600)*Math.PI/800).toFloat())/2f
                p.strokeWidth=line*(.8f+.45f*pulse)
                p.alpha=140+(115*pulse).toInt()
                c.drawPath(path,p)
                postInvalidateDelayed(40)
            } else {
                val period=when(prefs.getInt("speed",1)){0->3200;2->950;else->1800}
                measure.setPath(path,true)
                val len=measure.length
                val start=(now()%period)*len/period
                val end=start+.65f*len
                segment.rewind()
                measure.getSegment(start,minOf(end,len),segment,true)
                if(end>len) measure.getSegment(0f,end-len,segment,true)
                c.drawPath(segment,p)
                postInvalidateDelayed(40)
            }
            if(unread && !calibrating && prefs.getBoolean("dot",true)) {
                val radius=minOf(8f,g.height/5f)
                val right=box.right-maxOf(radius,r*.28f)
                val top=box.top+maxOf(radius,r*.28f)
                p.style=Paint.Style.FILL
                p.color=Color.BLACK
                c.drawCircle(right,top,radius+1,p)
                p.color=if(history.firstOrNull()?.phase=="Failed") 0xffff818d.toInt() else 0xffffcc57.toInt()
                c.drawCircle(right,top,radius,p)
            }
        }
    }
}
