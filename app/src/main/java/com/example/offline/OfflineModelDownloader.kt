package com.example.offline

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class OfflineModelStatus(val labelFr: String) {
    NOT_INSTALLED("Non installé"),
    DOWNLOADING("Téléchargement"),
    VERIFYING("Vérification SHA-256"),
    PAUSED("En pause"),
    INSTALLED("Prêt hors ligne"),
    ERROR("Erreur")
}

data class OfflineDownloadState(
    val status: OfflineModelStatus = OfflineModelStatus.NOT_INSTALLED,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = OfflineModelConfig.MODEL_SIZE_BYTES,
    val errorMessage: String? = null,
    val eligibility: OfflineModelConfig.DeviceEligibility? = null
) {
    val progress: Float
        get() = if (totalBytes <= 0L) 0f else (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
}

/**
 * Pilote le cycle de vie du téléchargement du modèle local via WorkManager
 * (démarrer, mettre en pause, reprendre, supprimer) et expose l'état observable.
 */
object OfflineModelDownloader {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(OfflineDownloadState())
    val state: StateFlow<OfflineDownloadState> = _state.asStateFlow()

    @Volatile
    private var observing = false

    fun initialize(context: Context) {
        val appContext = context.applicationContext
        refreshSnapshot(appContext)
        if (observing) return
        observing = true
        scope.launch {
            WorkManager.getInstance(appContext)
                .getWorkInfosForUniqueWorkFlow(OfflineModelDownloadWorker.WORK_NAME)
                .collect { infos ->
                    val info = infos.firstOrNull()
                    if (info == null) {
                        refreshSnapshot(appContext)
                        return@collect
                    }
                    when (info.state) {
                        WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING -> {
                            val bytes = info.progress.getLong(
                                OfflineModelDownloadWorker.KEY_BYTES_DOWNLOADED,
                                OfflineModelConfig.partialSizeBytes(appContext)
                            )
                            val total = info.progress.getLong(
                                OfflineModelDownloadWorker.KEY_TOTAL_BYTES,
                                OfflineModelConfig.MODEL_SIZE_BYTES
                            )
                            val verifying = info.progress.getBoolean(OfflineModelDownloadWorker.KEY_VERIFYING, false)
                            _state.update {
                                it.copy(
                                    status = if (verifying) OfflineModelStatus.VERIFYING else OfflineModelStatus.DOWNLOADING,
                                    bytesDownloaded = bytes,
                                    totalBytes = total,
                                    errorMessage = null,
                                    eligibility = OfflineModelConfig.checkDevice(appContext)
                                )
                            }
                        }
                        WorkInfo.State.SUCCEEDED -> {
                            val installed = OfflineModelConfig.isModelInstalled(appContext)
                            _state.update {
                                it.copy(
                                    status = if (installed) OfflineModelStatus.INSTALLED else OfflineModelStatus.NOT_INSTALLED,
                                    bytesDownloaded = if (installed) OfflineModelConfig.modelFile(appContext).length() else 0L,
                                    totalBytes = OfflineModelConfig.MODEL_SIZE_BYTES,
                                    errorMessage = null,
                                    eligibility = OfflineModelConfig.checkDevice(appContext)
                                )
                            }
                        }
                        WorkInfo.State.FAILED -> {
                            val err = info.outputData.getString(OfflineModelDownloadWorker.KEY_ERROR)
                                ?: "Échec du téléchargement."
                            val partial = OfflineModelConfig.partialSizeBytes(appContext)
                            _state.update {
                                it.copy(
                                    status = OfflineModelStatus.ERROR,
                                    bytesDownloaded = partial,
                                    errorMessage = err,
                                    eligibility = OfflineModelConfig.checkDevice(appContext)
                                )
                            }
                        }
                        WorkInfo.State.CANCELLED -> {
                            refreshSnapshot(appContext)
                        }
                        WorkInfo.State.BLOCKED -> Unit
                    }
                }
        }
    }

    fun refreshSnapshot(context: Context) {
        val appContext = context.applicationContext
        val eligibility = OfflineModelConfig.checkDevice(appContext)
        val installed = OfflineModelConfig.isModelInstalled(appContext)
        val partial = OfflineModelConfig.partialSizeBytes(appContext)
        val status = when {
            installed -> OfflineModelStatus.INSTALLED
            partial > 0L -> OfflineModelStatus.PAUSED
            else -> OfflineModelStatus.NOT_INSTALLED
        }
        _state.update {
            it.copy(
                status = status,
                bytesDownloaded = if (installed) OfflineModelConfig.modelFile(appContext).length() else partial,
                totalBytes = OfflineModelConfig.MODEL_SIZE_BYTES,
                errorMessage = null,
                eligibility = eligibility
            )
        }
    }

    fun startOrResume(context: Context, allowMobileData: Boolean): String? {
        val appContext = context.applicationContext
        val eligibility = OfflineModelConfig.checkDevice(appContext)
        if (!eligibility.canDownloadAndRun) {
            _state.update {
                it.copy(
                    status = OfflineModelStatus.ERROR,
                    errorMessage = eligibility.blockingReasonFr,
                    eligibility = eligibility
                )
            }
            return eligibility.blockingReasonFr
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (allowMobileData) NetworkType.CONNECTED else NetworkType.UNMETERED)
            .build()
        val request = OneTimeWorkRequestBuilder<OfflineModelDownloadWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            OfflineModelDownloadWorker.WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
        _state.update {
            it.copy(
                status = OfflineModelStatus.DOWNLOADING,
                errorMessage = null,
                eligibility = eligibility
            )
        }
        return null
    }

    fun pause(context: Context) {
        val appContext = context.applicationContext
        WorkManager.getInstance(appContext).cancelUniqueWork(OfflineModelDownloadWorker.WORK_NAME)
        val partial = OfflineModelConfig.partialSizeBytes(appContext)
        _state.update {
            it.copy(
                status = if (partial > 0L) OfflineModelStatus.PAUSED else OfflineModelStatus.NOT_INSTALLED,
                bytesDownloaded = partial,
                errorMessage = null
            )
        }
    }

    fun deleteModel(context: Context) {
        val appContext = context.applicationContext
        WorkManager.getInstance(appContext).cancelUniqueWork(OfflineModelDownloadWorker.WORK_NAME)
        LocalLlmEngine.unload()
        runCatching { OfflineModelConfig.modelFile(appContext).delete() }
        runCatching { OfflineModelConfig.partialFile(appContext).delete() }
        refreshSnapshot(appContext)
    }
}
