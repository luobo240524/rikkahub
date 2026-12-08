package me.rerere.rikkahub.ui.components.ai

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.dokar.sonner.ToastType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.Star
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.stickers.Sticker
import me.rerere.rikkahub.data.stickers.StickerStore
import me.rerere.rikkahub.ui.context.LocalToaster

private val PASTE_URL_TOKEN = Regex("""https?://\S+""")

/** 拖动排序:找指针落点所在的网格项下标(网格里只有贴纸项,visibleItemsInfo.index=全列表下标) */
private fun hitGridIndex(state: LazyGridState, pos: Offset): Int? =
    state.layoutInfo.visibleItemsInfo.firstOrNull {
        pos.x >= it.offset.x && pos.x < it.offset.x + it.size.width &&
            pos.y >= it.offset.y && pos.y < it.offset.y + it.size.height
    }?.index

/**
 * 解析批量粘贴文本：每行抓取 http 开头 token 作为直链，
 * 删除直链后的剩余文字清理分隔符后整体作为含义描述（位置不限前后）。
 */
fun parseStickerPasteLines(text: String): List<Pair<String, String>> {
    return text.lines().mapNotNull { raw ->
        val line = raw.trim()
        if (line.isBlank()) return@mapNotNull null
        val url = PASTE_URL_TOKEN.find(line)?.value ?: return@mapNotNull null
        var desc = line.replace(url, " ")
        desc = desc.replace(Regex("""[\s|｜,，;；\-—、]+"""), " ").trim()
        url to desc
    }
}

/**
 * 贴纸面板：展示贴纸库、点击加入输入框待发送、相册导入（先选图再填描述）、
 * 批量直链导入、长按弹出操作菜单（置顶/删除）。
 */
@Composable
fun StickerPanel(
    stickers: List<Sticker>,
    stickerUrl: (Sticker) -> String,
    store: StickerStore,
    onPick: (Sticker) -> Unit,
    onImportUrls: (entries: List<Pair<String, String>>) -> Unit,
    onImportUri: (uri: android.net.Uri, description: String) -> Unit,
    onRemove: (Sticker) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val toaster = LocalToaster.current
    var pasteText by remember { mutableStateOf("") }
    // 批量粘贴输入框默认收起，点按钮展开（r428）
    var pasteExpanded by remember { mutableStateOf(false) }
    // 相册选图后待确认的图片，弹出含义描述编辑框
    var pendingUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var pendingDesc by remember { mutableStateOf("") }
    // 长按弹出的操作菜单目标
    var menuTarget by remember { mutableStateOf<Sticker?>(null) }
    // 待删除的贴纸（菜单内确认）
    var deleteTarget by remember { mutableStateOf<Sticker?>(null) }
    // 待修改含义的贴纸（菜单内进入编辑）
    var editTarget by remember { mutableStateOf<Sticker?>(null) }
    var editDesc by remember { mutableStateOf("") }
    // 批量管理模式
    var selectionMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateOf(setOf<String>()) }

    // ── 拖动排序(r426):排序模式下长按贴纸拖到目标格,松手落位;顺序=助手可见顺序(s1..sN) ──
    var sortingMode by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val dragScope = rememberCoroutineScope()
    var dragId by remember { mutableStateOf<String?>(null) }
    var targetIdx by remember { mutableStateOf(-1) }
    var lastDragPos by remember { mutableStateOf(Offset.Zero) }
    var dragActive by remember { mutableStateOf(false) }

    // 拖住不动贴在上下边缘时持续自动滚动(滚动后重新计算指针下的目标格)
    LaunchedEffect(dragActive) {
        if (!dragActive) return@LaunchedEffect
        while (true) {
            val viewportH = gridState.layoutInfo.viewportSize.height.toFloat()
            val edge = 56f
            val delta = when {
                lastDragPos.y < edge -> -72f
                lastDragPos.y > viewportH - edge -> 72f
                else -> 0f
            }
            if (delta != 0f) {
                gridState.dispatchRawDelta(delta)
                hitGridIndex(gridState, lastDragPos)?.let { hit ->
                    if (dragId != null && hit != -1) targetIdx = hit
                }
            }
            delay(16)
        }
    }

    val pickMedia = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingUri = uri
            pendingDesc = ""
        }
    }

    // 相册导入确认对话框：预览 + 必填含义描述
    pendingUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingUri = null },
            title = { Text(stringResource(R.string.sticker_panel_desc_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AsyncImage(
                        model = uri.toString(),
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                    OutlinedTextField(
                        value = pendingDesc,
                        onValueChange = { pendingDesc = it },
                        placeholder = { Text(stringResource(R.string.sticker_panel_desc_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = pendingDesc.isNotBlank(),
                    onClick = {
                        onImportUri(uri, pendingDesc)
                        pendingUri = null
                        pendingDesc = ""
                    },
                ) {
                    Text(stringResource(R.string.sticker_panel_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingUri = null }) {
                    Text(stringResource(R.string.sticker_panel_cancel))
                }
            },
        )
    }

    // 删除确认对话框
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.sticker_panel_delete_confirm_title)) },
            text = {
                if (target.description.isNotBlank()) {
                    Text(stringResource(R.string.sticker_panel_desc_value, target.description))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onRemove(target)
                    deleteTarget = null
                    menuTarget = null
                    toaster.show(
                        message = context.getString(R.string.sticker_panel_removed),
                        type = ToastType.Success,
                    )
                }) {
                    Text(stringResource(R.string.sticker_panel_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    menuTarget = target
                }) {
                    Text(stringResource(R.string.sticker_panel_back))
                }
            },
        )
    }

    // 修改含义编辑对话框
    editTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { editTarget = null },
            title = { Text(stringResource(R.string.sticker_panel_edit_desc)) },
            text = {
                OutlinedTextField(
                    value = editDesc,
                    onValueChange = { editDesc = it },
                    label = { Text(stringResource(R.string.sticker_panel_edit_desc_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    store.updateDescription(target.id, editDesc)
                    editTarget = null
                    toaster.show(
                        message = context.getString(R.string.sticker_panel_desc_updated),
                        type = ToastType.Success,
                    )
                }) {
                    Text(stringResource(R.string.sticker_panel_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { editTarget = null }) {
                    Text(stringResource(R.string.sticker_panel_cancel))
                }
            },
        )
    }

    // 长按操作菜单：置顶 / 删除
    menuTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { menuTarget = null },
            title = { Text(stringResource(R.string.sticker_panel_menu_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (target.description.isNotBlank()) {
                        Text(stringResource(R.string.sticker_panel_desc_value, target.description))
                    }
                    Text(
                        text = stringResource(
                            if (target.pinned) R.string.sticker_panel_pinned_yes
                            else R.string.sticker_panel_pinned_no
                        ),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        editTarget = target
                        editDesc = target.description
                        menuTarget = null
                    }) {
                        Text(stringResource(R.string.sticker_panel_edit_desc))
                    }
                    TextButton(onClick = {
                        store.setPinned(target.id, !target.pinned)
                        menuTarget = null
                    }) {
                        Text(
                            stringResource(
                                if (target.pinned) R.string.sticker_panel_unpin
                                else R.string.sticker_panel_pin
                            )
                        )
                    }
                    TextButton(onClick = {
                        deleteTarget = target
                        menuTarget = null
                    }) {
                        Text(
                            stringResource(R.string.sticker_panel_delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    // 进入批量管理模式，并预选当前贴纸
                    selectionMode = true
                    selectedIds.value = setOf(target.id)
                    menuTarget = null
                }) {
                    Text(stringResource(R.string.sticker_panel_batch_select))
                }
            },
        )
    }

    // 批量管理操作栏
    if (selectionMode) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
            shape = RoundedCornerShape(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.sticker_panel_batch_selected, selectedIds.value.size),
                    style = MaterialTheme.typography.labelMedium,
                )
                Row {
                    TextButton(onClick = {
                        selectedIds.value = stickers.map { it.id }.toSet()
                    }) {
                        Text(stringResource(R.string.sticker_panel_batch_select_all))
                    }
                    TextButton(onClick = {
                        if (selectedIds.value.isNotEmpty()) {
                            store.removeAll(selectedIds.value)
                            toaster.show(
                                message = context.getString(
                                    R.string.sticker_panel_batch_deleted, selectedIds.value.size
                                ),
                                type = ToastType.Success,
                            )
                        }
                        selectedIds.value = emptySet()
                        selectionMode = false
                    }) {
                        Text(
                            stringResource(R.string.sticker_panel_delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    TextButton(onClick = {
                        selectedIds.value = emptySet()
                        selectionMode = false
                    }) {
                        Text(stringResource(R.string.sticker_panel_cancel))
                    }
                }
            }
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // r428：批量粘贴/相册导入/拖动排序三个按钮同一行；粘贴框点开才展开
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = { pasteExpanded = !pasteExpanded },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = HugeIcons.Add01,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = stringResource(
                            if (pasteExpanded) R.string.sticker_panel_paste_collapse
                            else R.string.sticker_panel_paste_button
                        ),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                TextButton(
                    onClick = {
                        pickMedia.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = HugeIcons.Add01,
                        contentDescription = stringResource(R.string.sticker_panel_import_gallery),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = stringResource(R.string.sticker_panel_import_gallery),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                // 拖动排序模式开关(r426)，提示改为 toast，不再占一行
                TextButton(
                    onClick = {
                        sortingMode = !sortingMode
                        dragId = null
                        targetIdx = -1
                        dragActive = false
                        if (sortingMode) {
                            toaster.show(
                                message = context.getString(R.string.sticker_panel_sort_hint),
                                type = ToastType.Info,
                            )
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(
                            if (sortingMode) R.string.sticker_panel_sort_mode_on
                            else R.string.sticker_panel_sort_mode
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (sortingMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (pasteExpanded) {
                OutlinedTextField(
                    value = pasteText,
                    onValueChange = { pasteText = it },
                    placeholder = {
                        Text(
                            stringResource(R.string.sticker_panel_paste_hint),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                    textStyle = MaterialTheme.typography.labelMedium,
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    enabled = pasteText.isNotBlank(),
                    onClick = {
                        val entries = parseStickerPasteLines(pasteText)
                        pasteText = ""
                        if (entries.isEmpty()) {
                            toaster.show(
                                message = context.getString(R.string.sticker_panel_no_url_found),
                                type = ToastType.Error,
                            )
                        } else {
                            pasteExpanded = false
                            onImportUrls(entries)
                        }
                    },
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(stringResource(R.string.sticker_panel_add))
                }
            }

            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(5),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .then(
                        if (sortingMode) Modifier.pointerInput(sortingMode) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { pos ->
                                    val hit = hitGridIndex(gridState, pos)
                                    dragId = hit?.let { idx ->
                                        (gridState.layoutInfo.visibleItemsInfo
                                            .firstOrNull { it.index == idx })?.key as? String
                                    }
                                    targetIdx = hit ?: -1
                                    lastDragPos = pos
                                    dragActive = dragId != null
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val pos = change.position
                                    lastDragPos = pos
                                    val hit = hitGridIndex(gridState, pos)
                                    if (hit != null && hit >= 0) targetIdx = hit
                                },
                                onDragEnd = {
                                    val id = dragId
                                    if (id != null && targetIdx >= 0) {
                                        dragScope.launch { store.moveTo(id, targetIdx) }
                                    }
                                    dragId = null
                                    targetIdx = -1
                                    dragActive = false
                                },
                                onDragCancel = {
                                    dragId = null
                                    targetIdx = -1
                                    dragActive = false
                                },
                            )
                        } else Modifier
                    ),
            ) {
                itemsIndexed(stickers, key = { _, item -> item.id }) { index, sticker ->
                    val isSelected = sticker.id in selectedIds.value
                    val isDragging = dragId == sticker.id
                    val isTarget = sortingMode && dragId != null && dragId != sticker.id && targetIdx == index
                    Box(
                        modifier = Modifier
                            .animateItem()
                            .size(64.dp)
                            .then(
                                if (isTarget) Modifier.border(
                                    width = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(8.dp),
                                ) else Modifier
                            )
                            .graphicsLayer { alpha = if (isDragging) 0.4f else 1f }
                            .then(
                                if (!sortingMode) Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .combinedClickable(
                                        onClick = {
                                            if (selectionMode) {
                                                // 批量模式：点击切换选中
                                                selectedIds.value = if (sticker.id in selectedIds.value) {
                                                    selectedIds.value - sticker.id
                                                } else {
                                                    selectedIds.value + sticker.id
                                                }
                                            } else {
                                                store.incrementUse(sticker.id)
                                                onPick(sticker)
                                            }
                                        },
                                        onLongClick = {
                                            menuTarget = sticker
                                        },
                                    )
                                else Modifier
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = stickerUrl(sticker),
                            contentDescription = sticker.description,
                            modifier = Modifier.size(60.dp),
                        )
                        if (sticker.pinned) {
                            Text(
                                text = "⭐",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.align(Alignment.TopEnd),
                            )
                        }
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "✓",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
