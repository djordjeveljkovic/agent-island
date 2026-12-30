package io.github.djordjeveljkovic.agentisland

import android.app.*
import android.service.notification.*
import android.content.*
import android.graphics.*
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*
import org.json.JSONArray
import android.util.Base64

private const val channel = "progress"
internal const val prefs = "display"
class Home : Activity() {
    override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray) {
        super.onRequestPermissionsResult(code,permissions,results)
        if(code==431) { NetworkFeed.current?.reconnect(); renderSettings() }
    }
    override fun onPause() {
        Island.get(this).calibrate(false)
        super.onPause()
    }
    override fun onResume() {
        super.onResume()
        renderSettings()
    }
}

// An activity PendingIntent lets SystemUI close the shade before showing the list.
class ShowTasks : Activity() {
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        if(!Island.get(this).showFromNotification()) {
            val path=intent.getStringExtra("thread").orEmpty()
            if(path.isNotBlank()) {
                try {
                    startActivity(threadIntent(path).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch(_:ActivityNotFoundException) {
                    Toast.makeText(this,"T3 Code is unavailable",Toast.LENGTH_SHORT).show()
                }
            }
        }
        finish()
    }
}

private fun threadIntent(path:String)=Intent(Intent.ACTION_VIEW,Uri.parse("t3code:///threads/"+path))
    .setPackage("com.t3tools.t3code")

class Live : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val display by lazy { Island.get(this) }
    private var real = false

    override fun onBind(i:Intent?) = null
    private val expire = Runnable { stopSelf() }
    override fun onStartCommand(i:Intent?, flags:Int,id:Int):Int {
        val demo = i?.getBooleanExtra("demo",false) == true
        if (demo && real) return START_NOT_STICKY
        val incoming = if(demo) JSONArray().put(JSONArray().put("Working").put("Island preview").put("").put(System.currentTimeMillis()))
            else JSONArray(String(Base64.decode(i!!.getStringExtra("data"), Base64.URL_SAFE)))
        val tasks = (0 until incoming.length()).map { Task(incoming.getJSONArray(it)) }
        display.local(tasks)
        val live=tasks.filterNot { it.finished }
        if(live.isEmpty()) { stopSelf(); return START_NOT_STICKY }
        real = !demo
        val ttl=if(demo) 12000L else 45000L
        val note=activityCard(live,demo,ttl)
        startForeground(42,note)

        main.removeCallbacks(expire); main.postDelayed(expire,ttl)

        return START_NOT_STICKY
    }
    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        display.local(emptyList())
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}

private fun Context.activityCard(live:List<Task>,demo:Boolean,ttl:Long):Notification {
        val hero=live.first()
        val count=live.size
        val waiting=live.count { it.phase=="Approval" || it.phase=="Input" }
        val chip=when(hero.phase) {
            "Approval" -> "Approve"
            "Input" -> "Answer"
            else -> "$count live"
        }
        val inline=getSharedPreferences(prefs,0).getBoolean("expandInTray",true)
        val summary=when {
            waiting==1 -> "1 needs you"
            waiting>1 -> "$waiting need you"
            count==1 -> "1 agent working"
            else -> "$count agents working"
        }
        val title="Agent Island  ·  "+when {
            hero.phase=="Approval" -> "Approval needed"
            hero.phase=="Input" -> "Question for you"
            count>1 -> summary
            else -> hero.detail.substringBefore(" · ")
        }
        val action=hero.detail.substringAfter(" · ")
        val body=if(count==1 && action!="Working") "$action  ·  ${hero.title}" else hero.title
        val details=android.text.SpannableStringBuilder()
        for(t in live.take(4)) {
            if(details.isNotEmpty()) details.append("\n")
            val from=details.length
            details.append(t.title)
            details.setSpan(android.text.style.StyleSpan(Typeface.BOLD),from,details.length,33)
            details.append("\n")
            details.append(if(count==1) t.detail.substringAfter(" · ") else t.detail)
            details.append("   ·   Since ").append(t.time)
        }
        if(count>4) details.append("\n+ ${count-4} more in the task list")
        if(inline && count<=2 && !demo && getSharedPreferences(prefs,0).getBoolean("showRecent",true)) {
            val recent=Island.get(this).recentResults().filter { it.path !in live.map { task -> task.path } }.take(3-count)
            if(recent.isNotEmpty()) {
                details.append("\n\n")
                val heading=details.length
                details.append("Recent")
                details.setSpan(android.text.style.StyleSpan(Typeface.BOLD),heading,details.length,33)
                for(task in recent) {
                    details.append("\n").append(task.time).append("  ·  ").append(task.phase)
                        .append("  ·  ").append(task.title)
                }
            }
        }
        val nm=getSystemService(NotificationManager::class.java)!!
        nm.createNotificationChannel(NotificationChannel(channel,"Agent Island activity",NotificationManager.IMPORTANCE_DEFAULT).apply {
            setSound(null,null); enableVibration(false); setShowBadge(false)
        })
        val flagsPI=PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open=hero.tap ?: PendingIntent.getActivity(this,1,if(demo) Intent(this,Home::class.java) else threadIntent(hero.path),flagsPI)
        val expand=PendingIntent.getActivity(this,2,Intent(this,ShowTasks::class.java)
            .putExtra("thread",hero.path).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),flagsPI)
        val publicNote=Notification.Builder(this,channel)
            .setSmallIcon(R.drawable.pulse).setContentTitle("Agent Island")
            .setContentText(summary).setShowWhen(false).setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC).build()
        val builder=Notification.Builder(this,channel)
            .setSmallIcon(R.drawable.pulse).setColor(hero.color)
            .setContentTitle(title).setContentText(body)
            .setStyle(Notification.BigTextStyle().setBigContentTitle(title).bigText(details))
            .setContentIntent(expand)
            .addAction(Notification.Action.Builder(null,"View tasks",expand).build())
            .addAction(Notification.Action.Builder(null,if(demo) "Settings" else "Open T3 Code",open).build())
            .setPublicVersion(publicNote)
            .setOnlyAlertOnce(true).setOngoing(true).setColorized(false)
            .apply {
                // Early Android 16 images lack the promoted notification APIs.
                if(!inline && Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1) try {
                    setRequestPromotedOngoing(true)
                    setShortCriticalText(chip)
                } catch(_:NoSuchMethodError) { /* Keep the standard expandable card. */ }
            }
            .setWhen(hero.start).setShowWhen(false).setUsesChronometer(false)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .apply {
                setTimeoutAfter(ttl)
            }

        return builder.build()
}

class Mirror : NotificationListenerService() {
    private val display by lazy { Island.get(this) }
    private var since = 0L
    private var key: String? = null
    private val handler = Handler(Looper.getMainLooper())
    private val restore = Runnable { sync() }
    private fun isT3(n:StatusBarNotification) = n.packageName == "com.t3tools.t3code"
    private fun sync() {
        val card = activeNotifications?.takeIf { getSharedPreferences(prefs,0).getBoolean("mirror",true) }?.firstOrNull { isT3(it) && it.notification.channelId=="agent-activity" }
        if(card!=null) render(card) else { key=null; since=0; display.remote(emptyList(),0) }
    }
    private val feed by lazy { NetworkFeed(this,::receiveFeed) }
    private fun receiveFeed(tasks:List<Task>) {
        display.local(tasks)
        val live=tasks.filterNot { it.finished }
        val manager=getSystemService(NotificationManager::class.java)!!
        resultAlerts(manager,tasks,live.size)
        val options=getSharedPreferences(prefs,0)
        val pending=live.filter { it.phase=="Approval" || it.phase=="Input" }
            .filter { options.getBoolean("alert"+it.phase,true) }
            .associateBy { it.id+"-"+it.phase }
        val old=options.getStringSet("pendingAlerts",emptySet()).orEmpty()
        for(tag in old-pending.keys) manager.cancel(tag,45)
        for((tag,task) in pending) {
            val open=PendingIntent.getActivity(this,6,threadIntent(task.path).setIdentifier(tag),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val note=Notification.Builder(this,eventChannel(task.phase))
                .setSmallIcon(R.drawable.pulse).setColor(task.color)
                .setContentTitle(if(task.phase=="Approval") "Agent Island · Approval needed" else "Agent Island · Question for you")
                .setContentText(task.title).setContentIntent(open).setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE).setOnlyAlertOnce(true)
                .setTimeoutAfter(45000).build()
            if(tag !in old || manager.activeNotifications.any { it.id==45 && it.tag==tag })
                manager.notify(tag,45,note)
        }
        if(old!=pending.keys) options.edit().putStringSet("pendingAlerts",pending.keys.toSet()).apply()
        if(live.isEmpty() || !options.getBoolean("tray",true)) manager.cancel(43)
        else manager.notify(43,activityCard(live,false,45000L))
    }
    private fun resultAlerts(manager:NotificationManager,tasks:List<Task>,running:Int) {
        val config=getSharedPreferences(prefs,0)
        val key="notifiedRuns"
        val initial=!config.contains(key)
        val seen=LinkedHashSet(config.getString(key,"").orEmpty().lines())
        val now=System.currentTimeMillis()
        // On the first upgrade include recent outcomes already received by the previous build.
        val source=if(initial) display.recentResults()+tasks else tasks
        val newResults=source.filter { it.finished && it.path.isNotBlank() &&
            it.phase in listOf("Done","Failed") && now-it.end in -60000L..600000L }
            .sortedBy { it.end }.filter { seen.add(it.id) }
        if(!initial && newResults.isEmpty()) return
        while(seen.size>250) seen.remove(seen.first())
        if(newResults.isNotEmpty()) display.markResults()
        if(config.getBoolean("sessionResults",true) && newResults.isNotEmpty()) {
            manager.createNotificationChannel(NotificationChannel(channel,"Agent Island activity",NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null,null); enableVibration(false); setShowBadge(false) })
            for(t in newResults) {
                if(!config.getBoolean("alert"+t.phase,true)) continue
                val channelId=eventChannel(t.phase)
                val failed=t.phase=="Failed"
                val status=if(failed) "Failed" else "Finished"
                val minutes=(t.end-t.start).coerceAtLeast(0)/60000
                val duration=when {
                    minutes==0L -> "under 1 min"
                    minutes<60 -> "$minutes min"
                    else -> "${minutes/60} h ${minutes%60} min"
                }
                val rest=if(running==0) "No active tasks" else "$running still running"
                val detail=t.detail.substringBefore(" · ")+"  ·  "+duration+"  ·  "+rest
                val title="Agent Island  ·  "+status
                val target=PendingIntent.getActivity(this,3,threadIntent(t.path).setIdentifier(t.id),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val publicNote=Notification.Builder(this,channelId).setSmallIcon(R.drawable.pulse)
                    .setContentTitle(title).setContentText(rest).build()
                val result=Notification.Builder(this,if(initial || now-t.end>60000L) channel else channelId)
                    .setSmallIcon(R.drawable.pulse).setColor(t.color)
                    .setContentTitle(title).setContentText(t.title)
                    .setStyle(Notification.BigTextStyle().bigText(t.title+"\n"+detail))
                    .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(publicNote)
                    .setWhen(t.end).setShowWhen(true).setAutoCancel(true).setOnlyAlertOnce(true)
                    .setContentIntent(target).build()
                manager.notify("result-"+t.id,44,result)
            }
        }
        config.edit().putString(key,seen.joinToString("\n")).apply()
    }
    override fun onListenerConnected() { sync(); feed.start() }
    override fun onListenerDisconnected() { feed.stop(); handler.removeCallbacksAndMessages(null); display.remote(emptyList(),0) }
    override fun onDestroy() { onListenerDisconnected(); super.onDestroy() }
    override fun onNotificationRemoved(n:StatusBarNotification) {
        if(isT3(n) && n.key==key) { key=null; since=0; display.remote(emptyList(),0) }
    }
    override fun onNotificationPosted(n:StatusBarNotification) {
        if(!isT3(n) || !getSharedPreferences(prefs,0).getBoolean("mirror",true)) return
        when(n.notification.channelId) {
            "agent-activity" -> render(n)
            "agent-alerts" -> if(n.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0) {
                val title = n.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                val body = n.notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
                val phase = when {
                    Regex("(?i)failed|failure").containsMatchIn(title) -> "Failed"
                    Regex("(?i)finished|completed|done").containsMatchIn(title) -> "Done"
                    else -> "Alert"
                }
                display.alert(remoteTask(n,phase,body.ifBlank { title },title),8000)
                handler.removeCallbacks(restore); handler.postDelayed(restore,8000)
            }
        }
    }
    private fun remoteTask(n:StatusBarNotification,phase:String,title:String,detail:String):Task {
        val end=if(phase in listOf("Failed","Done")) n.postTime else 0L
        return Task(JSONArray().put(phase).put(title.take(180)).put("").put(since.takeIf { it>0 } ?: n.postTime)
            .put(detail.take(120)).put(end).put(n.key+n.postTime+title),n.notification.contentIntent)
    }
    private fun render(n:StatusBarNotification) {
        if(n.key!=key || since==0L) since=n.postTime
        key=n.key
        val chip=try { n.notification.shortCriticalText.orEmpty() } catch(_:NoSuchMethodError) { "" }
        val label=when(chip) {
            "Approve" -> "Allow?"
            "Answer" -> "Input"
            "Failed","Done","Waiting" -> chip
            else -> "Working"
        }
        val terminal=label=="Failed" || label=="Done"
        val note=n.notification
        val title=note.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text=note.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: note.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val remaining=n.postTime+(note.timeoutAfter.takeIf { it>0 } ?: 600000L)-System.currentTimeMillis()
        val lines=text.lines()
        val tasks=if(lines.size>1) lines.map { line ->
            val phase=line.substringBefore(" ")
            remoteTask(n,phase,line.substringAfter(" "),phase)
        } else listOf(remoteTask(n,label,title,text.ifBlank { label }))
        display.remote(tasks,remaining)
        if(terminal) since=0
    }
}
