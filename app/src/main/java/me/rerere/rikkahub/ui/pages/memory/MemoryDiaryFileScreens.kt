package me.rerere.rikkahub.ui.pages.memory

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.PencilEdit01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.MemoryFile
import me.rerere.rikkahub.data.model.memoryTitleOf
import me.rerere.rikkahub.ui.components.ui.RikkaConfirmDialog

// ================= 文件阅读（纸页 + 左右翻篇） =================

@Composable
fun MemoryDiaryReaderHost(
    files: List<MemoryFile>,
    initialPath: String,
    activeTabKey: String?,
    showIndexTabs: Boolean,
    onIndexTab: (String) -> Unit,
    onBack: () -> Unit,
    onEdit: (MemoryFile) -> Unit,
    onDeleteConfirmed: (MemoryFile) -> Unit,
    modifier: Modifier = Modifier,
    onCurrentFileChanged: (MemoryFile) -> Unit = {},
) {
    if (files.isEmpty()) {
        MemoryDiaryMessageScreen(
            message = "此记忆已不存在",
            onBack = onBack,
            modifier = modifier,
        )
        return
    }
    val initialIndex = files.indexOfFirst { it.path == initialPath }.let { if (it >= 0) it else 0 }
    val pagerState = rememberPagerState(initialPage = initialIndex) { files.size }
    var currentPath by rememberSaveable(initialPath) { mutableStateOf(initialPath) }
    val currentFile = files.find { it.path == currentPath }
        ?: files.getOrNull(pagerState.currentPage)
        ?: files.first()
    var pendingDelete by remember { mutableStateOf<MemoryFile?>(null) }
    val backDesc = stringResource(R.string.back)
    val editDesc = stringResource(R.string.edit)
    val deleteDesc = stringResource(R.string.delete)

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
            files.getOrNull(page)?.let { file ->
                if (file.path != currentPath) {
                    currentPath = file.path
                    onCurrentFileChanged(file)
                }
            }
        }
    }
    LaunchedEffect(files, currentPath) {
        val index = files.indexOfFirst { it.path == currentPath }
        if (index >= 0 && pagerState.currentPage != index) {
            pagerState.scrollToPage(index)
        }
    }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            MemoryDiaryTopBar(
                onBack = onBack,
                backDescription = backDesc,
                rightActions = {
                    MemoryCircleButton(
                        icon = HugeIcons.PencilEdit01,
                        contentDescription = editDesc,
                        onClick = { onEdit(currentFile) },
                        solid = true,
                    )
                    MemoryCircleButton(
                        icon = HugeIcons.Delete01,
                        contentDescription = deleteDesc,
                        onClick = { pendingDelete = currentFile },
                        solid = true,
                    )
                },
            )
            Box(Modifier.fillMaxWidth().weight(1f)) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val file = files.getOrNull(page)
                    if (file != null) {
                        MemoryDiaryFilePaper(
                            file = file,
                            contentEndPadding = if (showIndexTabs) 46.dp else 22.dp,
                        )
                    }
                }
                if (showIndexTabs) {
                    MemoryIndexTabs(
                        activeKey = activeTabKey,
                        onSelect = onIndexTab,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 110.dp),
                    )
                }
            }
            MemoryDiaryFileFooter(
                index = pagerState.currentPage + 1,
                path = currentFile.path,
            )
        }
        RikkaConfirmDialog(
            show = pendingDelete != null,
            title = stringResource(R.string.confirm_delete),
            confirmText = stringResource(R.string.confirm),
            dismissText = stringResource(R.string.cancel),
            onConfirm = {
                pendingDelete?.let(onDeleteConfirmed)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
            text = { Text(pendingDelete?.path.orEmpty()) },
        )
    }
}

@Composable
fun MemoryDiaryMessageScreen(
    message: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        MemoryDiaryTopBar(
            onBack = onBack,
            backDescription = stringResource(R.string.back),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = message,
                fontFamily = MemoryWenKai,
                fontSize = 18.sp,
                color = memoryPalette.ink2,
            )
        }
    }
}

@Composable
private fun MemoryDiaryFileFooter(index: Int, path: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 22.dp, end = 22.dp, bottom = 10.dp, top = 4.dp)
            .height(18.dp)
    ) {
        Text(
            text = "← 上一篇 · 下一篇 →",
            modifier = Modifier.align(Alignment.CenterStart),
            fontFamily = MemoryFangSong,
            fontSize = 10.5.sp,
            color = memoryPalette.ink3,
            letterSpacing = 0.7.sp,
        )
        Text(
            text = "— $index —",
            modifier = Modifier.align(Alignment.Center),
            fontFamily = MemoryFangSong,
            fontSize = 10.5.sp,
            color = memoryPalette.ink3,
            letterSpacing = 1.5.sp,
        )
        Text(
            text = path,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(140.dp),
            fontFamily = MemoryMono,
            fontSize = 8.5.sp,
            color = memoryPalette.ink4,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun MemoryDiaryFilePaper(
    file: MemoryFile,
    contentEndPadding: Dp,
) {
    val palette = LocalMemoryDiaryPalette.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val viewportPx = constraints.maxHeight
        var headerHeightPx by remember(file.path) { mutableStateOf(0) }
        var contentHeightPx by remember(file.path) { mutableStateOf(0) }
        val fillerDp = with(density) {
            (viewportPx - headerHeightPx - contentHeightPx).coerceAtLeast(0).toDp()
        }
        val linePx = with(density) { MemoryLineHeight.toPx() }
        val scrollState = rememberScrollState()
        LaunchedEffect(file.path) { scrollState.scrollTo(0) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(start = 22.dp, end = contentEndPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { headerHeightPx = it.height }
                    .padding(top = 2.dp)
            ) {
                Text(
                    text = memoryFileScriptDate(file.updatedAt),
                    modifier = Modifier.fillMaxWidth(),
                    fontFamily = MemoryScript,
                    fontSize = 25.sp,
                    lineHeight = 34.sp,
                    color = palette.scriptColor,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = memoryFileSubDate(file.updatedAt),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 1.dp),
                    fontFamily = FontFamily.Default,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = memoryPalette.ink3,
                    letterSpacing = 1.7.sp,
                    textAlign = TextAlign.Center,
                )
                MemoryOrnamentLine(
                    modifier = Modifier.padding(top = 5.dp, bottom = 8.dp)
                )
            }
            // 竖线用容器 drawBehind 画：超长正文若用 matchParentSize 子节点，Box 会把实测高度
            // 当成固定约束传给子节点，超过 Compose 262143px 上限时直接抛异常闪退。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        drawLine(
                            color = palette.marginLine,
                            start = Offset(40.dp.toPx(), 0f),
                            end = Offset(40.dp.toPx(), size.height),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { contentHeightPx = it.height }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 52.dp, end = 4.dp)
                    ) {
                        Text(
                            text = file.title,
                            fontFamily = MemoryWenKai,
                            fontSize = 31.sp,
                            lineHeight = 40.sp,
                            letterSpacing = 2.sp,
                            color = memoryPalette.ink,
                        )
                        if (file.description.isNotEmpty()) {
                            MemorySummarySlip(
                                label = "摘 要",
                                text = file.description,
                            )
                        }
                        if (file.aliases.isNotEmpty()) {
                            MemoryAliasTags(aliases = file.aliases)
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    MemoryDiaryBody(content = file.displayBody)
                }
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(fillerDp)
                        .drawBehind {
                            drawMemoryRuleLines(linePx, palette.rule)
                        }
                )
            }
        }
    }
}

@Composable
private fun MemorySummarySlip(label: String, text: String) {
    val palette = LocalMemoryDiaryPalette.current
    Box(Modifier.fillMaxWidth().padding(top = 18.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { rotationZ = -0.25f }
                .shadow(2.dp, RoundedCornerShape(2.dp), clip = false)
                .clip(RoundedCornerShape(2.dp))
                .background(memoryPalette.paperHi.copy(alpha = 0.88f))
                .drawBehind {
                    drawRect(
                        color = palette.ribbon.copy(alpha = 0.55f),
                        topLeft = Offset(1.dp.toPx(), 0f),
                        size = Size(2.dp.toPx(), size.height),
                    )
                }
                .border(1.dp, palette.summaryBorder, RoundedCornerShape(2.dp))
                .padding(start = 15.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)
        ) {
            Column {
                Text(
                    text = label,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                    color = palette.summaryLabel,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = text,
                    fontFamily = MemoryWenKai,
                    fontSize = 14.5.sp,
                    lineHeight = 24.sp,
                    color = memoryPalette.ink2,
                )
            }
        }
    }
}

@Composable
private fun MemoryAliasTags(aliases: List<String>) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "别 名",
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
            color = memoryPalette.ink4,
        )
        aliases.forEach { alias ->
            Box(
                modifier = Modifier
                    .memoryDashedBorder(color = memoryPalette.aliasBorder, radius = 2.dp)
                    .background(memoryPalette.paperHi.copy(alpha = 0.5f), RoundedCornerShape(2.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = alias,
                    fontFamily = MemoryWenKai,
                    fontSize = 11.5.sp,
                    color = memoryPalette.ink2,
                    letterSpacing = 0.5.sp,
                )
            }
        }
    }
}

// ================= 正文：轻量 Markdown 行渲染（严格对齐 32sp 横线） =================

private enum class MemoryBodyKind { Blank, Regular, Heading1, Heading2, Heading3, Bullet, Quote, Code }

private data class MemoryBodyLine(
    val text: String,
    val kind: MemoryBodyKind,
)

private val memoryHeadingRegex = Regex("^(#{1,6})\\s+(.*)$")
private val memoryBulletRegex = Regex("^(\\s*)[-*+]\\s+(.*)$")
private val memoryQuoteRegex = Regex("^>\\s?(.*)$")
private val memoryRuleRegex = Regex("^\\s*([-*_])\\s*(?:\\1\\s*){2,}$")

private fun parseMemoryBodyLines(content: String): List<MemoryBodyLine> {
    val out = mutableListOf<MemoryBodyLine>()
    val rawLines = content.replace("\r\n", "\n").replace('\r', '\n').lines()
    var inCode = false
    for (line in rawLines) {
        val trimmed = line.trim()
        if (trimmed.startsWith("```")) {
            inCode = !inCode
            continue
        }
        if (inCode) {
            out += MemoryBodyLine(line.trimEnd(), MemoryBodyKind.Code)
            continue
        }
        if (trimmed.isEmpty()) {
            out += MemoryBodyLine("", MemoryBodyKind.Blank)
            continue
        }
        val heading = memoryHeadingRegex.find(trimmed)
        if (heading != null) {
            val level = heading.groupValues[1].length
            val kind = when {
                level <= 1 -> MemoryBodyKind.Heading1
                level == 2 -> MemoryBodyKind.Heading2
                else -> MemoryBodyKind.Heading3
            }
            out += MemoryBodyLine(heading.groupValues[2], kind)
            continue
        }
        if (memoryRuleRegex.matches(line)) {
            out += MemoryBodyLine("", MemoryBodyKind.Blank)
            continue
        }
        val bullet = memoryBulletRegex.find(line)
        if (bullet != null) {
            out += MemoryBodyLine(bullet.groupValues[2], MemoryBodyKind.Bullet)
            continue
        }
        val quote = memoryQuoteRegex.find(line)
        if (quote != null) {
            out += MemoryBodyLine(quote.groupValues[1], MemoryBodyKind.Quote)
            continue
        }
        out += MemoryBodyLine(line.trimEnd(), MemoryBodyKind.Regular)
    }
    return out
}

private fun parseMemoryInline(text: String, palette: MemoryDiaryPalette): AnnotatedString {
    val pattern = Regex("(\\*\\*[^*]+\\*\\*|`[^`]+`|\\*[^*\\n]+\\*|\\[[^\\]]+\\]\\([^)]+\\))")
    return buildAnnotatedString {
        var last = 0
        pattern.findAll(text).forEach { match ->
            if (match.range.first > last) {
                append(text.substring(last, match.range.first))
            }
            val token = match.value
            when {
                token.startsWith("**") -> withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = palette.ink)) {
                    append(token.removeSurrounding("**"))
                }
                token.startsWith("`") -> withStyle(
                    SpanStyle(fontFamily = MemoryMono, fontSize = 13.sp, color = palette.accent)
                ) {
                    append(token.removeSurrounding("`"))
                }
                token.startsWith("[") -> {
                    val label = token.substringAfter("[").substringBefore("]")
                    withStyle(SpanStyle(color = palette.accent, textDecoration = TextDecoration.Underline)) {
                        append(label)
                    }
                }
                else -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(token.removeSurrounding("*"))
                }
            }
            last = match.range.last + 1
        }
        if (last < text.length) {
            append(text.substring(last))
        }
    }
}

@Composable
private fun MemoryDiaryBody(content: String) {
    val palette = LocalMemoryDiaryPalette.current
    val lines = remember(content) { parseMemoryBodyLines(content) }
    val density = LocalDensity.current
    val linePx = with(density) { MemoryLineHeight.toPx() }
    val lineDp = with(density) { MemoryLineHeight.toDp() }
    Column(Modifier.fillMaxWidth()) {
        lines.forEachIndexed { index, line ->
            // 相邻条目（列表项 / 标题）之间空一行格线：避免记忆条目挤在一起，同时保持 32sp 行网格对齐
            val prevKind = lines.getOrNull(index - 1)?.kind
            if (prevKind != null && prevKind != MemoryBodyKind.Blank &&
                (line.kind == MemoryBodyKind.Bullet ||
                    line.kind == MemoryBodyKind.Heading1 ||
                    line.kind == MemoryBodyKind.Heading2 ||
                    line.kind == MemoryBodyKind.Heading3)
            ) {
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(lineDp)
                        .drawBehind { drawMemoryRuleLines(linePx, palette.rule) }
                )
            }
            when (line.kind) {
                MemoryBodyKind.Blank -> Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(lineDp)
                        .drawBehind { drawMemoryRuleLines(linePx, palette.rule) }
                )

                MemoryBodyKind.Code -> MemoryDiaryBodyRow(
                    text = parseMemoryInline(line.text, palette),
                    style = TextStyle(
                        fontFamily = MemoryMono,
                        fontSize = 13.sp,
                        lineHeight = MemoryLineHeight,
                        color = memoryPalette.ink2,
                    ),
                    linePx = linePx,
                )

                MemoryBodyKind.Bullet -> MemoryDiaryBodyRow(
                    text = parseMemoryInline(line.text, palette),
                    style = TextStyle(
                        fontFamily = MemoryWenKai,
                        fontSize = 15.5.sp,
                        lineHeight = MemoryLineHeight,
                        color = memoryPalette.ink,
                        letterSpacing = 0.25.sp,
                    ),
                    linePx = linePx,
                    marker = "•",
                )

                MemoryBodyKind.Quote -> {
                    val text = buildAnnotatedString {
                        withStyle(SpanStyle(color = palette.ink3)) { append("│ ") }
                        append(parseMemoryInline(line.text, palette))
                    }
                    MemoryDiaryBodyRow(
                        text = text,
                        style = TextStyle(
                            fontFamily = MemoryWenKai,
                            fontSize = 15.sp,
                            lineHeight = MemoryLineHeight,
                            color = memoryPalette.ink2,
                        ),
                        linePx = linePx,
                    )
                }

                MemoryBodyKind.Heading1,
                MemoryBodyKind.Heading2,
                MemoryBodyKind.Heading3 -> {
                    val fontSize = when (line.kind) {
                        MemoryBodyKind.Heading1 -> 20.sp
                        MemoryBodyKind.Heading2 -> 18.sp
                        else -> 16.sp
                    }
                    MemoryDiaryBodyRow(
                        text = parseMemoryInline(line.text, palette),
                        style = TextStyle(
                            fontFamily = MemoryWenKai,
                            fontSize = fontSize,
                            lineHeight = MemoryLineHeight,
                            fontWeight = FontWeight.SemiBold,
                            color = memoryPalette.ink,
                        ),
                        linePx = linePx,
                    )
                }

                MemoryBodyKind.Regular -> MemoryDiaryBodyRow(
                    text = parseMemoryInline(line.text, palette),
                    style = TextStyle(
                        fontFamily = MemoryWenKai,
                        fontSize = 15.5.sp,
                        lineHeight = MemoryLineHeight,
                        color = memoryPalette.ink,
                        letterSpacing = 0.25.sp,
                    ),
                    linePx = linePx,
                )
            }
        }
    }
}

@Composable
private fun MemoryDiaryBodyRow(
    text: AnnotatedString,
    style: TextStyle,
    linePx: Float,
    marker: String? = null,
) {
    val palette = LocalMemoryDiaryPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind { drawMemoryRuleLines(linePx, palette.rule) }
    ) {
        if (marker != null) {
            // 标记列与正文列分开：换行后的文字对齐到正文起点（悬挂缩进），不再顶到圆点下方
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 52.dp, end = 4.dp),
            ) {
                Box(Modifier.width(14.dp)) {
                    Text(
                        text = marker,
                        style = style.copy(color = palette.gold, fontWeight = FontWeight.Bold),
                    )
                }
                Text(
                    text = text,
                    modifier = Modifier.weight(1f),
                    style = style,
                )
            }
        } else {
            Text(
                text = text,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 52.dp, end = 4.dp),
                style = style,
            )
        }
    }
}

// ================= 文件编辑 =================

@Composable
fun MemoryDiaryFileEditor(
    initialFile: MemoryFile?,
    isNew: Boolean,
    onCancel: () -> Unit,
    onSave: (path: String, content: String, isNew: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var draftPath by rememberSaveable(initialFile?.path, isNew) { mutableStateOf(initialFile?.path.orEmpty()) }
    var draftTitle by rememberSaveable(initialFile?.path, isNew) { mutableStateOf(initialFile?.title.orEmpty()) }
    var draftDescription by rememberSaveable(initialFile?.path, isNew) { mutableStateOf(initialFile?.description.orEmpty()) }
    var draftAliases by rememberSaveable(initialFile?.path, isNew) { mutableStateOf(initialFile?.aliases.orEmpty()) }
    var draftAliasInput by rememberSaveable(initialFile?.path, isNew) { mutableStateOf("") }
    var draftBody by rememberSaveable(initialFile?.path, isNew) { mutableStateOf(initialFile?.editableBody.orEmpty()) }

    val normalizedDraftPath = MemoryFile.normalizePath(draftPath)
    val draftPathValid = normalizedDraftPath != null
    val fallbackBase = remember(normalizedDraftPath) {
        MemoryFile(path = normalizedDraftPath.orEmpty(), content = "", updatedAt = 0)
    }
    val base = initialFile ?: fallbackBase
    val draftContent = remember(base, draftTitle, draftDescription, draftAliases, draftAliasInput, draftBody) {
        base.contentWith(draftTitle, draftDescription, draftAliases.withAlias(draftAliasInput), draftBody)
    }
    val unchangedContent = remember(initialFile) {
        initialFile?.run { contentWith(title, description, aliases, editableBody) }
    }
    val canSave = if (isNew) draftPathValid else draftContent != unchangedContent
    val titlePlaceholder = memoryTitleOf(base.name)
    val saveLabel = stringResource(R.string.assistant_page_save)
    val cancelDesc = stringResource(R.string.cancel)
    val warningText = stringResource(R.string.memory_file_page_edit_warning)

    val addAlias: () -> Unit = {
        val value = draftAliasInput.trim()
        if (value.isNotEmpty() && value !in draftAliases) {
            draftAliases = draftAliases + value
        }
        draftAliasInput = ""
    }

    Column(modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MemoryCircleButton(
                icon = HugeIcons.Cancel01,
                contentDescription = cancelDesc,
                onClick = onCancel,
            )
            Spacer(Modifier.weight(1f))
            val saveShape = RoundedCornerShape(50)
            Box(
                modifier = Modifier
                    .alpha(if (canSave) 1f else 0.45f)
                    .clip(saveShape)
                    .background(Brush.verticalGradient(listOf(memoryPalette.fabStart, memoryPalette.fabEnd)))
                    .clickable(enabled = canSave) {
                        val path = if (isNew) (normalizedDraftPath ?: draftPath) else (initialFile?.path ?: draftPath)
                        onSave(path, draftContent, isNew)
                    }
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text(
                    text = saveLabel,
                    fontFamily = MemoryWenKai,
                    fontSize = 13.5.sp,
                    letterSpacing = 2.sp,
                    color = memoryPalette.fabFg,
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 22.dp, end = 24.dp, bottom = 20.dp)
        ) {
            Text(
                text = if (isNew) "写下新的一页" else "编辑这一页",
                fontFamily = MemoryWenKai,
                fontSize = 23.sp,
                letterSpacing = 2.sp,
                color = memoryPalette.ink,
            )
            Text(
                text = warningText,
                modifier = Modifier.padding(top = 4.dp),
                fontFamily = MemoryFangSong,
                fontSize = 10.5.sp,
                lineHeight = 17.sp,
                color = memoryPalette.ink3,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 44.dp, top = 12.dp)
            ) {
                if (isNew) {
                    MemoryEditorField(label = "路 径") {
                        MemoryUnderlineInput(
                            value = draftPath,
                            onValueChange = { draftPath = it },
                            placeholder = "/topics/food.md",
                            textStyle = TextStyle(
                                fontFamily = MemoryMono,
                                fontSize = 13.sp,
                                lineHeight = 24.sp,
                            ),
                            isError = draftPath.isNotEmpty() && !draftPathValid,
                        )
                    }
                }
                MemoryEditorField(label = "标 题") {
                    MemoryUnderlineInput(
                        value = draftTitle,
                        onValueChange = { draftTitle = it },
                        placeholder = titlePlaceholder,
                        textStyle = TextStyle(
                            fontFamily = MemoryWenKai,
                            fontSize = 26.sp,
                            lineHeight = 36.sp,
                            letterSpacing = 1.5.sp,
                        ),
                    )
                }
                MemoryEditorField(label = "摘 要") {
                    MemorySummaryInput(
                        value = draftDescription,
                        onValueChange = { draftDescription = it },
                    )
                }
                MemoryEditorField(label = "别 名") {
                    MemoryAliasEditor(
                        aliases = draftAliases,
                        onAliasesChange = { draftAliases = it },
                        input = draftAliasInput,
                        onInputChange = { draftAliasInput = it },
                        onAdd = addAlias,
                    )
                }
                MemoryEditorField(label = "详 情") {
                    MemoryBodyInput(
                        value = draftBody,
                        onValueChange = { draftBody = it },
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp)
                    .height(20.dp)
            ) {
                Text(
                    text = "文字会按 Markdown 保存",
                    modifier = Modifier.align(Alignment.CenterStart),
                    fontFamily = MemoryFangSong,
                    fontSize = 10.5.sp,
                    color = memoryPalette.ink3,
                )
                Text(
                    text = "— 4 —",
                    modifier = Modifier.align(Alignment.Center),
                    fontFamily = MemoryFangSong,
                    fontSize = 10.5.sp,
                    color = memoryPalette.ink3,
                )
            }
        }
    }
}

@Composable
private fun MemoryEditorField(
    label: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 11.dp)
    ) {
        Text(
            text = label,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
            color = memoryPalette.ink4,
        )
        Spacer(Modifier.height(2.dp))
        content()
    }
}

@Composable
private fun MemoryUnderlineInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    textStyle: TextStyle,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
) {
    val lineColor = if (isError) memoryPalette.error else memoryPalette.ink3.copy(alpha = 0.5f)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                drawLine(
                    color = lineColor,
                    start = Offset(0f, size.height - 0.5f),
                    end = Offset(size.width, size.height - 0.5f),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()), 0f),
                )
            },
        singleLine = true,
        textStyle = textStyle.copy(color = memoryPalette.ink),
        cursorBrush = SolidColor(memoryPalette.accent),
        decorationBox = { innerTextField ->
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(
                        text = placeholder,
                        style = textStyle.copy(color = memoryPalette.ink4),
                    )
                }
                innerTextField()
            }
        },
    )
}

@Composable
private fun MemorySummaryInput(
    value: String,
    onValueChange: (String) -> Unit,
) {
    val palette = LocalMemoryDiaryPalette.current
    val shape = RoundedCornerShape(2.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(memoryPalette.paperHi.copy(alpha = 0.75f))
            .drawBehind {
                drawRect(
                    color = palette.ribbon.copy(alpha = 0.55f),
                    topLeft = Offset(1.dp.toPx(), 0f),
                    size = Size(2.dp.toPx(), size.height),
                )
            }
            .border(1.dp, palette.summaryBorder, shape),
        textStyle = TextStyle(
            fontFamily = MemoryWenKai,
            fontSize = 13.5.sp,
            lineHeight = 22.sp,
            color = memoryPalette.ink2,
        ),
        cursorBrush = SolidColor(memoryPalette.accent),
        decorationBox = { innerTextField ->
            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                innerTextField()
            }
        },
    )
}

@Composable
private fun MemoryAliasEditor(
    aliases: List<String>,
    onAliasesChange: (List<String>) -> Unit,
    input: String,
    onInputChange: (String) -> Unit,
    onAdd: () -> Unit,
) {
    val palette = LocalMemoryDiaryPalette.current
    val deleteDesc = stringResource(R.string.delete)
    val addDesc = stringResource(R.string.add)
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        aliases.forEach { alias ->
            Row(
                modifier = Modifier
                    .memoryDashedBorder(color = palette.aliasBorder, radius = 2.dp)
                    .background(memoryPalette.paperHi.copy(alpha = 0.5f), RoundedCornerShape(2.dp))
                    .padding(start = 8.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = alias,
                    fontFamily = MemoryWenKai,
                    fontSize = 11.5.sp,
                    color = memoryPalette.ink2,
                )
                Spacer(Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .clickable { onAliasesChange(aliases - alias) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = HugeIcons.Cancel01,
                        contentDescription = deleteDesc,
                        modifier = Modifier.size(11.dp),
                        tint = memoryPalette.ink3,
                    )
                }
            }
        }
        Row(
            modifier = Modifier.width(132.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = input,
                onValueChange = onInputChange,
                modifier = Modifier
                    .weight(1f)
                    .drawBehind {
                        drawLine(
                            color = palette.ink3.copy(alpha = 0.4f),
                            start = Offset(0f, size.height - 0.5f),
                            end = Offset(size.width, size.height - 0.5f),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()), 0f),
                        )
                    },
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = MemoryWenKai,
                    fontSize = 12.sp,
                    color = memoryPalette.ink2,
                ),
                cursorBrush = SolidColor(memoryPalette.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onAdd() }),
                decorationBox = { innerTextField ->
                    Box {
                        if (input.isEmpty()) {
                            Text(
                                text = "添加别名…",
                                fontFamily = MemoryWenKai,
                                fontSize = 12.sp,
                                color = memoryPalette.ink4,
                            )
                        }
                        innerTextField()
                    }
                },
            )
            if (input.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .clickable { onAdd() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = HugeIcons.Add01,
                        contentDescription = addDesc,
                        modifier = Modifier.size(15.dp),
                        tint = memoryPalette.ink3,
                    )
                }
            }
        }
    }
}

@Composable
private fun MemoryBodyInput(
    value: String,
    onValueChange: (String) -> Unit,
) {
    val palette = LocalMemoryDiaryPalette.current
    val density = LocalDensity.current
    val linePx = with(density) { MemoryLineHeight.toPx() }
    val textStyle = TextStyle(
        fontFamily = MemoryWenKai,
        fontSize = 15.sp,
        lineHeight = MemoryLineHeight,
        color = memoryPalette.ink,
        letterSpacing = 0.2.sp,
    )
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 300.dp)
            .drawBehind { drawMemoryRuleLines(linePx, palette.rule) },
        textStyle = textStyle,
        cursorBrush = SolidColor(memoryPalette.accent),
        decorationBox = { innerTextField ->
            Box(Modifier.fillMaxWidth()) {
                if (value.isEmpty()) {
                    Text(
                        text = "在这里写下这一页…",
                        style = textStyle.copy(color = memoryPalette.ink4),
                    )
                }
                innerTextField()
            }
        },
    )
}

// 把输入框里的 alias 加进别名；空的或者已经有了就不加
private fun List<String>.withAlias(input: String): List<String> {
    val alias = input.trim()
    return if (alias.isEmpty() || alias in this) this else this + alias
}
