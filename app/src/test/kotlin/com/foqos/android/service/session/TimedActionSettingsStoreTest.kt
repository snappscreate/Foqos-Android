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
            assertThat(store.start("ignored", 2, "excluded", "session", 4)).isNull()
            assertThat(store.start("ignored", 13, null, null, 0)).isNull()
            val created = store.start("ignored", 2, null, null, 0)
            assertThat(created).isNotNull()
            assertThat(created!!.title).isEqualTo("運動する")
            assertThat(store.start("ignored", 2, null, null, 0)).isNull()
            assertThat(store.completeIfCurrent(created.id)).isTrue()
            assertThat(store.read()).isNull()
        } finally {
            store.clear()
        }
    }
}
