package com.example

import com.example.security.LockScreenGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockScreenGuardTest {

    @Test
    fun screenReadingAndSensitiveActionsAreBlockedWhenLocked() {
        val blocked = listOf(
            "read_screen", "take_screenshot", "tap", "long_press", "swipe",
            "type_text", "scroll", "press_back", "press_home", "open_recents",
            "open_notifications", "open_quick_settings", "wait_for",
            "run_agent_goal", "browse_web", "open_app", "open_settings",
            "open_url", "call", "draft_sms", "draft_whatsapp", "set_brightness",
            "take_photo", "share_text", "read_clipboard", "social_search"
        )
        blocked.forEach { tool ->
            assertTrue("Expected $tool to be blocked while locked", LockScreenGuard.isToolBlockedWhenLocked(tool))
        }
    }

    @Test
    fun conversationalAndReadOnlyPersonalToolsRemainAllowedWhenLocked() {
        val allowed = listOf(
            "web_search", "read_page", "get_weather", "get_news",
            "remember", "forget", "add_task", "complete_task", "add_reminder",
            "create_file", "read_file", "update_file", "list_files",
            "get_battery", "get_location", "get_agenda", "find_contact"
        )
        allowed.forEach { tool ->
            assertFalse("Expected $tool to be allowed while locked", LockScreenGuard.isToolBlockedWhenLocked(tool))
        }
    }
}
