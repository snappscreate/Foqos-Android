package com.foqos.android.service.session

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TimedActionSettingsStoreTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun settingsPersistAndDefaultsClampWithinMax() {
        val settings = TimedActionSettings(
            requiredAction = "  机を片付ける  ",
            eligibleProfileIds = setOf("one", "two"),
            defaultDeadlineMinutes = 30,
            maxDeadlineMinutes = 15,
            defaultPauseMinutes = 20,
            maxPauseMinutes = 10,
            alarmRepeatMinutes = 7,
        )
        val store = TimedActionSettingsStore(context)
        assertThat(store.save(settings)).isTrue()
        val restored = TimedActionSettingsStore(context).read()
        assertThat(restored.requiredAction).isEqualTo("机を片付ける")
        assertThat(restored.eligibleProfileIds).containsExactly("one", "two")
        assertThat(restored.defaultDeadlineMinutes).isEqualTo(15)
        assertThat(restored.maxDeadlineMinutes).isEqualTo(15)
        assertThat(restored.defaultPauseMinutes).isEqualTo(10)
        assertThat(restored.maxPauseMinutes).isEqualTo(10)
        assertThat(restored.alarmRepeatMinutes).isEqualTo(7)
    }

    @Test fun nfcAndQrRulesPersistAndFreezeCodeOnStart() {
        val settings = TimedActionSettingsStore(context)
        val timer = TimedActionStore(context)
        timer.clear()
        try {
            for (method in listOf(TimedActionProof.NFC, TimedActionProof.QR)) {
                assertThat(settings.save(TimedActionSettings(
                    proof = method, credentialId = "credential-1",
                    credentialCode = "https://example.com/proof",
                    maxDeadlineMinutes = 10,
                ))).isTrue()
                val restored = settings.read()
                assertThat(restored.proof).isEqualTo(method)
                assertThat(restored.credentialId).isEqualTo("credential-1")
                val active = timer.start(2, null, null, 0)
                assertThat(active).isNotNull()
                assertThat(active!!.proof).isEqualTo(method)
                assertThat(active.credentialCode).isEqualTo("https://example.com/proof")
                assertThat(timer.read()!!.proof).isEqualTo(method)
                timer.clear()
            }
            assertThat(settings.save(TimedActionSettings(proof = TimedActionProof.NFC)))
                .isFalse()
        } finally { timer.clear() }
    }

    @Test fun onlyOneRunningActionAndEligibleReward() {
        val store = TimedActionStore(context)
        store.clear()
        val settings = TimedActionSettingsStore(context)
        settings.save(TimedActionSettings(
            requiredAction = "運動する",
            eligibleProfileIds = setOf("eligible"),
            maxDeadlineMinutes = 12,
            maxPauseMinutes = 8,
        ))
        try {
            assertThat(store.start(2, "excluded", "session", 4)).isNull()
            assertThat(store.start(13, null, null, 0)).isNull()
            val created = store.start(2, null, null, 0)
            assertThat(created).isNotNull()
            assertThat(created!!.title).isEqualTo("運動する")
            assertThat(store.start(2, null, null, 0)).isNull()
            assertThat(store.completeIfCurrent(created.id)).isTrue()
            assertThat(store.read()).isNull()
        } finally {
            store.clear()
        }
    }
}
