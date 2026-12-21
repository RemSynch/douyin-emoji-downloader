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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.remsynch.douyinemoji.BuildConfig
import com.remsynch.douyinemoji.domain.model.AnimatedOutputFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    format: AnimatedOutputFormat,
    onFormatChange: (AnimatedOutputFormat) -> Unit,
    onDismiss: () -> Unit,
    onRequestClearLocal: () -> Unit,
    onRequestSwitchAccount: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = "设置",
                style = MaterialTheme.typography.headlineMedium,
            )
            Spacer(Modifier.size(16.dp))

            Text(
                text = "动态表情导出格式",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.size(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = format == AnimatedOutputFormat.MP4,
                    onClick = { onFormatChange(AnimatedOutputFormat.MP4) },
                    label = { Text("MP4（推荐）") },
                )
                FilterChip(
                    selected = format == AnimatedOutputFormat.GIF,
                    onClick = { onFormatChange(AnimatedOutputFormat.GIF) },
                    label = { Text("GIF（循环）") },
                )
            }
            Spacer(Modifier.size(6.dp))
            Text(
                text = if (format == AnimatedOutputFormat.MP4) {
                    "MP4 在所有系统相册里都能直接播放，适合作为默认选择。"
                } else {
                    "GIF 会无限循环，但文件更大、颜色表现略弱于 MP4。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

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
                    "签名：abogus 2.1.1（MIT） · 转码：Mobile-FFmpeg 4.4",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
