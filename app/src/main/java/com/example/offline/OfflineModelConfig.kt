package com.example.offline

import android.app.ActivityManager
import android.content.Context
import android.os.StatFs
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/**
 * Configuration vérifiée du modèle local léger Qwen3-0.6B (LiteRT-LM, Apache-2.0, sans compte).
 * Stocké uniquement dans le stockage privé de l'application après contrôle SHA-256 strict.
 */
object OfflineModelConfig {
    const val MODEL_DISPLAY_NAME = "Qwen3 0.6B (INT8)"
    const val MODEL_LICENSE = "Apache-2.0"
    const val MODEL_FILE_NAME = "Qwen3-0.6B.litertlm"
    const val MODEL_PART_FILE_NAME = "Qwen3-0.6B.litertlm.part"
    const val MODEL_REVISION = "7c650468"
    const val MODEL_URL =
        "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/$MODEL_REVISION/$MODEL_FILE_NAME"

    /** Taille publiée sur Hugging Face : 614 236 160 octets (~586 Mo). */
    const val MODEL_SIZE_BYTES = 614_236_160L

    /** Empreinte SHA-256 vérifiée du fichier Qwen3-0.6B.litertlm. */
    const val MODEL_SHA256 =
        "555579ff2f4fd13379abe69c1c3ab5200f7338bc92471557f1d6614a6e5ab0b4"

    /** Stockage libre minimum requis avant téléchargement : 1,5 Go. */
    const val MIN_FREE_STORAGE_BYTES = 1_500_000_000L

    /** RAM totale minimum requise : 4 Go (avec tolérance matérielle OS de ~5 % car Android rapporte ~3,7–3,9 Go sur un appareil 4 Go). */
    const val MIN_RAM_BYTES = 3_750_000_000L

    /** Seuil d'avertissement de lenteur : 6 Go de RAM (tolérance OS ~5 %). */
    const val WARN_RAM_BYTES = 5_700_000_000L

    const val IDLE_UNLOAD_DELAY_MS = 5L * 60L * 1000L
    const val MAX_CONTEXT_TOKENS = 1536

    data class DeviceEligibility(
        val canDownloadAndRun: Boolean,
        val totalRamBytes: Long,
        val freeStorageBytes: Long,
        val ramWarningSlow: Boolean,
        val blockingReasonFr: String? = null,
        val warningMessageFr: String? = null
    )

    fun evaluateDeviceEligibility(
        totalRamBytes: Long,
        freeStorageBytes: Long,
        modelAlreadyInstalled: Boolean = false
    ): DeviceEligibility {
        if (totalRamBytes < MIN_RAM_BYTES) {
            return DeviceEligibility(
                canDownloadAndRun = false,
                totalRamBytes = totalRamBytes,
                freeStorageBytes = freeStorageBytes,
                ramWarningSlow = false,
                blockingReasonFr = "Mémoire vive insuffisante (${formatGb(totalRamBytes)} détectés). Le mode hors ligne nécessite au moins 4 Go de RAM."
            )
        }
        if (!modelAlreadyInstalled && freeStorageBytes < MIN_FREE_STORAGE_BYTES) {
            return DeviceEligibility(
                canDownloadAndRun = false,
                totalRamBytes = totalRamBytes,
                freeStorageBytes = freeStorageBytes,
                ramWarningSlow = false,
                blockingReasonFr = "Espace libre insuffisant (${formatGb(freeStorageBytes)} disponibles). Libérez au moins 1,5 Go pour télécharger le modèle."
            )
        }
        val slowWarning = totalRamBytes < WARN_RAM_BYTES
        return DeviceEligibility(
            canDownloadAndRun = true,
            totalRamBytes = totalRamBytes,
            freeStorageBytes = freeStorageBytes,
            ramWarningSlow = slowWarning,
            warningMessageFr = if (slowWarning) {
                "Cet appareil a moins de 6 Go de RAM : les réponses hors ligne seront plus lentes."
            } else {
                null
            }
        )
    }

    fun checkDevice(context: Context): DeviceEligibility {
        val am = context.getSystemService(ActivityManager::class.java)
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val dir = modelDirectory(context)
        val stat = runCatching { StatFs(dir.absolutePath) }.getOrNull()
        val freeBytes = stat?.availableBytes ?: 0L
        return evaluateDeviceEligibility(
            totalRamBytes = memInfo.totalMem,
            freeStorageBytes = freeBytes,
            modelAlreadyInstalled = isModelInstalled(context)
        )
    }

    fun modelDirectory(context: Context): File =
        File(context.noBackupFilesDir, "offline_models").apply { mkdirs() }

    fun modelFile(context: Context): File =
        File(modelDirectory(context), MODEL_FILE_NAME)

    fun partialFile(context: Context): File =
        File(modelDirectory(context), MODEL_PART_FILE_NAME)

    fun isModelInstalled(context: Context): Boolean {
        val file = modelFile(context)
        return file.exists() && file.length() > 1_000_000L
    }

    fun partialSizeBytes(context: Context): Long {
        val part = partialFile(context)
        return if (part.exists()) part.length() else 0L
    }

    fun isHttpsUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true)

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun sha256Matches(actualHex: String, expectedHex: String = MODEL_SHA256): Boolean =
        actualHex.trim().equals(expectedHex.trim(), ignoreCase = true)

    fun verifyAndRejectIfInvalid(file: File, expectedSha256: String = MODEL_SHA256): Boolean {
        if (!file.exists()) return false
        val actual = runCatching { sha256Hex(file) }.getOrNull() ?: return false
        val ok = sha256Matches(actual, expectedSha256)
        if (!ok) {
            runCatching { file.delete() }
        }
        return ok
    }

    fun formatMb(bytes: Long): String = "${(bytes / (1024 * 1024)).coerceAtLeast(0)} Mo"

    fun formatGb(bytes: Long): String {
        val gb = bytes / 1_000_000_000.0
        return String.format(java.util.Locale.FRANCE, "%.1f Go", gb)
    }
}
