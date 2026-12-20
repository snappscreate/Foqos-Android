package com.foqos.android.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.foqos.android.service.session.TimedActionAlarmService
import com.foqos.android.service.session.TimedActionStore

/** Deadline alarm and the explicit acknowledgement action from its notification. */
class TimedActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val store = TimedActionStore(context)
        val action = store.read() ?: return
        if (intent.action == ACTION_SILENCE) {
            if (action.id != intent.getStringExtra(EXTRA_ACTION_ID)) return
            context.stopService(Intent(context, TimedActionAlarmService::class.java))
            store.silenceAndRepeat(action.id)
            return
        }
        // First expiry transitions to overdue. Repeat alarms keep the same task overdue.
        if (!action.expired) {
            if (store.markExpired(action.id) == null) return
        }
        val service = Intent(context, TimedActionAlarmService::class.java)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                context.startForegroundService(service)
            else context.startService(service)
        }
    }

    companion object {
        const val ACTION_SILENCE = "com.foqos.android.action.SILENCE_TIMED_ACTION"
        const val EXTRA_ACTION_ID = "action_id"
    }
}
