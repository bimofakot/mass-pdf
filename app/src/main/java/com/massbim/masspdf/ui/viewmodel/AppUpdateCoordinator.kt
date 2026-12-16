package com.massbim.masspdf.ui.viewmodel

import android.content.Context
import com.massbim.masspdf.BuildConfig
import com.massbim.masspdf.R
import com.massbim.masspdf.data.prefs.UserPreferencesRepository
import com.massbim.masspdf.update.ApkValidationResult
import com.massbim.masspdf.update.AppUpdateManager
import com.massbim.masspdf.update.AvailableUpdateInfo
import com.massbim.masspdf.update.UpdateCheckResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AppUpdateCoordinator(
    private val appContext: Context,
    private val prefsRepository: UserPreferencesRepository,
    private val updateManager: AppUpdateManager,
    private val scope: CoroutineScope,
    private val onSnackbar: (String) -> Unit,
    private val onErrorDialog: (String) -> Unit
) {
    private val _updateSheetInfo = MutableStateFlow<AvailableUpdateInfo?>(null)
    val updateSheetInfo: StateFlow<AvailableUpdateInfo?> = _updateSheetInfo.asStateFlow()

    private val _unknownSourcesGuideInfo = MutableStateFlow<AvailableUpdateInfo?>(null)
    val unknownSourcesGuideInfo: StateFlow<AvailableUpdateInfo?> =
        _unknownSourcesGuideInfo.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _isDownloadingUpdate = MutableStateFlow(false)
    val isDownloadingUpdate: StateFlow<Boolean> = _isDownloadingUpdate.asStateFlow()

    suspend fun cleanupOldApkCaches() {
        updateManager.cleanupOldApkCaches()
    }

    fun getUpdateCacheSizeBytes(): Long = updateManager.getUpdateCacheSizeBytes()

    fun checkSilently() {
        scope.launch {
            when (val res = updateManager.checkForUpdates(forceManual = false)) {
                is UpdateCheckResult.UpdateAvailable -> _updateSheetInfo.value = res.info
                else -> Unit
            }
        }
    }

    fun checkManually() {
        if (_isCheckingUpdate.value) return
        scope.launch {
            _isCheckingUpdate.value = true
            try {
                when (val res = updateManager.checkForUpdates(forceManual = true)) {
                    is UpdateCheckResult.UpdateAvailable -> _updateSheetInfo.value = res.info
                    is UpdateCheckResult.UpToDate -> {
                        onSnackbar(appContext.getString(R.string.msg_update_up_to_date))
                    }
                    is UpdateCheckResult.Error -> onSnackbar(res.message)
                    is UpdateCheckResult.Throttled -> Unit
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                onSnackbar(appContext.getString(R.string.msg_update_check_failed))
            } finally {
                _isCheckingUpdate.value = false
            }
        }
    }

    fun dismissUpdateSheet() {
        _updateSheetInfo.value = null
    }

    fun beginUpdateInstallation(info: AvailableUpdateInfo) {
        _updateSheetInfo.value = null
        if (!updateManager.canRequestPackageInstalls()) {
            scope.launch {
                updateManager.savePendingUpdateForPermission(info)
                _unknownSourcesGuideInfo.value = info
            }
            return
        }
        downloadAndInstallApk(info)
    }

    fun confirmOpenUnknownSourcesSettings() {
        _unknownSourcesGuideInfo.value = null
        if (!updateManager.openInstallUnknownAppsSettings()) {
            onSnackbar(appContext.getString(R.string.msg_unknown_sources_open_failed))
        }
    }

    fun cancelUnknownSourcesGuide() {
        _unknownSourcesGuideInfo.value = null
        scope.launch {
            updateManager.clearPendingUpdate()
        }
    }

    fun resumePendingUpdateIfAllowed() {
        scope.launch {
            val pending = prefsRepository.pendingUpdate.first() ?: return@launch
            if (!AppUpdateManager.isVersionNewer(pending.versionTag, BuildConfig.VERSION_NAME)) {
                updateManager.clearPendingUpdate()
                _unknownSourcesGuideInfo.value = null
                return@launch
            }
            val sha256 = AppUpdateManager.normalizeSha256(pending.sha256)
            if (sha256 == null) {
                updateManager.clearPendingUpdate()
                return@launch
            }
            if (updateManager.canRequestPackageInstalls()) {
                updateManager.clearPendingUpdate()
                _unknownSourcesGuideInfo.value = null
                downloadAndInstallApk(
                    AvailableUpdateInfo(
                        versionTag = pending.versionTag,
                        releaseTitle = "Mass PDF ${pending.versionTag}",
                        releaseNotes = pending.releaseNotes,
                        apkUrl = pending.apkUrl,
                        apkName = pending.apkName,
                        apkSizeBytes = 0L,
                        sha256Digest = sha256
                    )
                )
            }
        }
    }

    private fun downloadAndInstallApk(info: AvailableUpdateInfo) {
        if (_isDownloadingUpdate.value) return
        _isDownloadingUpdate.value = true
        onSnackbar(appContext.getString(R.string.msg_downloading_version, info.versionTag))

        scope.launch {
            try {
                val validation = updateManager.downloadAndValidateApk(
                    apkUrl = info.apkUrl,
                    apkName = info.apkName,
                    expectedSha256 = info.sha256Digest
                )
                _isDownloadingUpdate.value = false
                when (validation) {
                    is ApkValidationResult.Valid -> {
                        if (!updateManager.launchApkInstaller(validation.file)) {
                            onErrorDialog(appContext.getString(R.string.error_installer_launch_failed))
                        }
                    }
                    is ApkValidationResult.Invalid -> onErrorDialog(validation.message)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                onErrorDialog(appContext.getString(R.string.error_update_download_generic))
            } finally {
                _isDownloadingUpdate.value = false
            }
        }
    }
}
