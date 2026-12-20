package com.foqos.android.service.session

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

enum class TimedActionProof { MANUAL, NFC, QR }

/** Global rules for the one-at-a-time action timer. */
data class TimedActionSettings(
    val requiredAction: String = "決めた作業を完了する",
    val proof: TimedActionProof = TimedActionProof.MANUAL,
    val credentialId: String? = null,
    val credentialCode: String? = null,
    val eligibleProfileIds: Set<String> = emptySet(),
    val defaultDeadlineMinutes: Int = 10,
    val maxDeadlineMinutes: Int = 60,
    val defaultPauseMinutes: Int = 5,
    val maxPauseMinutes: Int = 30,
    val alarmRepeatMinutes: Int = 5,
) {
    fun normalized(): TimedActionSettings {
        val maxDeadline = maxDeadlineMinutes.coerceIn(1, 1440)
        val maxPause = maxPauseMinutes.coerceIn(1, 180)
        return copy(
            requiredAction = requiredAction.trim().take(150).ifBlank { "決めた作業を完了する" },
            credentialId = if (proof == TimedActionProof.MANUAL) null else credentialId,
            credentialCode = if (proof == TimedActionProof.MANUAL) null else credentialCode,
            defaultDeadlineMinutes = defaultDeadlineMinutes.coerceIn(1, maxDeadline),
            maxDeadlineMinutes = maxDeadline,
            defaultPauseMinutes = defaultPauseMinutes.coerceIn(1, maxPause),
            maxPauseMinutes = maxPause,
            alarmRepeatMinutes = alarmRepeatMinutes.coerceIn(1, 180),
        )
    }
}

class TimedActionSettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "timed_action_settings_v1", Context.MODE_PRIVATE)

    fun read(): TimedActionSettings = runCatching {
        val json = JSONObject(prefs.getString("settings", "{}") ?: "{}")
        val ids = json.optJSONArray("eligible_profiles") ?: JSONArray()
        TimedActionSettings(
            requiredAction = json.optString("required_action", "決めた作業を完了する"),
            proof = runCatching { TimedActionProof.valueOf(json.optString("proof")) }
                .getOrDefault(TimedActionProof.MANUAL),
            credentialId = json.optString("credential_id").takeIf { it.isNotBlank() },
            credentialCode = json.optString("credential_code").takeIf { it.isNotBlank() },
            eligibleProfileIds = (0 until ids.length()).map { ids.getString(it) }.toSet(),
            defaultDeadlineMinutes = json.optInt("default_deadline", 10),
            maxDeadlineMinutes = json.optInt("max_deadline", 60),
            defaultPauseMinutes = json.optInt("default_pause", 5),
            maxPauseMinutes = json.optInt("max_pause", 30),
            alarmRepeatMinutes = json.optInt("alarm_repeat", 5),
        ).normalized()
    }.getOrDefault(TimedActionSettings())

    fun save(raw: TimedActionSettings): Boolean {
        val data = raw.normalized()
        if (data.proof != TimedActionProof.MANUAL &&
            (data.credentialId.isNullOrBlank() || data.credentialCode.isNullOrBlank())) return false
        return prefs.edit().putString("settings", JSONObject().apply {
            put("required_action", data.requiredAction)
            put("proof", data.proof.name)
            put("credential_id", data.credentialId ?: "")
            put("credential_code", data.credentialCode ?: "")
            put("eligible_profiles", JSONArray(data.eligibleProfileIds.sorted()))
            put("default_deadline", data.defaultDeadlineMinutes)
            put("max_deadline", data.maxDeadlineMinutes)
            put("default_pause", data.defaultPauseMinutes)
            put("max_pause", data.maxPauseMinutes)
            put("alarm_repeat", data.alarmRepeatMinutes)
        }.toString()).commit()
    }
}
