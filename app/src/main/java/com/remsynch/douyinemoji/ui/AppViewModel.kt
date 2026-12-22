package com.remsynch.douyinemoji.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.remsynch.douyinemoji.core.error.LoginRequiredException
import com.remsynch.douyinemoji.core.util.toUserMessage
import com.remsynch.douyinemoji.data.web.DouyinDefaults
import com.remsynch.douyinemoji.data.web.DouyinWebSession
import com.remsynch.douyinemoji.data.web.WebPageState
import com.remsynch.douyinemoji.di.AppContainer
import com.remsynch.douyinemoji.domain.model.AnimatedOutputFormat
import com.remsynch.douyinemoji.domain.model.Sticker
import com.remsynch.douyinemoji.domain.model.StickerFilter
import com.remsynch.douyinemoji.domain.model.SyncStage
import com.remsynch.douyinemoji.domain.model.ExportProgress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AppViewModel(
    private val container: AppContainer,
) : ViewModel() {
    val exportLog get() = container.exportLog

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    private var started = false
    private var authJob: Job? = null

    init {
        viewModelScope.launch {
            container.preferences.animatedFormat.collect { format ->
                _uiState.update { it.copy(animatedFormat = format) }
            }
        }
        viewModelScope.launch { container.preferences.gifCompression.collect { value -> _uiState.update { it.copy(gifCompression = value) } } }
        viewModelScope.launch { container.preferences.gifTargetKb.collect { value -> _uiState.update { it.copy(gifTargetKb = value) } } }
        viewModelScope.launch {
            container.webSession.pageState.collect { state ->
                when (state) {
                    is WebPageState.Ready -> if (isHomePageUrl(state.url)) scheduleAuthCheck(manual = false)
                    is WebPageState.Error -> {
                        if (_uiState.value.session == SessionState.Preparing) {
                            _uiState.update { it.copy(session = SessionState.LoggedOut, showWeb = true) }
                        }
                        emit("抖音网页加载失败：${state.description}")
                    }
                    is WebPageState.Loading -> Unit
                }
            }
        }
    }

    fun start() {
        if (started) return
        started = true
        container.webSession.loadHome()
    }

    fun checkLoginNow() {
        scheduleAuthCheck(manual = true)
    }

    fun reloadWeb() {
        if (_uiState.value.session == SessionState.LoggedIn) return
        container.webSession.loadHome(force = true)
    }

    fun switchAccount() {
        authJob?.cancel()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    settingsOpen = false,
                    session = SessionState.LoggedOut,
                    showWeb = true,
                    loginBusy = false,
                    stickers = emptyList(),
                    selectedIds = emptySet(),
                    sync = SyncUiState.Idle,
                    export = ExportUiState.Idle,
                )
            }
            runCatching { container.stickerRepository.clearLocal() }
            container.webSession.clearCookiesAndReload()
        }
    }

    fun openSettings() {
        _uiState.update { it.copy(settingsOpen = true) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(settingsOpen = false) }
    }

    fun setAnimatedFormat(format: AnimatedOutputFormat) {
        container.preferences.setAnimatedFormat(format)
    }

    fun setGifCompression(enabled: Boolean) = container.preferences.setGifCompression(enabled)
    fun setGifTargetKb(kb: Int) = container.preferences.setGifTargetKb(kb)

    fun setFilter(filter: StickerFilter) {
        _uiState.update { it.copy(filter = filter) }
    }

    fun toggleSelection(id: String) {
        if (_uiState.value.isExporting) return
        _uiState.update { state ->
            val next = if (id in state.selectedIds) state.selectedIds - id else state.selectedIds + id
            state.copy(selectedIds = next)
        }
    }

    fun setSelection(id: String, selected: Boolean) {
        if (_uiState.value.isExporting) return
        _uiState.update { state -> state.copy(selectedIds = if (selected) state.selectedIds + id else state.selectedIds - id) }
    }

    fun toggleSelectAllVisible() {
        if (_uiState.value.isExporting) return
        val state = _uiState.value
        val visibleIds = state.visibleStickers().map { it.id }
        if (visibleIds.isEmpty()) return
        val allSelected = visibleIds.all { it in state.selectedIds }
        _uiState.update { current ->
            current.copy(
                selectedIds = if (allSelected) {
                    current.selectedIds - visibleIds.toSet()
                } else {
                    current.selectedIds + visibleIds.toSet()
                },
            )
        }
    }

    fun clearLocalData() {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            try {
                container.stickerRepository.clearLocal()
                _uiState.update {
                    it.copy(
                        settingsOpen = false,
                        stickers = emptyList(),
                        selectedIds = emptySet(),
                        filter = StickerFilter.All,
                    )
                }
                emit("本地已同步的表情已清除，抖音收藏不受影响")
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                emit("清除本地缓存失败：${error.toUserMessage()}")
            }
        }
    }

    fun sync(forceFull: Boolean = false) {
        val state = _uiState.value
        if (state.isBusy) return
        when (state.session) {
            SessionState.LoggedIn -> Unit
            SessionState.Preparing -> return
            SessionState.LoggedOut -> {
                emit("请先在网页中登录抖音")
                _uiState.update { it.copy(showWeb = true) }
                return
            }
        }
        viewModelScope.launch {
            _uiState.update { it.copy(sync = SyncUiState.Running(SyncStage.Fetching(full = forceFull))) }
            val startedAt = android.os.SystemClock.elapsedRealtime()
            try {
                val outcome = container.stickerRepository.sync(
                    forceFull = forceFull,
                    onStage = { stage -> _uiState.update { it.copy(sync = SyncUiState.Running(stage)) } },
                    onPage = { stickers -> _uiState.update { it.copy(stickers = stickers) } },
                )
                _uiState.update { current ->
                    val ids = outcome.stickers.map { it.id }.toSet()
                    current.copy(
                        sync = SyncUiState.Idle,
                        stickers = outcome.stickers,
                        selectedIds = current.selectedIds.filter { it in ids }.toSet(),
                    )
                }
                val mode = if (outcome.full) "全量同步" else "增量同步"
                val elapsed = (android.os.SystemClock.elapsedRealtime() - startedAt) / 1000.0
                val seconds = String.format(java.util.Locale.ROOT, "%.1f 秒", elapsed)
                emit(
                    when {
                        outcome.remoteCount == 0 -> "当前账号没有已收藏的表情"
                        outcome.failures.isEmpty() -> "$mode · 新增 ${outcome.added}，更新 ${outcome.refreshed}，共 ${outcome.stickers.size} 个 · $seconds"
                        else -> "已同步 ${outcome.stickers.size} 个，${outcome.failures.size} 个下载失败"
                    },
                )
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (loginRequired: LoginRequiredException) {
                _uiState.update {
                    it.copy(
                        sync = SyncUiState.Idle,
                        session = SessionState.LoggedOut,
                        showWeb = true,
                    )
                }
                emit("登录状态已失效，请在网页中重新登录")
            } catch (error: Exception) {
                _uiState.update { it.copy(sync = SyncUiState.Idle) }
                emit("同步失败：${error.toUserMessage()}")
            }
        }
    }

    fun exportSelected() {
        val state = _uiState.value
        if (state.isExporting) return
        val selected = state.stickers.filter { it.id in state.selectedIds }
        if (selected.isEmpty()) {
            emit("请先勾选要保存的表情")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(export = ExportUiState.Running(ExportProgress(0, selected.size, 0, 0, android.os.SystemClock.elapsedRealtime(), emptyList()))) }
            try {
                val outcome = container.stickerExporter.export(selected) { progress ->
                    _uiState.update { it.copy(export = ExportUiState.Running(progress)) }
                }
                val failedIds = outcome.failures.map { it.id }.toSet()
                _uiState.update { current ->
                    current.copy(
                        export = ExportUiState.Idle,
                        selectedIds = current.selectedIds - (selected.map { it.id }.toSet() - failedIds),
                    )
                }
                emit(
                    when {
                        outcome.failures.isEmpty() && outcome.oversizedCount > 0 -> "已保存 ${outcome.succeeded} 个，${outcome.oversizedCount} 个 GIF 超过 ${container.preferences.gifTargetKb.value} KB，最大 ${(outcome.largestOversizedBytes + 1023) / 1024} KB"
                        outcome.failures.isEmpty() -> "已保存 ${outcome.succeeded} 个表情到相册"
                        outcome.succeeded == 0 -> "导出失败：${outcome.failures.first().reason}"
                        else -> "已保存 ${outcome.succeeded} 个，${outcome.failures.size} 个失败；${outcome.oversizedCount} 个 GIF 超过目标大小"
                    },
                )
                if (outcome.logFailures > 0) emit("${outcome.logFailures} 条保存记录写入失败，图片已保存")
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                _uiState.update { it.copy(export = ExportUiState.Idle) }
                emit("导出失败：${error.toUserMessage()}")
            }
        }
    }

    private fun scheduleAuthCheck(manual: Boolean) {
        val current = _uiState.value
        if (!manual && current.session == SessionState.LoggedIn) return
        if (!manual && authJob?.isActive == true) return
        authJob?.cancel()
        authJob = viewModelScope.launch {
            runAuthCheck(manual)
        }
    }

    private suspend fun runAuthCheck(manual: Boolean) {
        if (manual) _uiState.update { it.copy(loginBusy = true) }
        try {
            val loggedIn = container.authRepository.isLoggedIn()
            if (loggedIn) {
                refreshLocal()
                _uiState.update {
                    it.copy(
                        session = SessionState.LoggedIn,
                        showWeb = false,
                        loginBusy = false,
                    )
                }
                if (_uiState.value.stickers.isEmpty() && !_uiState.value.isSyncing) sync()
                if (manual) emit("登录成功")
            } else {
                _uiState.update {
                    it.copy(
                        session = SessionState.LoggedOut,
                        showWeb = true,
                        loginBusy = false,
                    )
                }
                if (manual) emit("尚未检测到登录，请完成登录后再试")
                else container.webSession.promptLogin()
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            _uiState.update {
                it.copy(
                    loginBusy = false,
                    session = if (it.session == SessionState.Preparing) SessionState.LoggedOut else it.session,
                    showWeb = true,
                )
            }
            if (manual) emit("检查登录状态失败：${error.toUserMessage()}")
        }
    }

    private suspend fun refreshLocal() {
        val local = runCatching { container.stickerRepository.loadLocal() }.getOrDefault(emptyList())
        _uiState.update { it.copy(stickers = local) }
    }

    private fun isHomePageUrl(url: String): Boolean = runCatching {
        val parsed = Uri.parse(url)
        parsed.scheme == "https" && parsed.host == DouyinDefaults.HOME_HOST
    }.getOrDefault(false)

    private fun emit(message: String) {
        _messages.trySend(message)
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { AppViewModel(container) }
        }
    }
}
