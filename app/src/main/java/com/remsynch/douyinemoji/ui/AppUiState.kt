package com.remsynch.douyinemoji.ui

import com.remsynch.douyinemoji.domain.model.AnimatedOutputFormat
import com.remsynch.douyinemoji.domain.model.Sticker
import com.remsynch.douyinemoji.domain.model.StickerFilter
import com.remsynch.douyinemoji.domain.model.SyncStage
import com.remsynch.douyinemoji.domain.model.ExportProgress

enum class SessionState {
    Preparing,
    LoggedOut,
    LoggedIn,
}

sealed interface SyncUiState {
    data object Idle : SyncUiState

    data class Running(val stage: SyncStage) : SyncUiState
}

sealed interface ExportUiState {
    data object Idle : ExportUiState

    data class Running(val progress: ExportProgress) : ExportUiState
}

data class UiState(
    val session: SessionState = SessionState.Preparing,
    val showWeb: Boolean = false,
    val loginBusy: Boolean = false,
    val stickers: List<Sticker> = emptyList(),
    val selectedIds: Set<String> = emptySet(),
    val filter: StickerFilter = StickerFilter.All,
    val sync: SyncUiState = SyncUiState.Idle,
    val export: ExportUiState = ExportUiState.Idle,
    val animatedFormat: AnimatedOutputFormat = AnimatedOutputFormat.GIF,
    val gifCompression: Boolean = true,
    val gifTargetKb: Int = 975,
    val settingsOpen: Boolean = false,
)

fun UiState.visibleStickers(): List<Sticker> = when (filter) {
    StickerFilter.All -> stickers
    StickerFilter.Static -> stickers.filter { !it.animated }
    StickerFilter.Animated -> stickers.filter { it.animated }
}

val UiState.isSyncing: Boolean
    get() = sync is SyncUiState.Running

val UiState.isExporting: Boolean
    get() = export is ExportUiState.Running

val UiState.isBusy: Boolean
    get() = isSyncing || isExporting
