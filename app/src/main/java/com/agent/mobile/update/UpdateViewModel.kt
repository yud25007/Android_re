package com.agent.mobile.update

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.agent.mobile.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class UpdateState(
    val checking: Boolean = false,
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val info: UpdateInfo? = null,
    val error: String? = null,
    /** 已是最新，检查完成但没找到更新。 */
    val upToDate: Boolean = false,
)

class UpdateViewModel(app: Application) : AndroidViewModel(app) {

    private var checker = UpdateChecker(DEFAULT_SPEC)

    private val _state = MutableStateFlow(UpdateState())
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private companion object {
        const val DEFAULT_SPEC = "dong/Android_re"
    }

    /** 设置里的仓库变了就换 checker。 */
    fun setRepo(spec: String) {
        val trimmed = spec.trim()
        if (trimmed.isEmpty() || trimmed == DEFAULT_SPEC && checker is UpdateChecker) return
        checker = UpdateChecker(trimmed)
    }

    /** 打开设置页时自动检查一次（失败静默，只在 error 里记录）。 */
    fun checkIfNeeded(force: Boolean = false) {
        if (_state.value.checking || _state.value.downloading) return
        if (!force && _state.value.info != null) return
        check()
    }

    fun check() {
        _state.value = UpdateState(checking = true)
        viewModelScope.launch {
            checker.check()
                .onSuccess { info ->
                    val newer = isNewer(info)
                    _state.value = if (newer) UpdateState(info = info)
                    else UpdateState(upToDate = true)
                }
                .onFailure { _state.value = UpdateState(error = it.message ?: "检查失败") }
        }
    }

    fun download(info: UpdateInfo) {
        _state.value = _state.value.copy(downloading = true, progress = 0f, error = null)
        viewModelScope.launch {
            runCatching {
                val target = File(getApplication<Application>().cacheDir, "update-${info.tagName}.apk")
                checker.download(info.apkUrl, target) { p ->
                    _state.value = _state.value.copy(progress = p)
                }
                target
            }.onSuccess { file ->
                _state.value = _state.value.copy(downloading = false, progress = 1f, info = info)
                pendingFile = file
            }.onFailure {
                _state.value = _state.value.copy(downloading = false, error = it.message ?: "下载失败")
            }
        }
    }

    private var pendingFile: File? = null

    fun install(): Boolean {
        val file = pendingFile ?: return false
        return UpdateInstaller.install(getApplication(), file)
    }

    fun hasPending(): Boolean = pendingFile != null

    fun clearError() { _state.value = _state.value.copy(error = null) }

    fun reset() { _state.value = UpdateState(); pendingFile = null }

    /** tag 里抽出数字当版本号比较（v1.2.3 → 1）；抽不到就认为有更新。 */
    private fun isNewer(info: UpdateInfo): Boolean {
        val remote = info.tagName.filter { it.isDigit() }.toLongOrNull() ?: return true
        return remote > BuildConfig.VERSION_CODE.toLong()
    }
}
