package me.rerere.rikkahub.ui.pages.setting

import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Image02
import me.rerere.hugeicons.stroke.Clean
import me.rerere.hugeicons.stroke.Delete01
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.db.entity.ManagedFileEntity
import me.rerere.rikkahub.data.files.FileFolders
import me.rerere.rikkahub.data.files.FileReferenceScanner
import me.rerere.rikkahub.data.files.FileReferenceSnapshot
import me.rerere.rikkahub.data.files.FilesManager
import me.rerere.rikkahub.phoneuse.PHONE_USE_SCREENSHOT_NAME
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.fileSizeToString
import org.koin.compose.koinInject
import java.io.File
import java.util.concurrent.TimeUnit

private enum class FileCategory { LOCKED, CHAT, PHONE_SHOT, ORPHAN }

private enum class FileFilter(val label: String) {
    ALL("全部"),
    IN_USE("使用中"),
    ORPHAN("未引用"),
    PHONE_SHOT("手机截图"),
}

private enum class CleanGroup(val title: String, val hint: String) {
    SAFE("安全清理", "只删没有被任何地方引用的文件"),
    CHAT("聊天图片", "保留头像/背景；旧消息图会失效"),
    PHONE_SHOT("手机操作截图", "Phone Use 刷小红书/抖音/微博产生"),
}

private enum class CleanOption(
    val group: CleanGroup,
    val title: String,
    val subtitle: String?,
    val days: Int?,
    val risky: Boolean,
) {
    ORPHANS_ALL(CleanGroup.SAFE, "全部未引用文件", "保留所有聊天图片、头像、背景、手机截图", null, false),
    ORPHANS_30(CleanGroup.SAFE, "30 天前的未引用文件", null, 30, false),
    CHAT_30(CleanGroup.CHAT, "30 天前的聊天图片", "不影响头像、聊天背景和最近的对话", 30, true),
    CHAT_ALL(CleanGroup.CHAT, "全部聊天图片（不含手机截图）", "保留头像/背景；历史对话图片会失效", null, true),
    PHONE_SHOTS(CleanGroup.PHONE_SHOT, "清理全部手机操作截图", "不影响聊天图片、头像和聊天背景", null, false),
}

private data class PendingClean(
    val option: CleanOption,
    val targets: List<ManagedFileEntity>,
)

private fun categorizeFile(file: ManagedFileEntity, snapshot: FileReferenceSnapshot?): FileCategory? {
    if (snapshot == null) return null
    if (file.relativePath in snapshot.lockedLabels) return FileCategory.LOCKED
    if (file.displayName == PHONE_USE_SCREENSHOT_NAME || file.displayName.startsWith("phone_use_screenshot")) {
        return FileCategory.PHONE_SHOT
    }
    if (file.relativePath in snapshot.messageReferences) return FileCategory.CHAT
    return FileCategory.ORPHAN
}

private fun cleanTargets(
    option: CleanOption,
    files: List<ManagedFileEntity>,
    categories: Map<Long, FileCategory?>,
): List<ManagedFileEntity> {
    val cutoff = option.days?.let { System.currentTimeMillis() - TimeUnit.DAYS.toMillis(it.toLong()) }
    return files.filter { file ->
        val category = categories[file.id]
        val categoryMatch = when (option) {
            CleanOption.ORPHANS_ALL, CleanOption.ORPHANS_30 -> category == FileCategory.ORPHAN
            CleanOption.CHAT_30, CleanOption.CHAT_ALL -> category == FileCategory.CHAT
            CleanOption.PHONE_SHOTS -> category == FileCategory.PHONE_SHOT
        }
        categoryMatch && (cutoff == null || file.createdAt < cutoff)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingFilesPage(
    filesManager: FilesManager = koinInject(),
    referenceScanner: FileReferenceScanner = koinInject(),
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val gridState = rememberLazyStaggeredGridState()
    val scope = rememberCoroutineScope()
    val toaster = LocalToaster.current
    val folder = FileFolders.UPLOAD

    val deletedToast = stringResource(R.string.setting_files_page_deleted_toast)
    val deleteFailedToast = stringResource(R.string.setting_files_page_delete_failed_toast)
    val cleanedToast = stringResource(R.string.setting_files_page_cleaned_toast)
    val cleanFailedToast = stringResource(R.string.setting_files_page_clean_failed_toast)
    val noFilesText = stringResource(R.string.setting_files_page_no_files)

    val files by filesManager.observe(folder).collectAsState(initial = emptyList())
    var referenceSnapshot by remember { mutableStateOf<FileReferenceSnapshot?>(null) }
    var scanning by remember { mutableStateOf(true) }
    var scanFailed by remember { mutableStateOf(false) }
    LaunchedEffect(folder) {
        scanning = true
        scanFailed = false
        runCatching { referenceScanner.scan(folder) }
            .onSuccess {
                referenceSnapshot = it
                scanFailed = false
            }
            .onFailure {
                referenceSnapshot = null
                scanFailed = true
            }
        scanning = false
    }

    val categories = remember(files, referenceSnapshot) {
        files.associate { it.id to categorizeFile(it, referenceSnapshot) }
    }
    val lockedFiles = files.filter { categories[it.id] == FileCategory.LOCKED }
    val chatFiles = files.filter { categories[it.id] == FileCategory.CHAT }
    val shotFiles = files.filter { categories[it.id] == FileCategory.PHONE_SHOT }
    val orphanFiles = files.filter { categories[it.id] == FileCategory.ORPHAN }
    val inUseCount = files.count { categories[it.id]?.let { c -> c != FileCategory.ORPHAN } == true }
    val totalSize = files.sumOf { it.sizeBytes }
    val shotSize = shotFiles.sumOf { it.sizeBytes }
    val orphanSize = orphanFiles.sumOf { it.sizeBytes }

    var selectedFilter by remember { mutableStateOf(FileFilter.ALL) }
    val visibleFiles = remember(files, categories, selectedFilter) {
        files.filter { file ->
            when (selectedFilter) {
                FileFilter.ALL -> true
                FileFilter.IN_USE -> categories[file.id]?.let { it != FileCategory.ORPHAN } == true
                FileFilter.ORPHAN -> categories[file.id] == FileCategory.ORPHAN
                FileFilter.PHONE_SHOT -> categories[file.id] == FileCategory.PHONE_SHOT
            }
        }
    }

    var pendingDelete by remember { mutableStateOf<ManagedFileEntity?>(null) }
    var showCleanSheet by remember { mutableStateOf(false) }
    var selectedCleanOption by remember { mutableStateOf(CleanOption.ORPHANS_ALL) }
    var pendingClean by remember { mutableStateOf<PendingClean?>(null) }

    fun performClean(targets: List<ManagedFileEntity>) {
        scope.launch {
            var allOk = true
            targets.forEach { target ->
                if (!filesManager.delete(target.id, deleteFromDisk = true)) allOk = false
            }
            toaster.show(if (allOk) cleanedToast else cleanFailedToast)
        }
    }

    if (pendingDelete != null) {
        val target = pendingDelete!!
        val category = categories[target.id]
        val warning = when (category) {
            FileCategory.CHAT -> "该文件被聊天消息引用，删除后旧消息里的图片会失效（不影响头像和聊天背景）。"
            FileCategory.PHONE_SHOT -> "这是手机操作截图，删除后旧聊天里的截图会失效（不影响头像、聊天背景和其它聊天图片）。"
            else -> null
        }
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(if (warning != null) "删除使用中的文件？" else "删除文件") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(target.displayName)
                    if (warning != null) {
                        Text(
                            text = warning,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            val ok = filesManager.delete(target.id, deleteFromDisk = true)
                            if (ok) toaster.show(deletedToast) else toaster.show(deleteFailedToast)
                            pendingDelete = null
                        }
                    }
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("取消")
                }
            }
        )
    }

    if (pendingClean != null) {
        val pending = pendingClean!!
        val sizeText = pending.targets.sumOf { it.sizeBytes }.fileSizeToString()
        AlertDialog(
            onDismissRequest = { pendingClean = null },
            title = {
                Text(if (pending.option == CleanOption.CHAT_ALL) "清理全部聊天图片？" else "清理 30 天前的聊天图片？")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("将删除 ${pending.targets.size} 个聊天图片（$sizeText，不含手机截图、头像、聊天背景）。")
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = "旧聊天里的图片将无法显示；头像和聊天背景会保留。此操作无法撤销。",
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selected = pending
                        pendingClean = null
                        performClean(selected.targets)
                    }
                ) {
                    Text("确认清理", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingClean = null }) {
                    Text("取消")
                }
            }
        )
    }

    if (showCleanSheet) {
        val sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
        ModalBottomSheet(
            onDismissRequest = { showCleanSheet = false },
            sheetState = sheetState,
        ) {
            CleanFilesSheet(
                files = files,
                categories = categories,
                scanning = scanning,
                scanFailed = scanFailed,
                selected = selectedCleanOption,
                onSelected = { selectedCleanOption = it },
                onCancel = { showCleanSheet = false },
                onClean = { option ->
                    showCleanSheet = false
                    if (referenceSnapshot == null) {
                        toaster.show(if (scanning) "正在检查引用，请稍候" else "引用检查失败，暂不能清理")
                    } else {
                        val targets = cleanTargets(option, files, categories)
                        when {
                            targets.isEmpty() -> toaster.show("没有可清理的文件")
                            option.risky -> pendingClean = PendingClean(option, targets)
                            else -> performClean(targets)
                        }
                    }
                },
            )
        }
    }

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.setting_files_page_title)) },
                navigationIcon = { BackButton() },
                actions = {
                    IconButton(
                        onClick = { showCleanSheet = true },
                        enabled = files.isNotEmpty(),
                    ) {
                        Icon(
                            imageVector = HugeIcons.Clean,
                            contentDescription = stringResource(R.string.setting_files_page_clean_content_description),
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor
    ) { innerPadding ->
        val layoutDirection = LocalLayoutDirection.current
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = innerPadding.calculateTopPadding(),
                    start = innerPadding.calculateStartPadding(layoutDirection),
                    end = innerPadding.calculateEndPadding(layoutDirection),
                )
        ) {
            StorageSummaryCard(
                scanning = scanning,
                scanFailed = scanFailed,
                totalCount = files.size,
                totalSize = totalSize,
                lockedCount = lockedFiles.size,
                chatCount = chatFiles.size,
                shotCount = shotFiles.size,
                shotSize = shotSize,
                orphanCount = orphanFiles.size,
                orphanSize = orphanSize,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 8.dp, bottom = 4.dp),
            )

            FilterRow(
                selected = selectedFilter,
                onSelected = { selectedFilter = it },
                allCount = files.size,
                inUseCount = inUseCount,
                orphanCount = orphanFiles.size,
                shotCount = shotFiles.size,
            )

            if (visibleFiles.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (files.isEmpty()) noFilesText else "此分类暂无文件")
                }
            } else {
                LazyVerticalStaggeredGrid(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        top = 8.dp,
                        end = 16.dp,
                        bottom = innerPadding.calculateBottomPadding() + 16.dp,
                    ),
                    verticalItemSpacing = 8.dp,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    state = gridState,
                    columns = StaggeredGridCells.Fixed(2)
                ) {
                    items(visibleFiles, key = { it.id }) { file ->
                        FileItem(
                            file = file,
                            fileOnDisk = filesManager.getFile(file),
                            category = categories[file.id],
                            lockedLabel = referenceSnapshot?.lockedLabels?.get(file.relativePath),
                            onDelete = { pendingDelete = file },
                            onLockedClick = {
                                toaster.show("头像/背景使用中，已锁定保护，不会被删除或清理")
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StorageSummaryCard(
    scanning: Boolean,
    scanFailed: Boolean,
    totalCount: Int,
    totalSize: Long,
    lockedCount: Int,
    chatCount: Int,
    shotCount: Int,
    shotSize: Long,
    orphanCount: Int,
    orphanSize: Long,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = "共 $totalCount 个文件",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = totalSize.fileSizeToString(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = when {
                    scanning -> "正在检查引用…"
                    scanFailed -> "引用检查失败，暂不能清理"
                    else -> "上传目录 · 头像/背景已锁定保护"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (scanFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
            FlowRow(
                modifier = Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatPill(
                    text = "🔒 头像/背景 $lockedCount 个",
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    content = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                StatPill(
                    text = "聊天图片 $chatCount 个",
                    container = MaterialTheme.colorScheme.primaryContainer,
                    content = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                StatPill(
                    text = "手机截图 $shotCount 张 · ${shotSize.fileSizeToString()}",
                    container = MaterialTheme.colorScheme.tertiaryContainer,
                    content = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                StatPill(
                    text = "未引用 $orphanCount 个 · ${orphanSize.fileSizeToString()}",
                    container = MaterialTheme.colorScheme.surfaceVariant,
                    content = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun StatPill(text: String, container: Color, content: Color) {
    Surface(shape = RoundedCornerShape(999.dp), color = container) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = content,
        )
    }
}

@Composable
private fun FilterRow(
    selected: FileFilter,
    onSelected: (FileFilter) -> Unit,
    allCount: Int,
    inUseCount: Int,
    orphanCount: Int,
    shotCount: Int,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = selected == FileFilter.ALL,
            onClick = { onSelected(FileFilter.ALL) },
            label = { Text("${FileFilter.ALL.label} $allCount") },
        )
        FilterChip(
            selected = selected == FileFilter.IN_USE,
            onClick = { onSelected(FileFilter.IN_USE) },
            label = { Text("${FileFilter.IN_USE.label} $inUseCount") },
        )
        FilterChip(
            selected = selected == FileFilter.ORPHAN,
            onClick = { onSelected(FileFilter.ORPHAN) },
            label = { Text("${FileFilter.ORPHAN.label} $orphanCount") },
        )
        FilterChip(
            selected = selected == FileFilter.PHONE_SHOT,
            onClick = { onSelected(FileFilter.PHONE_SHOT) },
            label = { Text("${FileFilter.PHONE_SHOT.label} $shotCount") },
        )
    }
}

@Composable
private fun CleanFilesSheet(
    files: List<ManagedFileEntity>,
    categories: Map<Long, FileCategory?>,
    scanning: Boolean,
    scanFailed: Boolean,
    selected: CleanOption,
    onSelected: (CleanOption) -> Unit,
    onCancel: () -> Unit,
    onClean: (CleanOption) -> Unit,
) {
    val selectedTargets = cleanTargets(selected, files, categories)
    val selectedSize = selectedTargets.sumOf { it.sizeBytes }.fileSizeToString()
    val ready = !scanning && !scanFailed

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 16.dp),
    ) {
        Text(
            text = "清理文件",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = when {
                scanning -> "正在检查引用…"
                scanFailed -> "引用检查失败，暂不能清理"
                else -> "头像和聊天背景永远受保护，不会被清理。聊天图片清理后，旧消息里的对应图片会失效。"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (scanFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
        )

        CleanGroup.entries.forEach { group ->
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = group.hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            CleanOption.entries.filter { it.group == group }.forEach { option ->
                val targets = cleanTargets(option, files, categories)
                CleanOptionRow(
                    option = option,
                    selected = option == selected,
                    count = targets.size,
                    sizeText = targets.sumOf { it.sizeBytes }.fileSizeToString(),
                    onClick = { onSelected(option) },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f).height(44.dp),
            ) {
                Text("取消")
            }
            Button(
                onClick = { onClean(selected) },
                enabled = ready && selectedTargets.isNotEmpty(),
                modifier = Modifier.weight(1.6f).height(44.dp),
            ) {
                Text(if (selectedTargets.isEmpty()) "清理所选" else "清理所选 · $selectedSize")
            }
        }
    }
}

@Composable
private fun CleanOptionRow(
    option: CleanOption,
    selected: Boolean,
    count: Int,
    sizeText: String,
    onClick: () -> Unit,
) {
    val accent = if (option.risky) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val borderColor = when {
        selected -> accent
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val container = when {
        selected && option.risky -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
        selected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else -> Color.Transparent
    }
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        shape = RoundedCornerShape(14.dp),
        color = container,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .border(2.dp, if (selected) accent else MaterialTheme.colorScheme.outline, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = option.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (!option.subtitle.isNullOrBlank()) {
                    Text(
                        text = option.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = sizeText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (option.risky) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (count > 0) {
                    Text(
                        text = "${count} 个",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun categoryBadgeColors(category: FileCategory?): Pair<Color, Color> = when (category) {
    FileCategory.LOCKED -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    FileCategory.CHAT -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    FileCategory.PHONE_SHOT -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
    FileCategory.ORPHAN, null -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun categoryBadgeText(category: FileCategory?, lockedLabel: String?): String = when (category) {
    FileCategory.LOCKED -> "🔒 ${lockedLabel ?: "头像/背景"}"
    FileCategory.CHAT -> "聊天"
    FileCategory.PHONE_SHOT -> "手机截图"
    FileCategory.ORPHAN -> "未引用"
    null -> "检查中"
}

@Composable
private fun categoryLineText(category: FileCategory?, lockedLabel: String?): String = when (category) {
    FileCategory.LOCKED -> "使用中 · ${lockedLabel ?: "头像/背景"}"
    FileCategory.CHAT -> "聊天引用"
    FileCategory.PHONE_SHOT -> "手机操作"
    FileCategory.ORPHAN -> "未引用 · 可安全清理"
    null -> "检查中…"
}

@Composable
private fun FileItem(
    file: ManagedFileEntity,
    fileOnDisk: File,
    category: FileCategory?,
    lockedLabel: String?,
    onDelete: () -> Unit,
    onLockedClick: () -> Unit,
) {
    val (badgeBg, badgeFg) = categoryBadgeColors(category)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CustomColors.listItemColors.containerColor),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column {
            Box(
                modifier = Modifier.fillMaxWidth()
            ) {
                if (file.mimeType.startsWith("image/")) {
                    AsyncImage(
                        model = fileOnDisk,
                        contentDescription = file.displayName,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = HugeIcons.Image02,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = badgeBg.copy(alpha = 0.94f),
                ) {
                    Text(
                        text = categoryBadgeText(category, lockedLabel),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                    )
                }

                when (category) {
                    FileCategory.LOCKED -> {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(badgeBg.copy(alpha = 0.94f))
                                .clickable(onClick = onLockedClick),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("🔒", fontSize = 13.sp)
                        }
                    }

                    FileCategory.CHAT, FileCategory.PHONE_SHOT, FileCategory.ORPHAN -> {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.align(Alignment.TopEnd)
                        ) {
                            Icon(
                                HugeIcons.Delete01,
                                contentDescription = stringResource(R.string.setting_files_page_delete_content_description)
                            )
                        }
                    }

                    null -> {}
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 11.dp, vertical = 9.dp)
            ) {
                Text(
                    text = file.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = categoryLineText(category, lockedLabel),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = file.sizeBytes.fileSizeToString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
