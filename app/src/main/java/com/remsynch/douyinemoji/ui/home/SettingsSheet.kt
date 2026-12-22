package com.remsynch.douyinemoji.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.remsynch.douyinemoji.BuildConfig
import com.remsynch.douyinemoji.domain.model.AnimatedOutputFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    onFullSync: () -> Unit,
    format: AnimatedOutputFormat,
    onFormatChange: (AnimatedOutputFormat) -> Unit,
    gifCompression: Boolean,
    gifTargetKb: Int,
    onGifCompressionChange: (Boolean) -> Unit,
    onGifTargetChange: (Int) -> Unit,
    onDismiss: () -> Unit,
    onRequestClearLocal: () -> Unit,
    onRequestSwitchAccount: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var targetText by rememberSaveable(gifTargetKb) { mutableStateOf(gifTargetKb.toString()) }
    val targetValue = targetText.toIntOrNull()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = "设置",
                style = MaterialTheme.typography.headlineMedium,
            )
            Spacer(Modifier.size(16.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("收藏同步", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.size(4.dp))
                    Text("默认增量同步。距上次校准满 7 天后，下次同步会自动全量核对。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(12.dp))
                OutlinedButton(onClick = onFullSync) {
                    Icon(Icons.Rounded.Sync, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("全量同步")
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
            Text(
                text = "动态表情导出格式",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.size(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = format == AnimatedOutputFormat.MP4,
                    onClick = { onFormatChange(AnimatedOutputFormat.MP4) },
                    label = { Text("MP4") },
                )
                FilterChip(
                    selected = format == AnimatedOutputFormat.GIF,
                    onClick = { onFormatChange(AnimatedOutputFormat.GIF) },
                    label = { Text("GIF（推荐）") },
                )
            }
            Spacer(Modifier.size(6.dp))
            Text(
                text = if (format == AnimatedOutputFormat.MP4) {
                    "MP4 适合视频播放；需要在微信中作为动图使用时请选择 GIF。"
                } else {
                    "GIF 会无限循环；压缩保持原尺寸，优先保留帧数，结合 Gifsicle 优化和调色，仍超标时抽帧，动画可能不够流畅。未达标时保留体积最小的版本。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("自动压缩 GIF", modifier = Modifier.weight(1f))
                Switch(checked = gifCompression, onCheckedChange = onGifCompressionChange)
            }
            if (gifCompression) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = targetText,
                        onValueChange = { targetText = it.filter(Char::isDigit).take(5) },
                        label = { Text("目标大小（KB）") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = targetValue == null || targetValue !in 50..10000,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { targetValue?.let(onGifTargetChange) }, enabled = targetValue != null && targetValue in 50..10000 && targetValue != gifTargetKb) { Text("保存") }
                }
                Text("默认 975 KB（998400 字节），范围 50–10000 KB；列表显示原图大小。无法达到目标时保存最小结果并提示。", style = MaterialTheme.typography.bodySmall)
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            Text(
                text = "数据与账号",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.size(8.dp))
            OutlinedButton(
                onClick = onRequestClearLocal,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteSweep,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("清除本地已同步表情")
            }
            Spacer(Modifier.size(4.dp))
            Text(
                text = "只删除本机缓存，不会删除抖音收藏。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(10.dp))
            OutlinedButton(
                onClick = onRequestSwitchAccount,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("退出登录并切换账号")
            }
            Spacer(Modifier.size(4.dp))
            Text(
                text = "会清除网页登录 Cookie 和本机表情缓存，需要重新登录。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            Text(
                text = "关于",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.size(6.dp))
            Text(
                text = "版本 ${BuildConfig.VERSION_NAME}\n" +
                    "只同步当前账号的收藏/自定义表情；系统表情、未收藏的聊天表情不在范围内。\n" +
                    "签名：abogus 2.1.1（MIT） · 转码：Mobile-FFmpeg 4.4 · Gifsicle 1.100",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
