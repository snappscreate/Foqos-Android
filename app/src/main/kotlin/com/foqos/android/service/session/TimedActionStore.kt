package com.foqos.android.service.session

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.foqos.android.receiver.TimedActionReceiver
import org.json.JSONObject
import java.util.UUID

/** One active user-declared task/deadline, shared across block screens. */
data class TimedAction(
    val id: String,
    val title: String,
    val deadlineMillis: Long,
    val targetProfileId: String?,
    val targetSessionId: String?,
    val pauseMinutes: Int,
    val proof: TimedActionProof = TimedActionProof.MANUAL,
    val credentialCode: String? = null,
    val expired: Boolean = false,
)

class TimedActionStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("timed_action_challenge_v1", Context.MODE_PRIVATE)

    fun read(): TimedAction? = runCatching {
        val raw = prefs.getString("active", null) ?: return null
        val json = JSONObject(raw)
        TimedAction(
            id = json.getString("id"),
            title = json.getString("title"),
            deadlineMillis = json.getLong("deadline"),
            targetProfileId = json.optString("profile").takeIf { it.isNotBlank() },
            targetSessionId = json.optString("session").takeIf { it.isNotBlank() },
            pauseMinutes = json.optInt("pause", 0),
            proof = runCatching { TimedActionProof.valueOf(json.optString("proof")) }
                .getOrDefault(TimedActionProof.MANUAL),
            credentialCode = json.optString("credential_code").takeIf { it.isNotBlank() },
            expired = json.optBoolean("expired", false),
        )
    }.getOrNull()

    fun start(
        deadlineMinutes: Int,
        targetProfileId: String?,
        targetSessionId: String?,
        pauseMinutes: Int,
    ): TimedAction? {
        val rules = TimedActionSettingsStore(app).read()
        if (read() != null ||
            (rules.proof != TimedActionProof.MANUAL && rules.credentialCode.isNullOrBlank()) ||
            deadlineMinutes !in 1..rules.maxDeadlineMinutes ||
            pauseMinutes !in 0..rules.maxPauseMinutes ||
            (targetProfileId == null) != (targetSessionId == null) ||
            (targetProfileId == null && pauseMinutes != 0) ||
            (targetProfileId != null && targetProfileId !in rules.eligibleProfileIds)) return null
        val item = TimedAction(
            UUID.randomUUID().toString(),
            when (rules.proof) {
                TimedActionProof.MANUAL -> rules.requiredAction
                TimedActionProof.NFC -> "NFCタグをかざす"
                TimedActionProof.QR -> "QRコードを読み取る"
            },
            System.currentTimeMillis() + deadlineMinutes * 60_000L,
            targetProfileId, targetSessionId, pauseMinutes,
            proof = rules.proof,
            credentialCode = rules.credentialCode,
        )
        cancelAlarm()
        if (!persist(item)) return null
        return if (schedule(item.deadlineMillis)) item else {
            clear()
            null
        }
    }

    /** AlarmManager reservations do not survive reboot or package replacement. */
    fun restoreAlarm() {
        val item = read() ?: return
        // If reboot happened while overdue, ring promptly rather than losing the alarm.
        schedule(item.deadlineMillis)
    }

    private fun schedule(deadlineMillis: Long): Boolean = runCatching {
        val alarm = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = intent()
        val time = deadlineMillis.coerceAtLeast(System.currentTimeMillis() + 1000L)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarm.canScheduleExactAlarms())
            alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending)
        else alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending)
        true
    }.getOrDefault(false)

    /** Called only when an expired alarm is acknowledged by its Stop button. */
    fun silenceAndRepeat(id: String): Boolean {
        val action = read() ?: return false
        if (action.id != id || !action.expired) return false
        val minutes = TimedActionSettingsStore(app).read().alarmRepeatMinutes
        cancelAlarm()
        return schedule(System.currentTimeMillis() + minutes * 60_000L)
    }

    fun markExpired(id: String): TimedAction? {
        val existing = read() ?: return null
        if (existing.id != id || existing.expired || System.currentTimeMillis() < existing.deadlineMillis)
            return null
        val updated = existing.copy(expired = true)
        return if (persist(updated)) updated else null
    }

    /** Call only after a verified in-app completion; returns false once the deadline passes. */
    fun completeIfCurrent(id: String): Boolean {
        val existing = read() ?: return false
        if (existing.id != id || existing.expired || System.currentTimeMillis() >= existing.deadlineMillis)
            return false
        clear()
        return true
    }

    fun clear() {
        cancelAlarm()
        app.stopService(Intent(app, com.foqos.android.service.session.TimedActionAlarmService::class.java))
        prefs.edit().remove("active").commit()
    }

    private fun persist(item: TimedAction): Boolean =
        prefs.edit().putString("active", JSONObject().apply {
            put("id", item.id)
            put("title", item.title)
            put("deadline", item.deadlineMillis)
            put("profile", item.targetProfileId ?: "")
            put("session", item.targetSessionId ?: "")
            put("pause", item.pauseMinutes)
            put("proof", item.proof.name)
            put("credential_code", item.credentialCode ?: "")
            put("expired", item.expired)
        }.toString()).commit()

    private fun intent(): PendingIntent = PendingIntent.getBroadcast(
        app, 11023, Intent(app, TimedActionReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun cancelAlarm() {
        val alarm = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.cancel(intent())
    }
}
