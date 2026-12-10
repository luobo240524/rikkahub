package me.rerere.rikkahub.ui.pages.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.androidx.compose.koinViewModel
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.ArrowLeft01
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.Calendar03
import me.rerere.hugeicons.stroke.CalendarAdd01
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.ai.tools.local.anniversaryStatusLabel
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.ui.components.social.socialAuthorName
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.components.ui.RikkaConfirmDialog
import me.rerere.rikkahub.ui.pages.discover.DiscoverTheme
import me.rerere.rikkahub.ui.pages.discover.DiscoverThemeMenuButton
import me.rerere.rikkahub.ui.pages.discover.SocialScrollHeader
import me.rerere.rikkahub.ui.pages.discover.discoverForegroundOverlay
import me.rerere.rikkahub.ui.pages.discover.discoverPageBackground
import me.rerere.rikkahub.ui.pages.discover.rememberDiscoverTheme
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale

private val TIME_FORMAT = SimpleDateFormat("HH:mm", Locale.US)

/** 经典糖果便签色(与心里话页一致;主题带 noteColors 时用主题纸色) */
private val DefaultStickyColors = listOf(
    Color(0xFFFFF6C9), Color(0xFFFFE3EC), Color(0xFFE2F6E4), Color(0xFFE1EFFB), Color(0xFFF1E6FF),
)

/** 便签交替微倾角(与心里话页一致) */
private val StickyAngles = listOf(-1.4f, 1.2f, 0.8f, -1f, 1.5f, 0.6f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelinePage(
    vm: TimelineVM = koinViewModel(),
) {
    val navController = LocalNavController.current
    val days by vm.days.collectAsStateWithLifecycle()
    val selectedDate by vm.selectedDate.collectAsStateWithLifecycle()
    val selectedType by vm.typeFilter.collectAsStateWithLifecycle()
    val allAssistants by vm.allAssistants.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<Long?>(null) } // 长按删除先弹确认(r278验收防误删)
    // 主题复用发现页(朋友圈/打卡同一套),便签式卡片底色/圆角/文字色全部取自 theme
    val theme = rememberDiscoverTheme()
    val settings = LocalSettings.current
    val assistant = settings.getCurrentAssistant()

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .discoverPageBackground(theme),
        containerColor = Color.Transparent,
        floatingActionButton = {
            FloatingActionButton(onClick = { showAdd = true }) {
                Icon(HugeIcons.Add01, contentDescription = "手动记录")
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().discoverForegroundOverlay(theme)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = innerPadding,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 顶栏头随内容滚走(r278验收):标题/纪念日入口/主题键滑下去就消失,首页聊天页不受影响
                item(key = "header") {
                    SocialScrollHeader(
                        title = "时间轴",
                        theme = theme,
                        navigationIcon = {
                            IconButton(onClick = { navController.popBackStack() }) {
                                Icon(HugeIcons.ArrowLeft01, contentDescription = "返回")
                            }
                        },
                        actions = {
                            IconButton(onClick = { navController.navigate(Screen.Anniversary) }) {
                                Icon(HugeIcons.CalendarAdd01, contentDescription = "纪念日管理")
                            }
                            DiscoverThemeMenuButton()
                        },
                    )
                }
                // 日期筛选条:吸顶常驻,列表滑多远都能换日期
                stickyHeader(key = "date_filter") {
                    TimelineDateFilterBar(
                        theme = theme,
                        selectedDate = selectedDate,
                        selectedType = selectedType,
                        allAssistants = allAssistants,
                        totalCount = days.sumOf { it.items.size },
                        onPickDate = { showDatePicker = true },
                        onClearDate = { vm.selectDate(null) },
                        onSelectType = { vm.selectType(it) },
                        onToggleAllAssistants = { vm.toggleAllAssistants() },
                    )
                }
                if (days.isEmpty()) {
                    item(key = "empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 72.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = when {
                                    selectedDate != null ->
                                        "这一天还没有记录\n点上方「全部」回到完整时间流"
                                    selectedType != TimelineTypeFilter.ALL ->
                                        "这个分类下还没有记录\n点「全部」查看完整时间流"
                                    else ->
                                        "还没有记录\n对话里被提到的重要日子会自动出现在这里"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (selectedDate == null) {
                                Spacer(Modifier.height(16.dp))
                                TimelineLoadMoreButton(theme) { vm.loadEarlier() }
                            }
                        }
                    }
                } else {
                    days.forEach { day ->
                        item(key = "day_${day.date}") {
                            Text(
                                text = day.date,
                                modifier = Modifier
                                    .padding(start = 40.dp, top = 6.dp, end = 16.dp),
                                style = MaterialTheme.typography.titleSmall,
                                color = theme.sub,
                            )
                        }
                        items(day.items, key = { item ->
                            when (item) {
                                is TimelineItem.Event -> "e${item.event.id}"
                                is TimelineItem.Dynamic -> "d${item.kind}_${item.sourceId}"
                                is TimelineItem.Anniversary -> "a${item.entity.id}"
                            }
                        }) { item ->
                            // 「全部助手」时按动态归属助手取名/头像,当前助手的条目不受影响
                            val ownerAssistant = if (item is TimelineItem.Dynamic) {
                                item.assistantId?.let { id ->
                                    settings.assistants.firstOrNull { it.id.toString() == id }
                                } ?: assistant
                            } else {
                                assistant
                            }
                            TimelineItemRow(
                                item = item,
                                theme = theme,
                                assistant = ownerAssistant,
                                onDelete = { deleteTarget = it },
                                onOpen = { dynamic ->
                                    val target: Screen? = when (dynamic.kind) {
                                        "moment" -> Screen.Moments
                                        "checkin" -> Screen.MoodCheckin
                                        "secret" -> Screen.Secrets
                                        "thought" -> Screen.YourWorld(
                                            page = "thoughts",
                                            assistantId = dynamic.assistantId,
                                        )
                                        "light_on", "light_off" -> Screen.YourWorld(
                                            page = "lights",
                                            assistantId = dynamic.assistantId,
                                        )
                                        "letter" -> Screen.YourWorld(
                                            page = "envelope",
                                            assistantId = dynamic.assistantId,
                                        )
                                        else -> null
                                    }
                                    target?.let { navController.navigate(it) }
                                },
                            )
                        }
                    }
                    if (selectedDate == null) {
                        item(key = "load_more") {
                            TimelineLoadMoreButton(theme) { vm.loadEarlier() }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = remember(selectedDate) {
            selectedDate?.let {
                runCatching { LocalDate.parse(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
            } ?: System.currentTimeMillis()
        }
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        vm.selectDate(date.toString())
                    }
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = pickerState, showModeToggle = false)
        }
    }

    if (showAdd) {
        TimelineAddDialog(
            onConfirm = { title, content, date, time ->
                vm.addManual(title, content, date, time)
                showAdd = false
            },
            onDismiss = { showAdd = false },
        )
    }

    // 删除统一加确认防误删(r278验收):长按先弹确认再删
    deleteTarget?.let { id ->
        RikkaConfirmDialog(
            show = true,
            title = "删除记录",
            confirmText = "删除",
            dismissText = "取消",
            onConfirm = {
                vm.delete(id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
            text = { Text("删除后不可恢复") },
        )
    }
}

/** 日期+类型筛选条:吸顶常驻;类型 chips 可横滑,末尾「全部助手」聚合各助手世界动态 */
@Composable
private fun TimelineDateFilterBar(
    theme: DiscoverTheme,
    selectedDate: String?,
    selectedType: TimelineTypeFilter,
    allAssistants: Boolean,
    totalCount: Int,
    onPickDate: () -> Unit,
    onClearDate: () -> Unit,
    onSelectType: (TimelineTypeFilter) -> Unit,
    onToggleAllAssistants: () -> Unit,
) {
    Surface(color = theme.scaffoldBg.copy(alpha = 0.97f)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selectedDate == null,
                    onClick = onClearDate,
                    label = { Text("全部日期") },
                )
                FilterChip(
                    selected = selectedDate != null,
                    onClick = onPickDate,
                    label = { Text(selectedDate?.let(::dateChipLabel) ?: "选择日期") },
                    leadingIcon = {
                        Icon(
                            HugeIcons.Calendar03,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    trailingIcon = if (selectedDate != null) {
                        {
                            Icon(
                                HugeIcons.Cancel01,
                                contentDescription = "清除日期",
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable(onClick = onClearDate),
                            )
                        }
                    } else null,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (selectedDate == null) "共 $totalCount 条" else "这一天 $totalCount 条",
                    style = MaterialTheme.typography.labelSmall,
                    color = theme.sub,
                )
            }
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                contentPadding = PaddingValues(top = 4.dp, end = 8.dp),
            ) {
                items(TimelineTypeFilter.entries) { filter ->
                    FilterChip(
                        selected = selectedType == filter,
                        onClick = { onSelectType(filter) },
                        label = { Text(filter.label) },
                    )
                }
                item {
                    FilterChip(
                        selected = allAssistants,
                        onClick = onToggleAllAssistants,
                        label = { Text("全部助手") },
                    )
                }
            }
        }
    }
}

/** 按天分页「加载更早」:虚线胶囊,与预览稿一致 */
@Composable
private fun TimelineLoadMoreButton(theme: DiscoverTheme, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 44.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .drawBehind {
                drawRoundRect(
                    color = theme.sub.copy(alpha = 0.55f),
                    style = Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(6.dp.toPx(), 4.dp.toPx()),
                        ),
                    ),
                    cornerRadius = CornerRadius(size.height / 2, size.height / 2),
                )
            }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "加载更早的记录",
            style = MaterialTheme.typography.labelMedium,
            color = theme.name,
        )
    }
}

/** 日期胶囊文案:本年只写月日,跨年带年份 */
private fun dateChipLabel(date: String): String = runCatching {
    val d = LocalDate.parse(date)
    if (d.year == LocalDate.now().year) "${d.monthValue}月${d.dayOfMonth}日"
    else "${d.year}年${d.monthValue}月${d.dayOfMonth}日"
}.getOrDefault(date)

@Composable
private fun TimelineItemRow(
    item: TimelineItem,
    theme: DiscoverTheme,
    assistant: Assistant,
    onDelete: (Long) -> Unit,
    onOpen: (TimelineItem.Dynamic) -> Unit,
) {
    val spineColor = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .drawBehind {
                // 主轴线:贯穿所有节点的竖线(drawBehind 在 padding 之后,坐标为内容区,节点列 22dp 宽的中心 = 11dp)
                val x = 11.dp.toPx()
                drawLine(
                    color = spineColor,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                    alpha = 0.35f,
                )
            },
        verticalAlignment = Alignment.Top,
    ) {
        // 节点列:圆点 + 上下延伸的轴线
        Box(
            modifier = Modifier
                .width(22.dp)
                .align(Alignment.CenterVertically),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(nodeBrush(item)),
            )
        }
        Spacer(Modifier.width(10.dp))
        when (item) {
            is TimelineItem.Event -> EventCard(item.event, theme, assistant, onDelete)
            is TimelineItem.Dynamic -> DynamicCard(item, theme, assistant, onOpen)
            is TimelineItem.Anniversary -> AnniversaryCard(item.entity, theme)
        }
    }
}

private fun nodeBrush(item: TimelineItem): Brush = when {
    item is TimelineItem.Event && item.event.type == "reminder" ->
        Brush.linearGradient(listOf(Color(0xFFF2B85C), Color(0xFFE09B32)))
    item is TimelineItem.Event && item.event.author == "assistant" ->
        Brush.linearGradient(listOf(Color(0xFF6F9BFF), Color(0xFFC07BFF)))
    item is TimelineItem.Dynamic && item.kind == "secret" ->
        Brush.linearGradient(listOf(Color(0xFFC07BFF), Color(0xFF9B6BFF)))
    item is TimelineItem.Dynamic && item.kind == "thought" ->
        Brush.linearGradient(listOf(Color(0xFF7FC49A), Color(0xFF4E9C76)))
    item is TimelineItem.Dynamic && item.kind == "light_on" ->
        Brush.linearGradient(listOf(Color(0xFFF6C976), Color(0xFFE09B32)))
    item is TimelineItem.Dynamic && item.kind == "light_off" ->
        Brush.linearGradient(listOf(Color(0xFFEBD3A3), Color(0xFFC9A05C)))
    item is TimelineItem.Dynamic && item.kind == "letter" ->
        Brush.linearGradient(listOf(Color(0xFF8FB3FF), Color(0xFF6D7FE0)))
    item is TimelineItem.Anniversary ->
        Brush.linearGradient(listOf(Color(0xFFE88BB0), Color(0xFFB06BD9)))
    else -> Brush.linearGradient(
        listOf(
            MaterialThemeTokenFallback,
            MaterialThemeTokenFallback,
        )
    )
}

// 手动/动态节点用中性色;不直接取 MaterialTheme(此处为非 composable 上下文)
private val MaterialThemeTokenFallback = Color(0xFF8A8A8E)

@Composable
private fun EventCard(
    event: me.rerere.rikkahub.data.db.entity.TimelineEventEntity,
    theme: DiscoverTheme,
    assistant: Assistant,
    onDelete: (Long) -> Unit,
) {
    val now = System.currentTimeMillis()
    val due = event.remindAt != null && event.remindAt <= now
    val bgOverride = if (due) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f) else null
    // 作者署真名:assistant → 当前助手名,替代"TA 记录"代词
    val authorLabel = if (event.author == "user") null else socialAuthorName(event.author, assistant)
    TimelineStickyCard(
        seed = event.id,
        theme = theme,
        bgOverride = bgOverride,
        onLongClick = { onDelete(event.id) },
        header = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = event.eventTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = theme.sub,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        event.type == "reminder" -> "节点提醒"
                        event.type == "call" -> "通话"
                        event.type == "auto" -> "AI 提炼"
                        else -> "手动"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (event.type == "reminder") {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        theme.sub
                    },
                )
                if (authorLabel != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "$authorLabel 记录",
                        style = MaterialTheme.typography.labelSmall,
                        color = theme.name,
                    )
                }
            }
        },
        body = {
            Spacer(Modifier.height(4.dp))
            Text(
                text = event.title,
                style = MaterialTheme.typography.bodyMedium,
                color = theme.text,
            )
            if (event.content.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = event.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = theme.sub,
                )
            }
        },
    )
}

@Composable
private fun DynamicCard(
    item: TimelineItem.Dynamic,
    theme: DiscoverTheme,
    assistant: Assistant,
    onOpen: (TimelineItem.Dynamic) -> Unit,
) {
    val authorLabel = socialAuthorName(item.author, assistant)
    // 有来源页的动态才可点(手动记录/纪念日不跳)
    val clickable = item.kind in setOf(
        "moment", "checkin", "secret", "thought", "light_on", "light_off", "letter",
    )
    TimelineStickyCard(
        seed = item.sourceId,
        theme = theme,
        onClick = if (clickable) {
            { onOpen(item) }
        } else null,
        header = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = TIME_FORMAT.format(Date(item.sortMillis)),
                    style = MaterialTheme.typography.labelSmall,
                    color = theme.sub,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when (item.kind) {
                        "moment" -> "朋友圈"
                        "checkin" -> "打卡"
                        "thought" -> "碎碎念"
                        "light_on" -> "留灯"
                        "light_off" -> "熄灯"
                        "letter" -> "写信"
                        else -> "心里话"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = theme.sub,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = authorLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = theme.name,
                )
            }
        },
        body = {
            Spacer(Modifier.height(4.dp))
            val bodyColor = if (item.masked) theme.sub.copy(alpha = 0.7f) else theme.text
            if (item.tag != null) {
                Row(verticalAlignment = Alignment.Top) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    ) {
                        Text(
                            text = item.tag,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = item.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = bodyColor,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Text(
                    text = item.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = bodyColor,
                )
            }
        },
    )
}

/** 纪念日卡:主题色底+🎂+倒计时,落在当年发生日的分组里(页面层聚合,管理页增删改) */
@Composable
private fun AnniversaryCard(
    entity: me.rerere.rikkahub.data.db.entity.AnniversaryEntity,
    theme: DiscoverTheme,
) {
    val countLabel = anniversaryStatusLabel(entity)
    TimelineStickyCard(
        seed = entity.id,
        theme = theme,
        bgOverride = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        header = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "🎂 ${entity.month}月${entity.day}日",
                    style = MaterialTheme.typography.labelSmall,
                    color = theme.sub,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "纪念日",
                    style = MaterialTheme.typography.labelSmall,
                    color = theme.name,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (entity.repeatYearly) "每年" else "单次",
                    style = MaterialTheme.typography.labelSmall,
                    color = theme.sub,
                )
            }
        },
        body = {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${entity.name} · $countLabel",
                style = MaterialTheme.typography.bodyMedium,
                color = theme.text,
            )
            if (entity.note.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = entity.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = theme.sub,
                )
            }
        },
    )
}

/**
 * 心里话同款便签底件:纸色随主题轮换(noteColors)+微倾+投影,
 * 上缘贴和纸胶带(时间轴签名装饰);杂志编辑等扁平主题(cardFlat)不倾不投影,底部分隔线。
 */
@Composable
private fun TimelineStickyCard(
    seed: Long,
    theme: DiscoverTheme,
    bgOverride: Color? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    header: @Composable () -> Unit,
    body: @Composable () -> Unit,
) {
    val colors = theme.noteColors ?: DefaultStickyColors
    val paper = colors[((seed % colors.size) + colors.size).toInt() % colors.size]
    val rot = StickyAngles[((seed % StickyAngles.size) + StickyAngles.size).toInt() % StickyAngles.size]
    val flat = theme.cardFlat
    val bg = bgOverride ?: if (flat) Color.Transparent else paper
    Box(modifier = Modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomEnd = 10.dp, bottomStart = 4.dp),
            color = bg,
            shadowElevation = if (flat) 0.dp else 3.dp,
            modifier = Modifier
                .fillMaxWidth()
                .rotate(if (flat) 0f else rot)
                .then(
                    if (onClick != null || onLongClick != null) {
                        Modifier.combinedClickable(
                            onClick = { onClick?.invoke() },
                            onLongClick = onLongClick,
                        )
                    } else {
                        Modifier
                    }
                ),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                header()
                body()
                if (flat && theme.divider != null) {
                    Spacer(Modifier.height(2.dp))
                    HorizontalDivider(color = theme.divider, thickness = 0.8.dp)
                }
            }
        }
        if (onClick != null) {
            // 可跳来源的卡片右上角给个轻箭头(与预览稿一致)
            Icon(
                HugeIcons.ArrowRight01,
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 10.dp)
                    .size(13.dp),
                tint = theme.sub.copy(alpha = 0.55f),
            )
        }
        if (!flat) {
            // 和纸胶带:便签贴在时间轴上的视觉(倾斜方向与便签相反,像按住一角)
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-6).dp)
                    .width(56.dp)
                    .height(14.dp)
                    .background(Color(0x8CF6C177))
                    .rotate(if (rot >= 0f) -2.5f else 2.5f),
            )
        }
    }
}

@Composable
private fun TimelineAddDialog(
    onConfirm: (title: String, content: String, date: String, time: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val today = TimelineVM.dayKeyOf(System.currentTimeMillis())
    val nowTime = TIME_FORMAT.format(Date())
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(today) }
    var time by remember { mutableStateOf(nowTime) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("手动记录") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("记点什么") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("详情(可选)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = date,
                        onValueChange = { date = it },
                        label = { Text("日期") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = time,
                        onValueChange = { time = it },
                        label = { Text("时间") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(title, content, date, time) },
                enabled = title.isNotBlank(),
            ) { Text("记录") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
