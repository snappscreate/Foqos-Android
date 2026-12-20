package com.foqos.android.service.session

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import com.foqos.android.MainActivity
import com.foqos.android.R
import com.foqos.android.receiver.TimedActionReceiver

/** Foreground alarm keeps sounding until explicitly silenced. */
class TimedActionAlarmService : Service() {
    private var ringtone: Ringtone? = null
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val item = TimedActionStore(this).read()
        if (item == null || !item.expired) {
            stopSelf()
            return START_NOT_STICKY
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = "foqos_action_alarm_v2"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(channel, "期限付きアクションのアラーム",
                    NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(null, null)
                },
            )
        }
        val stop = PendingIntent.getBroadcast(
            this, 11030, Intent(this, TimedActionReceiver::class.java).apply {
                action = TimedActionReceiver.ACTION_SILENCE
                putExtra(TimedActionReceiver.EXTRA_ACTION_ID, item.id)
            }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val home = PendingIntent.getActivity(
            this, 11031, Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Notification.Builder(this, channel) else Notification.Builder(this)
        val notification = builder
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Foqos：アクションが未完了")
            .setContentText(item.title)
            .setContentIntent(home)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .addAction(android.R.drawable.ic_media_pause, "アラームを止める", stop)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(11025, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else startForeground(11025, notification)

        if (ringtone == null) {
            runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ringtone = RingtoneManager.getRingtone(applicationContext, uri)?.apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isLooping = true
                    audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                    play()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching { ringtone?.stop() }
        ringtone = null
        super.onDestroy()
    }
}
