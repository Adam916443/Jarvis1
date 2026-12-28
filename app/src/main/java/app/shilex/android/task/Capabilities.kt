package app.shilex.android.task

/** How much harm a wrong action could do. Decides what needs the user's own confirmation. */
enum class Risk { Low, Medium, High, Financial }

/** Who finishes the job: the phone by itself, or the user in another app (Send, Pay…). */
enum class Finish { Phone, User }

/**
 * One thing the assistant may do. The model can only call tools listed here; anything else
 * is refused, so it can't invent actions or permissions.
 */
data class Capability(
    val tool: String,
    val title: String,
    val risk: Risk,
    val finish: Finish = Finish.Phone,
    /** For [Finish.User]: what the user still has to do. */
    val handover: String = "",
)

object Capabilities {
    private val all = listOf(
        Capability("open_app", "Open an app", Risk.Low),
        Capability("set_alarm", "Set an alarm", Risk.Low),
        Capability("set_timer", "Start a timer", Risk.Low),
        Capability("reminder_set", "Set a reminder", Risk.Low),
        Capability("reminders_list", "List reminders", Risk.Low),
        Capability("reminder_cancel", "Cancel a reminder", Risk.Medium),
        Capability("play_song", "Play a song", Risk.Low),
        Capability("media_control", "Control music", Risk.Low),
        Capability("device_control", "Phone controls", Risk.Low),
        Capability("get_current_datetime", "Check the time", Risk.Low),
        Capability("get_weather", "Check the weather", Risk.Low),
        Capability("youtube_search", "Search YouTube", Risk.Low),
        Capability("automation_add", "Schedule a task", Risk.Medium),
        Capability("automation_list", "List scheduled tasks", Risk.Low),
        Capability("automation_delete", "Delete a scheduled task", Risk.Medium),
        Capability("play_game", "Play a game", Risk.Medium),
        Capability("game_stop", "Stop the game", Risk.Low),
        Capability("open_web_search", "Search the web", Risk.Low),
        Capability("ui_read", "Read the screen", Risk.Medium),
        Capability("notifications_check", "Check notifications", Risk.Medium),
        Capability("watch_messages", "Watch messages", Risk.Low),
        Capability("reply_prepare", "Prepare a reply", Risk.Low),
        Capability("reply_send", "Send a reply", Risk.High),
        Capability("remember", "Remember", Risk.Low),
        Capability("recall", "Look up a note", Risk.Low),
        Capability("forget", "Forget a note", Risk.Medium),
        Capability("student_lock", "Student lock", Risk.Low),
        Capability("start_study_session", "Start a timed study session", Risk.Low),
        Capability("camera_look", "Look through the camera", Risk.Low),
        Capability("end_conversation", "End the conversation", Risk.Low),
        Capability("routine_save", "Save a routine", Risk.Low),
        Capability("routine_run", "Run a routine", Risk.Low),
        Capability("calendar_list", "Check calendar", Risk.Medium),
        Capability("calendar_add", "Add to calendar", Risk.Medium, Finish.User, "Check the event, then tap Save in Calendar."),
        Capability("calendar_change", "Change an event", Risk.Medium, Finish.User, "Check the change, then tap Save in Calendar."),
        Capability("ui_click", "Tap on screen", Risk.Medium),
        Capability("ui_tap_seen", "Tap by sight", Risk.Medium),
        Capability("ui_type", "Type on screen", Risk.Medium),
        Capability("ui_scroll", "Scroll", Risk.Low),
        Capability("ui_key", "Press a key", Risk.Low),
        Capability("hand_to_user", "Your turn", Risk.Low),
        Capability("call_contact", "Call", Risk.High, Finish.User, "Tap Call in the dialer."),
        Capability("whatsapp_send", "WhatsApp message", Risk.High, Finish.User, "Check the message, then tap Send in WhatsApp."),
        Capability("email_compose", "Email", Risk.High, Finish.User, "Check the email, then tap Send in the email app."),
        Capability("sms_send", "Text message", Risk.High, Finish.User, "Check the message, then tap Send in Messages."),
        Capability(
            "book_tickets", "Book tickets", Risk.Financial, Finish.User,
            "Check the show, seats and total, then pay in the booking app yourself. Nothing is booked until it confirms.",
        ),
    ).associateBy { it.tool }

    fun of(tool: String): Capability? = all[tool]

    /**
     * Tools that may run while the phone is locked ("Hey Jarvis" with the screen off): only
     * harmless ones that touch nothing personal and open no app. Everything else waits for
     * the user to unlock the phone.
     */
    private val lockedOk = setOf(
        "get_current_datetime", "get_weather", "set_alarm", "set_timer", "reminder_set", "media_control", "device_control",
    )

    fun allowedWhileLocked(tool: String): Boolean = tool in lockedOk

    /** What a Telegram message may do: harmless things only, nothing that opens apps or sends to other people. */
    private val remoteOk = setOf(
        "get_current_datetime", "get_weather", "set_alarm", "set_timer", "reminder_set", "reminders_list",
        "remember", "media_control", "device_control",
    )

    fun allowedRemotely(tool: String): Boolean = tool in remoteOk

    /**
     * What a scheduled task may use with nobody watching: look, open and read, never type, send,
     * call, schedule or change anything. Taps that need an Allow are refused (control/Unattended).
     */
    private val unattendedOk = setOf(
        "get_current_datetime", "get_weather", "open_app", "youtube_search", "open_web_search",
        "ui_read", "ui_scroll", "ui_key", "ui_click", "media_control",
    )

    fun allowedUnattended(tool: String): Boolean = tool in unattendedOk

    val tools: Set<String> get() = all.keys
}
