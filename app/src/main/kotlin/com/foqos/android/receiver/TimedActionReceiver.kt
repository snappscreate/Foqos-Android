package com.foqos.android.receiver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.foqos.android.MainActivity
import com.foqos.android.service.session.TimedActionStore

/** Ring when an action has not been confirmed before its persisted deadline. */
class TimedActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = TimedActionStore(context).read() ?: return
        val expired = TimedActionStore(context).markExpired(action.id) ?: return
        val notifications = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "foqos_action_deadline"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notifications.createNotificationChannel(NotificationChannel(
                channelId, "アクション期限", NotificationManager.IMPORTANCE_HIGH,
            ))
        }
        val open = PendingIntent.getActivity(context, 11024,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            android.app.Notification.Builder(context, channelId)
        else android.app.Notification.Builder(context)
        val notice = builder.setSmallIcon(com.foqos.android.R.mipmap.ic_launcher)
            .setContentTitle("Foqos：アクションの期限切れ")
            .setContentText("「${expired.title}」が制限時間内に完了しなかったよ")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { notifications.notify(11025, notice) }
        val pending = goAsync()
        val ringtone = runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            RingtoneManager.getRingtone(context.applicationContext, uri)?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                play()
            }
        }.getOrNull()
        Handler(Looper.getMainLooper()).postDelayed({
            runCatching { ringtone?.stop() }
            pending.finish()
        }, 7_000L)
    }
}
