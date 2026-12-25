package com.example

import com.example.offline.ActiveBrain
import com.example.offline.BrainMode
import com.example.offline.BrainRouter
import com.example.offline.LocalLlmEngine
import com.example.offline.OfflineCommandParser
import com.example.offline.OfflineModelConfig
import com.example.offline.OfflineParseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
class OfflineModeTest {

    // --- Parseur français ---

    @Test
    fun parserRecognizesFlashlightVolumeBattery() {
        val torchOn = OfflineCommandParser.parse("Allume la lampe torche") as OfflineParseResult.ToolCommand
        assertEquals("flashlight", torchOn.toolName)
        assertTrue(torchOn.args.getBoolean("enabled"))

        val torchOff = OfflineCommandParser.parse("Éteins la torche") as OfflineParseResult.ToolCommand
        assertEquals("flashlight", torchOff.toolName)
        assertFalse(torchOff.args.getBoolean("enabled"))

        val vol = OfflineCommandParser.parse("Mets le volume à 45 %") as OfflineParseResult.ToolCommand
        assertEquals("set_volume", vol.toolName)
        assertEquals(45, vol.args.getInt("percent"))

        val bat = OfflineCommandParser.parse("Quel est le niveau de batterie ?") as OfflineParseResult.ToolCommand
        assertEquals("get_battery", bat.toolName)
    }

    @Test
    fun parserRecognizesTimerAlarmReminderTaskNoteMemoryAndOpenApp() {
        val timer = OfflineCommandParser.parse("Minuteur 5 minutes") as OfflineParseResult.ToolCommand
        assertEquals("set_timer", timer.toolName)
        assertEquals(300, timer.args.getInt("seconds"))

        val alarm = OfflineCommandParser.parse("Mets une alarme à 07h30") as OfflineParseResult.ToolCommand
        assertEquals("set_alarm", alarm.toolName)
        assertEquals(7, alarm.args.getInt("hour"))
        assertEquals(30, alarm.args.getInt("minute"))

        val reminder = OfflineCommandParser.parse("Rappelle-moi d'acheter du pain dans 20 min") as OfflineParseResult.ToolCommand
        assertEquals("add_reminder", reminder.toolName)
        assertEquals(20, reminder.args.getInt("in_minutes"))

        val task = OfflineCommandParser.parse("Ajoute une tâche : appeler le dentiste") as OfflineParseResult.ToolCommand
        assertEquals("add_task", task.toolName)

        val note = OfflineCommandParser.parse("Note : code wifi invité") as OfflineParseResult.ToolCommand
        assertEquals("create_note", note.toolName)

        val mem = OfflineCommandParser.parse("Retiens que je préfère le thé vert") as OfflineParseResult.ToolCommand
        assertEquals("save_memory", mem.toolName)
        assertEquals("je préfère le thé vert", mem.args.getString("content"))

        val openApp = OfflineCommandParser.parse("Ouvre Calculatrice") as OfflineParseResult.ToolCommand
        assertEquals("open_app", openApp.toolName)
        assertEquals("Calculatrice", openApp.args.getString("app_name"))

        val openSettings = OfflineCommandParser.parse("Ouvre les réglages wifi") as OfflineParseResult.ToolCommand
        assertEquals("open_settings", openSettings.toolName)
        assertEquals("wifi", openSettings.args.getString("section"))
    }

    @Test
    fun parserRefusesOnlineOnlyRequests() {
        assertTrue(OfflineCommandParser.parse("Quelle est la météo demain ?") is OfflineParseResult.OnlineOnlyRefusal)
        assertTrue(OfflineCommandParser.parse("Lis les actualités") is OfflineParseResult.OnlineOnlyRefusal)
        assertTrue(OfflineCommandParser.parse("Recherche sur le web") is OfflineParseResult.OnlineOnlyRefusal)
        assertTrue(OfflineCommandParser.parse("Lance le mode agent") is OfflineParseResult.OnlineOnlyRefusal)
        assertTrue(OfflineCommandParser.parse("Fais une capture d'écran") is OfflineParseResult.OnlineOnlyRefusal)
    }

    @Test
    fun parserLeavesGeneralChatToLocalLlm() {
        assertEquals(
            OfflineParseResult.UnknownCommandOrChat,
            OfflineCommandParser.parse("Bonjour, comment vas-tu aujourd'hui ?")
        )
    }

    // --- Sélection du cerveau En ligne / Hors ligne ---

    @Test
    fun brainRouterSelectsCorrectBrain() {
        val autoOnline = BrainRouter.decide(
            mode = BrainMode.AUTO,
            hasInternet = true,
            hasGeminiKey = true,
            offlineModelReady = true,
            deviceEligibleForOffline = true
        )
        assertEquals(ActiveBrain.ONLINE, autoOnline.activeBrain)
        assertNull(autoOnline.blockingErrorFr)

        val autoOffline = BrainRouter.decide(
            mode = BrainMode.AUTO,
            hasInternet = false,
            hasGeminiKey = true,
            offlineModelReady = true,
            deviceEligibleForOffline = true
        )
        assertEquals(ActiveBrain.OFFLINE, autoOffline.activeBrain)
        assertTrue(autoOffline.shouldFallbackToOfflineNotice)

        val forcedOffline = BrainRouter.decide(
            mode = BrainMode.OFFLINE,
            hasInternet = true,
            hasGeminiKey = true,
            offlineModelReady = true,
            deviceEligibleForOffline = true
        )
        assertEquals(ActiveBrain.OFFLINE, forcedOffline.activeBrain)

        val forcedOnlineNoNet = BrainRouter.decide(
            mode = BrainMode.ONLINE,
            hasInternet = false,
            hasGeminiKey = true,
            offlineModelReady = true,
            deviceEligibleForOffline = true
        )
        assertEquals(ActiveBrain.ONLINE, forcedOnlineNoNet.activeBrain)
        assertNotNull(forcedOnlineNoNet.blockingErrorFr)
    }

    // --- Seuils RAM & stockage ---

    @Test
    fun deviceEligibilityEnforcesRamAndStorageThresholds() {
        val tooLittleRam = OfflineModelConfig.evaluateDeviceEligibility(
            totalRamBytes = 3_000_000_000L,
            freeStorageBytes = 5_000_000_000L
        )
        assertFalse(tooLittleRam.canDownloadAndRun)
        assertNotNull(tooLittleRam.blockingReasonFr)

        val tooLittleStorage = OfflineModelConfig.evaluateDeviceEligibility(
            totalRamBytes = 8_000_000_000L,
            freeStorageBytes = 900_000_000L,
            modelAlreadyInstalled = false
        )
        assertFalse(tooLittleStorage.canDownloadAndRun)
        assertNotNull(tooLittleStorage.blockingReasonFr)

        val slowWarn = OfflineModelConfig.evaluateDeviceEligibility(
            totalRamBytes = 4_000_000_000L,
            freeStorageBytes = 3_000_000_000L
        )
        assertTrue(slowWarn.canDownloadAndRun)
        assertTrue(slowWarn.ramWarningSlow)
        assertNotNull(slowWarn.warningMessageFr)

        val comfortable = OfflineModelConfig.evaluateDeviceEligibility(
            totalRamBytes = 8_000_000_000L,
            freeStorageBytes = 4_000_000_000L
        )
        assertTrue(comfortable.canDownloadAndRun)
        assertFalse(comfortable.ramWarningSlow)
        assertNull(comfortable.warningMessageFr)
    }

    // --- Vérification & rejet SHA-256 ---

    @Test
    fun sha256VerificationRejectsAndDeletesCorruptFile() {
        val tmp = File.createTempFile("qwen_test", ".litertlm")
        tmp.writeText("contenu corrompu")
        val ok = OfflineModelConfig.verifyAndRejectIfInvalid(tmp, OfflineModelConfig.MODEL_SHA256)
        assertFalse(ok)
        assertFalse("Le fichier invalide doit être supprimé", tmp.exists())
    }

    @Test
    fun sha256VerificationAcceptsMatchingFile() {
        val tmp = File.createTempFile("qwen_ok", ".litertlm")
        try {
            val bytes = "modele-valide".toByteArray()
            tmp.writeBytes(bytes)
            val expected = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            assertTrue(OfflineModelConfig.verifyAndRejectIfInvalid(tmp, expected))
            assertTrue(tmp.exists())
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun stripThinkingRemovesQwenReasoningBlocks() {
        val raw = "<think>Je réfléchis longuement...</think>\nBonjour ! Comment puis-je aider ?"
        assertEquals("Bonjour ! Comment puis-je aider ?", LocalLlmEngine.stripThinking(raw))
        val unclosed = "Salut <think>secret"
        assertEquals("Salut", LocalLlmEngine.stripThinking(unclosed))
    }
}
