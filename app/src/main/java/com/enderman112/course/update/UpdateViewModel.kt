package com.enderman112.course.update

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.enderman112.course.BuildConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import javax.inject.Inject

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class Available(val update: AvailableUpdate) : UpdateUiState
    data class Downloading(val update: AvailableUpdate, val percent: Int?) : UpdateUiState
    data class PermissionRequired(val update: AvailableUpdate) : UpdateUiState
    data class UpToDate(val message: String) : UpdateUiState
    data class Error(val message: String) : UpdateUiState
}

@HiltViewModel
class UpdateViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val feed = GitHubUpdateFeed(userAgent = "CourseTimetable-Android/${BuildConfig.VERSION_NAME}")
    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private var pendingApk: File? = null

    init {
        // Automatic check on app launch; failures are intentionally silent.
        checkForUpdate(manual = false)
    }

    fun checkForUpdate(manual: Boolean) {
        if (checkJob?.isActive == true || downloadJob?.isActive == true) return
        if (!manual && _state.value !is UpdateUiState.Idle) return
        checkJob = viewModelScope.launch {
            if (manual) _state.value = UpdateUiState.Checking
            try {
                val update = feed.latestUpdate(BuildConfig.VERSION_NAME)
                _state.value = when {
                    update != null -> UpdateUiState.Available(update)
                    manual -> UpdateUiState.UpToDate("当前已是最新版本 ${BuildConfig.VERSION_NAME}")
                    else -> UpdateUiState.Idle
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.value = if (manual) {
                    UpdateUiState.Error(checkErrorMessage(error))
                } else {
                    UpdateUiState.Idle
                }
            }
        }
    }

    fun dismiss() {
        if (_state.value !is UpdateUiState.Downloading && _state.value !is UpdateUiState.Checking) {
            _state.value = UpdateUiState.Idle
        }
    }

    fun startDownload() {
        val update = (_state.value as? UpdateUiState.Available)?.update ?: return
        if (downloadJob?.isActive == true) return
        pendingApk = null
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(updatesDir, "course-timetable-${update.versionName}.apk")
        updatesDir.listFiles()?.filter { it != target }?.forEach { it.delete() }
        _state.value = UpdateUiState.Downloading(update, null)
        downloadJob = viewModelScope.launch {
            try {
                feed.downloadAndVerifyApk(update, target) { percent ->
                    _state.value = UpdateUiState.Downloading(update, percent)
                }
                val validationError = UpdateInstaller.validateApk(context, target)
                if (validationError != null) {
                    target.delete()
                    _state.value = UpdateUiState.Error(validationError)
                    return@launch
                }
                pendingApk = target
                if (!UpdateInstaller.canRequestPackageInstalls(context)) {
                    _state.value = UpdateUiState.PermissionRequired(update)
                    runCatching { UpdateInstaller.openUnknownSourcesSettings(context) }
                        .onFailure {
                            target.delete()
                            pendingApk = null
                            _state.value = UpdateUiState.Error("无法打开系统安装权限页面，请在系统设置中授权后重试")
                        }
                } else {
                    launchInstaller(update, target)
                }
            } catch (cancelled: CancellationException) {
                target.delete()
                _state.value = UpdateUiState.Idle
                throw cancelled
            } catch (error: Exception) {
                target.delete()
                _state.value = UpdateUiState.Error(downloadErrorMessage(error))
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _state.value = UpdateUiState.Idle
    }

    fun openPermissionSettings() {
        runCatching { UpdateInstaller.openUnknownSourcesSettings(context) }
            .onFailure { _state.value = UpdateUiState.Error("无法打开系统安装权限页面") }
    }

    fun onHostResume() {
        if (_state.value !is UpdateUiState.PermissionRequired) return
        if (!UpdateInstaller.canRequestPackageInstalls(context)) return
        val update = (_state.value as UpdateUiState.PermissionRequired).update
        val apk = pendingApk?.takeIf { it.isFile }
        if (apk == null) {
            _state.value = UpdateUiState.Error("更新安装包已失效，请重新检查更新")
            return
        }
        val validationError = UpdateInstaller.validateApk(context, apk)
        if (validationError != null) {
            apk.delete()
            pendingApk = null
            _state.value = UpdateUiState.Error(validationError)
            return
        }
        launchInstaller(update, apk)
    }

    private fun launchInstaller(update: AvailableUpdate, apk: File) {
        runCatching { UpdateInstaller.installApk(context, apk) }
            .onFailure {
                _state.value = UpdateUiState.Error("无法打开系统安装器，请重试")
            }
            .onSuccess {
                // Keep the verified file for the system installer; clear the prompt state.
                _state.value = UpdateUiState.Idle
            }
    }

    private fun checkErrorMessage(error: Throwable): String = when (error) {
        is UpdateException -> error.message ?: "检查更新失败"
        is IOException -> "无法连接更新服务器，请检查网络或稍后重试"
        else -> "检查更新失败，请稍后重试"
    }

    private fun downloadErrorMessage(error: Throwable): String = when (error) {
        is UpdateException -> error.message ?: "更新失败，请重试"
        is IOException -> "下载失败，请检查网络后重试"
        else -> "更新失败，请重试"
    }
}
