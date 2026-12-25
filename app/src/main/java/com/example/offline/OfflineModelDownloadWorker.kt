package com.example.offline

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Télécharge Qwen3-0.6B.litertlm en arrière-plan via WorkManager :
 * - HTTPS uniquement
 * - Reprise via en-tête HTTP Range
 * - Notification de progression visible
 * - Contrôle SHA-256 strict : si l'empreinte diffère, le fichier est supprimé immédiatement.
 */
class OfflineModelDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val urlString = OfflineModelConfig.MODEL_URL
        if (!OfflineModelConfig.isHttpsUrl(urlString)) {
            return@withContext Result.failure(
                workDataOf(KEY_ERROR to "Téléchargement refusé : HTTPS obligatoire.")
            )
        }

        val eligibility = OfflineModelConfig.checkDevice(applicationContext)
        if (!eligibility.canDownloadAndRun) {
            return@withContext Result.failure(
                workDataOf(KEY_ERROR to (eligibility.blockingReasonFr ?: "Appareil non compatible."))
            )
        }

        ensureChannel()
        val finalFile = OfflineModelConfig.modelFile(applicationContext)
        val partFile = OfflineModelConfig.partialFile(applicationContext)

        if (OfflineModelConfig.isModelInstalled(applicationContext)) {
            if (OfflineModelConfig.verifyAndRejectIfInvalid(finalFile)) {
                return@withContext Result.success(
                    workDataOf(KEY_BYTES_DOWNLOADED to finalFile.length(), KEY_TOTAL_BYTES to finalFile.length())
                )
            }
        }

        var existingBytes = if (partFile.exists()) partFile.length() else 0L
        if (existingBytes > OfflineModelConfig.MODEL_SIZE_BYTES) {
            runCatching { partFile.delete() }
            existingBytes = 0L
        }

        setForegroundAsync(createForegroundInfo(existingBytes, OfflineModelConfig.MODEL_SIZE_BYTES))

        var connection: HttpURLConnection? = null
        try {
            var currentUrl = urlString
            var redirects = 0
            while (true) {
                if (!OfflineModelConfig.isHttpsUrl(currentUrl)) {
                    throw IOException("Redirection non sécurisée refusée (HTTPS requis).")
                }
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20_000
                    readTimeout = 30_000
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    setRequestProperty("Accept-Encoding", "identity")
                    if (existingBytes > 0L) {
                        setRequestProperty("Range", "bytes=$existingBytes-")
                    }
                }
                conn.connect()
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val location = conn.getHeaderField("Location")
                        ?: throw IOException("Redirection invalide du serveur.")
                    conn.disconnect()
                    currentUrl = URL(URL(currentUrl), location).toString()
                    redirects++
                    if (redirects > 5) throw IOException("Trop de redirections HTTPS.")
                    continue
                }
                connection = conn
                break
            }

            val conn = connection ?: throw IOException("Connexion impossible.")
            val code = conn.responseCode
            val append = code == HttpURLConnection.HTTP_PARTIAL && existingBytes > 0L
            if (code == HttpURLConnection.HTTP_OK) {
                existingBytes = 0L
            } else if (code != HttpURLConnection.HTTP_PARTIAL) {
                throw IOException("Erreur serveur HTTP $code.")
            }

            val contentLength = conn.contentLengthLong.takeIf { it > 0L } ?: OfflineModelConfig.MODEL_SIZE_BYTES
            val totalBytes = if (append) existingBytes + contentLength else contentLength

            var downloaded = existingBytes
            var lastReportAt = 0L
            val buffer = ByteArray(64 * 1024)

            conn.inputStream.use { input ->
                FileOutputStream(partFile, append).use { output ->
                    while (!isStopped) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReportAt >= 450L || downloaded >= totalBytes) {
                            lastReportAt = now
                            setProgressAsync(
                                workDataOf(
                                    KEY_BYTES_DOWNLOADED to downloaded,
                                    KEY_TOTAL_BYTES to totalBytes
                                )
                            )
                            updateNotification(downloaded, totalBytes)
                        }
                    }
                    output.flush()
                }
            }

            if (isStopped) {
                return@withContext Result.retry()
            }

            updateNotification(downloaded, totalBytes, verifying = true)
            setProgressAsync(
                workDataOf(
                    KEY_BYTES_DOWNLOADED to downloaded,
                    KEY_TOTAL_BYTES to totalBytes,
                    KEY_VERIFYING to true
                )
            )

            // Contrôle SHA-256 strict avant d'activer le modèle.
            if (!OfflineModelConfig.verifyAndRejectIfInvalid(partFile)) {
                return@withContext Result.failure(
                    workDataOf(KEY_ERROR to "Vérification d'intégrité SHA-256 échouée : fichier rejeté et supprimé.")
                )
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            Result.success(
                workDataOf(
                    KEY_BYTES_DOWNLOADED to finalFile.length(),
                    KEY_TOTAL_BYTES to finalFile.length()
                )
            )
        } catch (e: IOException) {
            if (isStopped) Result.retry()
            else Result.failure(workDataOf(KEY_ERROR to (e.message ?: "Téléchargement interrompu.")))
        } finally {
            connection?.disconnect()
        }
    }

    private fun ensureChannel() {
        val manager = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Modèle hors ligne",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Progression du téléchargement du modèle local."
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(downloaded: Long, total: Long, verifying: Boolean = false) =
        NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(if (verifying) "Vérification du modèle hors ligne…" else "Téléchargement · ${OfflineModelConfig.MODEL_DISPLAY_NAME}")
            .setContentText(
                if (verifying) "Contrôle d'intégrité SHA-256 en cours"
                else "${OfflineModelConfig.formatMb(downloaded)} / ${OfflineModelConfig.formatMb(total)}"
            )
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(
                total.coerceAtLeast(1L).toInt(),
                downloaded.coerceIn(0L, total.coerceAtLeast(1L)).toInt(),
                verifying
            )
            .build()

    private fun updateNotification(downloaded: Long, total: Long, verifying: Boolean = false) {
        val manager = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(downloaded, total, verifying))
    }

    private fun createForegroundInfo(downloaded: Long, total: Long): ForegroundInfo {
        val notification = buildNotification(downloaded, total)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val WORK_NAME = "code_offline_model_download"
        const val CHANNEL_ID = "code_offline_download"
        const val NOTIFICATION_ID = 4401
        const val KEY_BYTES_DOWNLOADED = "bytes_downloaded"
        const val KEY_TOTAL_BYTES = "total_bytes"
        const val KEY_VERIFYING = "verifying"
        const val KEY_ERROR = "error"
    }
}
