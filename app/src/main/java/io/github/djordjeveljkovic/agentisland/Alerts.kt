package io.github.djordjeveljkovic.agentisland

import android.app.*
import android.content.*
import android.provider.Settings

internal val events=linkedMapOf("Approval" to "Approvals", "Input" to "Questions",
    "Done" to "Completed tasks", "Failed" to "Failed tasks")
internal val patterns=listOf("Off","Short","Double","Long")
private val pulses=listOf(longArrayOf(),longArrayOf(0,120),longArrayOf(0,180,90,180),longArrayOf(0,430))
internal fun defaultPattern(event:String)=if(event=="Done") 1 else 2

// Android locks a channel's audio and vibration settings after creation.
// Reuse a bounded set of profiles and leave user overrides intact.
internal fun Context.eventChannel(event:String):String {
    val opts=getSharedPreferences(prefs,0)
    val mode=if(opts.getBoolean("vibrate",true)) opts.getInt("pattern$event",defaultPattern(event)).coerceIn(pulses.indices) else 0
    val sound=opts.getBoolean("sound",true) && opts.getBoolean("sound$event",true)
    val id="event-$event-$mode-$sound"
    val manager=getSystemService(NotificationManager::class.java)!!
    if(manager.getNotificationChannel(id)==null) {
        val label=events.getValue(event)+" · "+patterns[mode]+if(sound) " + sound" else ""
        manager.createNotificationChannel(NotificationChannel(id,label,NotificationManager.IMPORTANCE_HIGH).apply {
            if(!sound) setSound(null,null)
            if(mode!=0) vibrationPattern=pulses[mode]
            enableVibration(mode!=0)
        })
    }
    return id
}

internal fun Home.channelSettings(event:String) {
    startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE,packageName)
        .putExtra(Settings.EXTRA_CHANNEL_ID,eventChannel(event)))
}

internal fun Home.previewAlert(event:String) {
    val manager=getSystemService(NotificationManager::class.java)!!
    val note=Notification.Builder(this,eventChannel(event)).setSmallIcon(R.drawable.pulse)
        .setContentTitle("Agent Island · Test").setContentText(events.getValue(event))
        .setTimeoutAfter(5000).setAutoCancel(true).build()
    manager.notify(47,note)
}
