package com.remsynch.douyinemoji.ui.home

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.request.ImageRequest
import com.remsynch.douyinemoji.domain.model.AnimatedOutputFormat
import com.remsynch.douyinemoji.domain.model.Sticker
import com.remsynch.douyinemoji.domain.model.StickerFilter
import com.remsynch.douyinemoji.domain.model.SyncStage
import com.remsynch.douyinemoji.ui.ExportUiState
import com.remsynch.douyinemoji.ui.SyncUiState
import com.remsynch.douyinemoji.ui.UiState
import com.remsynch.douyinemoji.ui.isBusy
import com.remsynch.douyinemoji.ui.isExporting
import com.remsynch.douyinemoji.ui.isSyncing
import com.remsynch.douyinemoji.ui.visibleStickers

private enum class ConfirmAction {
    ClearLocal,
    SwitchAccount,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: UiState,
    onSync: () -> Unit,
    onOpenSettings: () -> Unit,
    onCloseSettings: () -> Unit,
    onFilterChange: (StickerFilter) -> Unit,
    onToggleSelection: (String) -> Unit,
    onToggleSelectAll: () -> Unit,
    onExport: () -> Unit,
    onClearLocal: () -> Unit,
    onSwitchAccount: () -> Unit,
    onAnimatedFormatChange: (AnimatedOutputFormat) -> Unit,
    imageModel: (Sticker) -> ImageRequest,
    imageLoader: ImageLoader,
) {
    var pendingConfirmation by remember { mutableStateOf<ConfirmAction?>(null) }
    val visible = state.visibleStickers()
    val subtitle = when {
        state.isSyncing -> "正在同步收藏…"
        state.stickers.isEmpty() -> "还没有同步表情"
        else -> "已同步 ${state.stickers.size} 个表情"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(text = "我的收藏表情")
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onSync,
                        enabled = !state.isBusy,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "同步收藏表情",
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        enabled = !state.isBusy,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "设置",
                        )
                    }
                },
            )
        },
        bottomBar = {
            if (state.stickers.isNotEmpty()) {
                HomeBottomBar(
                    state = state,
                    onExport = onExport,
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val sync = state.sync
            if (sync is SyncUiState.Running) {
                SyncProgressCard(sync = sync)
            }
            if (state.stickers.isNotEmpty()) {
                FilterRow(
                    filter = state.filter,
                    visible = visible,
                    selectedIds = state.selectedIds,
                    onFilterChange = onFilterChange,
                    onToggleSelectAll = onToggleSelectAll,
                )
            }
            when {
                state.stickers.isEmpty() -> EmptyState(
                    syncing = state.isSyncing,
                    onSync = onSync,
                )

                visible.isEmpty() -> FilterEmptyState(
                    filter = state.filter,
                )

                else -> StickerGrid(
                    stickers = visible,
                    selectedIds = state.selectedIds,
                    exporting = state.isExporting,
                    onToggleSelection = onToggleSelection,
                    imageModel = imageModel,
                    imageLoader = imageLoader,
                )
            }
        }
    }

    if (state.settingsOpen) {
        SettingsSheet(
            format = state.animatedFormat,
            onFormatChange = onAnimatedFormatChange,
            onDismiss = onCloseSettings,
            onRequestClearLocal = {
                pendingConfirmation = ConfirmAction.ClearLocal
                onCloseSettings()
            },
            onRequestSwitchAccount = {
                pendingConfirmation = ConfirmAction.SwitchAccount
                onCloseSettings()
            },
        )
    }

    pendingConfirmation?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingConfirmation = null },
            title = {
                Text(
                    when (action) {
                        ConfirmAction.ClearLocal -> "清除本地表情？"
                        ConfirmAction.SwitchAccount -> "切换抖音账号？"
                    },
                )
            },
            text = {
                Text(
                    when (action) {
                        ConfirmAction.ClearLocal ->
                            "将删除本机已同步的原图和转码缓存，不会影响抖音里的收藏。"
                        ConfirmAction.SwitchAccount ->
                            "将清除网页登录 Cookie 和本机缓存并返回登录页，需要用新账号重新登录。"
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingConfirmation = null
                        when (action) {
                            ConfirmAction.ClearLocal -> onClearLocal()
                            ConfirmAction.SwitchAccount -> onSwitchAccount()
                        }
                    },
                ) {
                    Text("继续")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmation = null }) {
                    Text("取消")
                }
            },
        )
    }
}

@Composable
private fun SyncProgressCard(sync: SyncUiState.Running) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            when (val stage = sync.stage) {
                SyncStage.Fetching -> {
                    Text(
                        text = "正在读取收藏表情列表…",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.size(10.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                is SyncStage.Downloading -> {
                    val progress = if (stage.total <= 0) 0f else stage.done.toFloat() / stage.total
                    Text(
                        text = "正在下载原图 ${stage.done} / ${stage.total}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.size(10.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterRow(
    filter: StickerFilter,
    visible: List<Sticker>,
    selectedIds: Set<String>,
    onFilterChange: (StickerFilter) -> Unit,
    onToggleSelectAll: () -> Unit,
) {
    val allSelected = visible.isNotEmpty() && visible.all { it.id in selectedIds }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = filter == StickerFilter.All,
                onClick = { onFilterChange(StickerFilter.All) },
                label = { Text("全部") },
            )
            FilterChip(
                selected = filter == StickerFilter.Animated,
                onClick = { onFilterChange(StickerFilter.Animated) },
                label = { Text("动态") },
            )
            FilterChip(
                selected = filter == StickerFilter.Static,
                onClick = { onFilterChange(StickerFilter.Static) },
                label = { Text("静态") },
            )
        }
        TextButton(onClick = onToggleSelectAll) {
            Text(if (allSelected) "取消全选" else "全选")
        }
    }
}

@Composable
private fun EmptyState(
    syncing: Boolean,
    onSync: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Icon(
                imageVector = Icons.Rounded.EmojiEmotions,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .padding(22.dp)
                    .size(52.dp),
            )
        }
        Spacer(Modifier.size(20.dp))
        Text(
            text = if (syncing) "正在同步收藏表情" else "同步你的抖音收藏表情",
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.size(8.dp))
        Text(
            text = "一次读取全部收藏或自定义表情，保留原始格式。动态表情可转成 MP4 或 GIF 保存到相册。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.size(22.dp))
        Button(
            onClick = onSync,
            enabled = !syncing,
        ) {
            if (syncing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(if (syncing) "同步中…" else "同步收藏表情")
        }
    }
}

@Composable
private fun FilterEmptyState(filter: StickerFilter) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = when (filter) {
                StickerFilter.Animated -> "已同步的表情里没有动态图"
                StickerFilter.Static -> "已同步的表情里没有静态图"
                StickerFilter.All -> "还没有表情"
            },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.size(8.dp))
        Text(
            text = "切换上方筛选条件查看其他表情",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun HomeBottomBar(
    state: UiState,
    onExport: () -> Unit,
) {
    val export = state.export
    Surface(
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "已选 ${state.selectedIds.size} / ${state.stickers.size}",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = if (state.isExporting) "正在保存到相册…" else "保存位置：相册 / 抖音表情",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            Button(
                onClick = onExport,
                enabled = state.selectedIds.isNotEmpty() && !state.isBusy,
            ) {
                if (export is ExportUiState.Running) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("导出中 ${export.done}/${export.total}")
                } else {
                    Text("保存到相册")
                }
            }
        }
    }
}

