package com.example.ai

import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.Tool

object JarvisTools {

    val lookupContacts = FunctionDeclaration(
        name = "lookup_contacts",
        description = "Search the user's phone contacts by name or partial name to find phone numbers before calling or messaging.",
        parameters = mapOf(
            "query" to Schema.string("Contact name or partial name to search for")
        )
    )

    val placePhoneCall = FunctionDeclaration(
        name = "place_phone_call",
        description = "Initiate a phone call to a specific contact name and phone number. Always requires user confirmation in UI before dialing.",
        parameters = mapOf(
            "contact_name" to Schema.string("Display name of the contact"),
            "phone_number" to Schema.string("Phone number to call")
        )
    )

    val manageActiveCall = FunctionDeclaration(
        name = "manage_active_call",
        description = "Control an active or ringing call when Jarvis is the default phone app, or check call state.",
        parameters = mapOf(
            "action" to Schema.enumeration(
                values = listOf("answer", "reject", "end", "speaker_on", "speaker_off", "status"),
                description = "Call control action to perform"
            )
        )
    )

    val sendMessage = FunctionDeclaration(
        name = "send_message",
        description = "Draft and send an SMS or open WhatsApp pre-filled with a message to a contact. Always triggers a user confirmation dialog first.",
        parameters = mapOf(
            "recipient_name" to Schema.string("Name of the recipient"),
            "phone_number" to Schema.string("Recipient phone number"),
            "message" to Schema.string("Text message content"),
            "channel" to Schema.enumeration(
                values = listOf("sms", "whatsapp"),
                description = "Delivery channel: sms or whatsapp"
            )
        )
    )

    val shareLocation = FunctionDeclaration(
        name = "share_location",
        description = "Fetch the device's current location once and send a Google Maps link to a contact via SMS or pre-filled WhatsApp after user confirmation.",
        parameters = mapOf(
            "recipient_name" to Schema.string("Name of the recipient"),
            "phone_number" to Schema.string("Recipient phone number"),
            "channel" to Schema.enumeration(
                values = listOf("sms", "whatsapp"),
                description = "Channel to send location link: sms or whatsapp"
            )
        )
    )

    val openApp = FunctionDeclaration(
        name = "open_app",
        description = "Find and launch an installed Android application by its name.",
        parameters = mapOf(
            "app_name" to Schema.string("Human-readable app name, e.g., WhatsApp, Camera, Spotify, Settings")
        )
    )

    val playOnYouTube = FunctionDeclaration(
        name = "play_on_youtube",
        description = "Open YouTube search for a requested song, video, or artist.",
        parameters = mapOf(
            "query" to Schema.string("Song title, artist, or video search query")
        )
    )

    val setAlarmOrReminder = FunctionDeclaration(
        name = "set_alarm_or_reminder",
        description = "Create a persistent alarm, workout reminder, or countdown timer that survives device restarts.",
        parameters = mapOf(
            "label" to Schema.string("Description of the alarm, workout, or timer"),
            "alarm_type" to Schema.enumeration(
                values = listOf("ALARM", "WORKOUT", "TIMER"),
                description = "Type: ALARM, WORKOUT, or TIMER"
            ),
            "delay_minutes" to Schema.integer("Minutes from now for timers or quick reminders (0 if using hour/minute)"),
            "hour" to Schema.integer("24-hour clock hour 0-23 for ALARM or WORKOUT (-1 if using delay_minutes)"),
            "minute" to Schema.integer("Minute 0-59 for ALARM or WORKOUT (-1 if using delay_minutes)"),
            "repeat_daily" to Schema.boolean("Whether the alarm or workout reminder repeats daily")
        ),
        optionalParameters = listOf("delay_minutes", "hour", "minute", "repeat_daily")
    )

    val listAlarms = FunctionDeclaration(
        name = "list_alarms",
        description = "List all saved alarms, workout reminders, and active timers.",
        parameters = emptyMap()
    )

    val cancelAlarm = FunctionDeclaration(
        name = "cancel_alarm",
        description = "Cancel or delete a saved alarm, workout reminder, or timer by label or ID (asks confirmation before deleting).",
        parameters = mapOf(
            "query" to Schema.string("Label keyword or ID of the alarm/timer to cancel")
        )
    )

    val manageNotesTodos = FunctionDeclaration(
        name = "manage_notes_todos",
        description = "Create, list, complete, or delete encrypted local notes and to-do tasks.",
        parameters = mapOf(
            "action" to Schema.enumeration(
                values = listOf("add", "list", "complete", "delete"),
                description = "Action to perform on notes or to-dos"
            ),
            "item_type" to Schema.enumeration(
                values = listOf("NOTE", "TODO"),
                description = "Category: NOTE or TODO"
            ),
            "title" to Schema.string("Short title or task summary"),
            "body" to Schema.string("Detailed note body or extra context")
        ),
        optionalParameters = listOf("item_type", "title", "body")
    )

    val getMorningBriefing = FunctionDeclaration(
        name = "get_morning_briefing",
        description = "Gather today's scheduled alarms, workout reminders, pending to-do items, and recent notes for a concise morning briefing.",
        parameters = emptyMap()
    )

    val controlFlashlight = FunctionDeclaration(
        name = "control_flashlight",
        description = "Turn the device camera flashlight (torch) on or off.",
        parameters = mapOf(
            "enabled" to Schema.boolean("True to turn flashlight on, false to turn off")
        )
    )

    val adjustVolume = FunctionDeclaration(
        name = "adjust_volume",
        description = "Adjust or mute device audio volume for media, ringtone, or alarm.",
        parameters = mapOf(
            "stream" to Schema.enumeration(
                values = listOf("media", "ring", "alarm"),
                description = "Audio stream to adjust"
            ),
            "action" to Schema.enumeration(
                values = listOf("up", "down", "set", "mute"),
                description = "Adjustment action"
            ),
            "level_percent" to Schema.integer("Target volume percentage 0-100 when action is 'set'")
        ),
        optionalParameters = listOf("level_percent")
    )

    val controlMedia = FunctionDeclaration(
        name = "control_media",
        description = "Control active media playback (play/pause, next track, previous track, stop).",
        parameters = mapOf(
            "command" to Schema.enumeration(
                values = listOf("play_pause", "next", "previous", "stop"),
                description = "Media transport command"
            )
        )
    )

    val manageWorkoutStreak = FunctionDeclaration(
        name = "manage_workout_streak",
        description = "Log today's workout completion, check the user's current workout streak, or reset the streak.",
        parameters = mapOf(
            "action" to Schema.enumeration(
                values = listOf("log_today", "status", "reset"),
                description = "Workout streak action"
            )
        )
    )

    val readCurrentScreen = FunctionDeclaration(
        name = "read_current_screen",
        description = "Read non-sensitive text currently visible on the user's screen via the Accessibility Service. ONLY call when the user explicitly asks about what is on their screen.",
        parameters = mapOf(
            "question" to Schema.string("What the user wants help with on the current screen")
        )
    )

    val allTools: Tool = Tool.functionDeclarations(
        listOf(
            lookupContacts,
            placePhoneCall,
            manageActiveCall,
            sendMessage,
            shareLocation,
            openApp,
            playOnYouTube,
            setAlarmOrReminder,
            listAlarms,
            cancelAlarm,
            manageNotesTodos,
            getMorningBriefing,
            manageWorkoutStreak,
            controlFlashlight,
            adjustVolume,
            controlMedia,
            readCurrentScreen
        )
    )

    val toolNamesSummary: String = listOf(
        "lookup_contacts", "place_phone_call", "manage_active_call",
        "send_message", "share_location", "open_app", "play_on_youtube",
        "set_alarm_or_reminder", "list_alarms", "cancel_alarm",
        "manage_notes_todos", "get_morning_briefing", "manage_workout_streak",
        "control_flashlight", "adjust_volume", "control_media", "read_current_screen"
    ).joinToString(", ")
}
