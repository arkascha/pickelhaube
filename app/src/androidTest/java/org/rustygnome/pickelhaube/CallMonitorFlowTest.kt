package org.rustygnome.pickelhaube

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

/** The demo box' call monitor switched off and on again from the settings. */
@RunWith(AndroidJUnit4::class)
class CallMonitorFlowTest : FlowTest() {

    @Test
    fun stoppedAndStartedAgain() {
        setUpDemoBox()
        compose.onNode(labelled(text(R.string.settings))).performClick()
        openSettingsSection(text(R.string.settings_call_status))
        awaitText(R.string.call_monitor_state_on)
        awaitBoxIdle()

        // Either way asked first: it changes the box.
        change(R.string.call_monitor_stop, R.string.call_monitor_confirm_off_title, R.string.call_monitor_switch_off)
        awaitText(R.string.call_monitor_state_off)
        awaitBoxIdle()

        change(R.string.call_monitor_start, R.string.call_monitor_confirm_title, R.string.call_monitor_switch_on)
        awaitText(R.string.call_monitor_done_title)
        button(R.string.close).performClick()
        awaitText(R.string.call_monitor_state_on)
    }

    @Test
    fun staysListedWithTheAppsSwitchOff() {
        setUpDemoBox()
        compose.onNode(labelled(text(R.string.settings))).performClick()
        openSettingsSection(text(R.string.settings_call_status))
        awaitText(R.string.call_monitor_state_on)
        compose.onNode(hasContentDescription(text(R.string.settings_call_status_switch)) and isToggleable()).performScrollTo().performClick()
        awaitText(R.string.call_monitor_state_on_unused)
    }

    private fun button(label: Int) = compose.onNode(hasText(text(label)) and hasClickAction())

    private fun change(button: Int, title: Int, confirm: Int) {
        button(button).performScrollTo().performClick()
        awaitText(title)
        button(confirm).performClick()
    }
}
