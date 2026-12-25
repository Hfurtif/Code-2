package com.example

import com.example.data.local.UserPreferences
import com.example.data.local.db.CodeDatabase
import com.example.data.local.db.MemoryEntity
import com.example.security.LockScreenGuard
import com.example.tools.CodeSystemPrompt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockScreenGuardTest {

    @Test
    fun onlyExplicitlyAllowlistedToolsAreAllowedWhenLocked() {
        val expectedAllowed = setOf(
            "web_search",
            "get_weather",
            "get_news",
            "get_battery",
            "set_timer",
            "set_alarm",
            "set_volume",
            "media_control",
            "flashlight"
        )
        assertEquals(expectedAllowed, LockScreenGuard.ALLOWED_WHEN_LOCKED_TOOLS)
        expectedAllowed.forEach { tool ->
            assertTrue("Expected $tool to be allowed while locked", LockScreenGuard.isToolAllowedWhenLocked(tool))
            assertFalse("Expected $tool not to be blocked while locked", LockScreenGuard.isToolBlockedWhenLocked(tool))
        }
    }

    @Test
    fun personalDataScreenAndFutureToolsAreBlockedWhenLocked() {
        val blocked = listOf(
            // Données personnelles explicitement interdites sur écran verrouillé
            "get_agenda", "find_contact", "get_location",
            "create_file", "read_file", "update_file", "list_files",
            "add_task", "complete_task", "add_reminder",
            "remember", "forget",
            // Actions d'écran, navigateur, apps, communications et système
            "read_page", "read_screen", "take_screenshot", "tap", "long_press", "swipe",
            "type_text", "scroll", "press_back", "press_home", "open_recents",
            "open_notifications", "open_quick_settings", "wait_for",
            "run_agent_goal", "browse_web", "open_app", "open_settings",
            "open_url", "youtube_search", "maps_navigate", "social_search",
            "call", "draft_sms", "draft_whatsapp", "set_brightness",
            "take_photo", "share_text", "read_clipboard",
            // Outil futur / inconnu : bloqué par défaut (liste blanche stricte)
            "future_unknown_tool", ""
        )
        blocked.forEach { tool ->
            assertTrue("Expected $tool to be blocked while locked", LockScreenGuard.isToolBlockedWhenLocked(tool))
            assertFalse("Expected $tool not to be allowed while locked", LockScreenGuard.isToolAllowedWhenLocked(tool))
        }
    }

    @Test
    fun systemPromptExcludesMemoriesWhenDeviceIsLocked() {
        val assistant = CodeDatabase.defaultPrimaryAssistant()
        val prefs = UserPreferences(userName = "Alex")
        val memories = listOf(
            MemoryEntity(id = 1, category = "Famille", content = "Ta sœur s'appelle Claire."),
            MemoryEntity(id = 2, category = "Travail", content = "Tu travailles chez Horizon.")
        )

        val lockedPrompt = CodeSystemPrompt.build(
            assistant = assistant,
            prefs = prefs,
            memories = memories,
            isVoice = true,
            isDeviceLocked = true
        )
        assertFalse(lockedPrompt.contains("Claire"))
        assertFalse(lockedPrompt.contains("Horizon"))
        assertTrue(lockedPrompt.contains("verrouillé"))

        val unlockedPrompt = CodeSystemPrompt.build(
            assistant = assistant,
            prefs = prefs,
            memories = memories,
            isVoice = true,
            isDeviceLocked = false
        )
        assertTrue(unlockedPrompt.contains("Claire"))
        assertTrue(unlockedPrompt.contains("Horizon"))
        assertTrue(unlockedPrompt.contains("missing_permission=\"unlock\""))
    }
}
