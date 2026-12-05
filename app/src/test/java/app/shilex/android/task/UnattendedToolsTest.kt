package app.shilex.android.task

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The safety lines for runs nobody watches: Telegram messages and scheduled tasks. */
class UnattendedToolsTest {
    private val sending = listOf(
        "whatsapp_send", "sms_send", "email_compose", "call_contact", "reply_send", "reply_prepare",
        "calendar_add", "calendar_change", "book_tickets", "ui_type", "ui_tap_seen", "hand_to_user",
        "forget", "reminder_cancel", "automation_add", "automation_delete", "routine_save", "student_lock",
    )

    @Test fun scheduledTasksCannotTypeSendOrChangeAnything() {
        sending.forEach { assertFalse("$it must not run unattended", Capabilities.allowedUnattended(it)) }
    }

    @Test fun telegramCannotReadPersonalDataOrActForOthers() {
        (sending + listOf("recall", "notifications_check", "calendar_list", "ui_read", "ui_click", "open_app")).forEach {
            assertFalse("$it must not run from Telegram", Capabilities.allowedRemotely(it))
        }
    }

    @Test fun everyAllowedToolIsRegistered() {
        listOf("get_weather", "open_app", "youtube_search", "ui_read", "ui_click", "set_alarm", "remember").forEach {
            assertTrue(Capabilities.of(it) != null)
        }
        assertTrue(Capabilities.allowedUnattended("ui_read"))
        assertTrue(Capabilities.allowedRemotely("set_alarm"))
    }
}
