package com.remsynch.douyinemoji.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.PlatformTextStyle
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.remsynch.douyinemoji.domain.model.Sticker
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun StickerGrid(
    stickers: List<Sticker>,
    selectedIds: Set<String>,
    exporting: Boolean,
    onToggleSelection: (String) -> Unit,
    onSetSelection: (String, Boolean) -> Unit,
    imageModel: (Sticker) -> ImageRequest,
    imageLoader: ImageLoader,
) {
    val gridState = rememberLazyGridState()
    val selectedNow = rememberUpdatedState(selectedIds)
    val setSelectionNow = rememberUpdatedState(onSetSelection)
    val scope = rememberCoroutineScope()
    var draggingSelection by remember { mutableStateOf(false) }
    LazyVerticalGrid(
        state = gridState,
        userScrollEnabled = !draggingSelection,
        columns = GridCells.Adaptive(minSize = 92.dp),
        modifier = Modifier.fillMaxSize().pointerInput(stickers, exporting) {
            if (!exporting) {
                var pointer = Offset.Zero
                var selecting = true
                var active = false
                var scrollJob: Job? = null
                val visited = mutableSetOf<String>()
                fun selectAt(position: Offset) {
                    val item = gridState.layoutInfo.visibleItemsInfo.firstOrNull {
                        position.x >= it.offset.x && position.x < it.offset.x + it.size.width &&
                            position.y >= it.offset.y && position.y < it.offset.y + it.size.height
                    } ?: return
                    val id = item.key as? String ?: return
                    if (visited.add(id)) setSelectionNow.value(id, selecting)
                }
                detectDragGesturesAfterLongPress(
                    onDragStart = { position ->
                        pointer = position
                        visited.clear()
                        val first = gridState.layoutInfo.visibleItemsInfo.firstOrNull {
                            position.x >= it.offset.x && position.x < it.offset.x + it.size.width &&
                                position.y >= it.offset.y && position.y < it.offset.y + it.size.height
                        }?.key as? String
                        active = first != null
                        if (first != null) {
                            draggingSelection = true
                            selecting = first !in selectedNow.value
                            selectAt(position)
                            scrollJob = scope.launch {
                                while (isActive) {
                                    val edge = 64.dp.toPx()
                                    val height = gridState.layoutInfo.viewportSize.height.toFloat()
                                    val scroll = when {
                                        pointer.y < edge -> -12.dp.toPx()
                                        pointer.y > height - edge -> 12.dp.toPx()
                                        else -> 0f
                                    }
                                    if (scroll != 0f) { gridState.scrollBy(scroll); selectAt(pointer) }
                                    delay(35)
                                }
                            }
                        }
                    },
                    onDrag = { change, amount ->
                        if (active) {
                            val start = pointer
                            pointer += amount
                            val steps = (amount.getDistance() / 20.dp.toPx()).toInt().coerceAtLeast(1)
                            for (step in 1..steps) selectAt(start + (pointer - start) * (step.toFloat() / steps))
                            change.consume()
                        }
                    },
                    onDragEnd = { scrollJob?.cancel(); active = false; draggingSelection = false },
                    onDragCancel = { scrollJob?.cancel(); active = false; draggingSelection = false },
                )
            }
        },
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(
            items = stickers,
            key = { it.id },
        ) { sticker ->
            StickerTile(
                sticker = sticker,
                selected = sticker.id in selectedIds,
                enabled = !exporting,
                onClick = { onToggleSelection(sticker.id) },
                imageModel = imageModel(sticker),
                imageLoader = imageLoader,
            )
        }
    }
}

@Composable
private fun StickerTile(
    sticker: Sticker,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    imageModel: ImageRequest,
    imageLoader: ImageLoader,
) {
    val description = if (sticker.animated) "动态表情" else "静态表情"
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
            .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)) else Modifier)
            .clickable(
                enabled = enabled,
                onClickLabel = if (selected) "取消选择" else "选择表情",
                onClick = onClick,
            )
            .semantics {
                contentDescription = description
                this.selected = selected
            },
    ) {
        AsyncImage(
            model = imageModel,
            imageLoader = imageLoader,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp),
        )

        if (sticker.animated) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp),
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.55f),
            ) {
                Text(
                    text = "动",
                    color = Color.White,
                    fontSize = 10.sp,
                    style = TextStyle(lineHeight = 10.sp, platformStyle = PlatformTextStyle(includeFontPadding = false), lineHeightStyle = LineHeightStyle(alignment = LineHeightStyle.Alignment.Center, trim = LineHeightStyle.Trim.Both)),
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }

        Surface(
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
            shape = RoundedCornerShape(5.dp),
            color = Color.Black.copy(alpha = 0.65f),
        ) {
            Text(
                text = if (sticker.byteSize < 1024 * 1024) "${(sticker.byteSize + 1023) / 1024} KB"
                    else String.format(java.util.Locale.getDefault(), "%.1f MB", sticker.byteSize / 1048576.0),
                color = Color.White,
                fontSize = 10.sp,
                style = TextStyle(lineHeight = 10.sp, platformStyle = PlatformTextStyle(includeFontPadding = false), lineHeightStyle = LineHeightStyle(alignment = LineHeightStyle.Alignment.Center, trim = LineHeightStyle.Trim.Both)),
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 0.dp),
            )
        }

        SelectionBadge(
            selected = selected,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp),
        )
    }
}

@Composable
private fun SelectionBadge(
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color.Black.copy(alpha = 0.35f)
                },
            )
            .border(1.5.dp, Color.White.copy(alpha = 0.9f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}
