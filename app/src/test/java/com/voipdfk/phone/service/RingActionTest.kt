package com.voipdfk.phone.service

import android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS
import android.app.NotificationManager.INTERRUPTION_FILTER_ALL
import android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY
import android.media.AudioManager.RINGER_MODE_NORMAL
import android.media.AudioManager.RINGER_MODE_SILENT
import android.media.AudioManager.RINGER_MODE_VIBRATE
import org.junit.Assert.assertEquals
import org.junit.Test

class RingActionTest {
    @Test fun normal_rings_and_vibrates() = assertEquals(RingAction.RING_AND_VIBRATE, ringAction(RINGER_MODE_NORMAL, INTERRUPTION_FILTER_ALL))
    @Test fun vibrate_mode_only_vibrates() = assertEquals(RingAction.VIBRATE, ringAction(RINGER_MODE_VIBRATE, INTERRUPTION_FILTER_ALL))
    @Test fun silent_does_nothing() = assertEquals(RingAction.NONE, ringAction(RINGER_MODE_SILENT, INTERRUPTION_FILTER_ALL))
    @Test fun do_not_disturb_does_nothing() {
        assertEquals(RingAction.NONE, ringAction(RINGER_MODE_NORMAL, INTERRUPTION_FILTER_PRIORITY))
        assertEquals(RingAction.NONE, ringAction(RINGER_MODE_NORMAL, INTERRUPTION_FILTER_ALARMS))
    }
}
