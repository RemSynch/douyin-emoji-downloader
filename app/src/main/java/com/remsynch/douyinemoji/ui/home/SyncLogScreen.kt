package com.remsynch.douyinemoji.ui.home

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.ImageLoader
import com.remsynch.douyinemoji.data.local.ExportLogEntry
import com.remsynch.douyinemoji.data.local.ExportLogStore
import com.remsynch.douyinemoji.data.local.SyncLogEntry
import com.remsynch.douyinemoji.domain.model.Sticker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private fun sizeText(bytes: Long): String = if (bytes < 1024 * 1024) "${(bytes + 1023) / 1024} KB" else String.format(Locale.getDefault(), "%.2f MB", bytes / 1048576.0)
private fun dateText(time: Long): String = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(time))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncLogScreen(stickers: List<Sticker>, logStore: ExportLogStore, imageLoader: ImageLoader, onBack: () -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    var logs by remember { mutableStateOf<List<ExportLogEntry>>(emptyList()) }
    var synced by remember { mutableStateOf<List<SyncLogEntry>>(emptyList()) }
    var loadError by remember { mutableStateOf(false) }
    LaunchedEffect(logStore, stickers) {
        runCatching { withContext(Dispatchers.IO) {
            logStore.recordSynced(stickers, replace = false)
            logStore.loadSynced() to logStore.load()
        } }.onSuccess { (syncEntries, exports) -> synced = syncEntries; logs = exports }
            .onFailure { loadError = true }
    }
    BackHandler(onBack = onBack)
    Scaffold(topBar = {
        TopAppBar(title = { Text("同步与保存记录") }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回") }
        })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            ScrollableTabRow(selectedTabIndex = page) {
                listOf("已同步 ${synced.size}", "保存记录 ${logs.size}", "仅压缩").forEachIndexed { index, title ->
                    Tab(selected = page == index, onClick = { page = index }, text = { Text(title) })
                }
            }
            Text(
                when (page) {
                    0 -> "同步原图记录；清除缓存后记录仍保留，图片标记为已清理。旧记录从当前本地原图补录。"
                    else -> "仅记录启用记录功能后的保存；删除相册文件后记录仍保留。压缩前指转换为 GIF 后的大小。"
                },
                modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall,
            )
            if (loadError && page != 0) Text("读取保存记录失败", modifier = Modifier.padding(16.dp))
            if (page == 0) {
                LazyColumn {
                    items(synced, key = { it.sourcePath }) { sticker ->
                        ListItem(
                            headlineContent = { Text(File(sticker.sourcePath).name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text("${sizeText(sticker.sourceBytes)} · ${dateText(sticker.time)}\n应用内部存储 / stickers${if (File(sticker.sourcePath).isFile) "" else "（已清理）"}") },
                            leadingContent = { AsyncImage(model = File(sticker.sourcePath), imageLoader = imageLoader, contentDescription = "同步图片", contentScale = ContentScale.Crop, modifier = Modifier.size(56.dp)) },
                        )
                    }
                }
            } else {
                val visible = if (page == 2) logs.filter { it.compressed } else logs
                if (visible.isEmpty()) Text("暂无记录", modifier = Modifier.padding(20.dp))
                LazyColumn {
                    items(visible) { entry ->
                        ListItem(
                            headlineContent = { Text(entry.outputName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                val compression = when {
                                    entry.compressed -> "压缩：${sizeText(entry.beforeCompressionBytes!!)} → ${sizeText(entry.outputBytes)}"
                                    entry.beforeCompressionBytes != null -> "已尝试压缩，未缩小：${sizeText(entry.outputBytes)}"
                                    else -> "未压缩 · ${sizeText(entry.outputBytes)}"
                                }
                                Text("$compression · 原图 ${sizeText(entry.sourceBytes)}\n${dateText(entry.time)} · DCIM/抖音表情/${entry.outputName}")
                            },
                            leadingContent = { AsyncImage(model = Uri.parse(entry.outputUri), imageLoader = imageLoader, contentDescription = "保存的图片", contentScale = ContentScale.Crop, modifier = Modifier.size(56.dp)) },
                        )
                    }
                }
            }
        }
    }
}
