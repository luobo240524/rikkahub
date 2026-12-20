package me.rerere.rikkahub.ui.pages.memory

import me.rerere.rikkahub.data.model.MemoryFile
import me.rerere.rikkahub.data.model.MemoryFolder
import me.rerere.rikkahub.data.model.memoryTitleOf
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class MemoryDiaryTopicFolder(
    val path: String,
    val title: String,
    val count: Int,
)

data class MemoryDiarySection(
    val key: String,
    val directory: String,
    val title: String,
    val english: String,
    val number: String,
    val description: String,
    val files: List<MemoryFile>,
    val folders: List<MemoryDiaryTopicFolder> = emptyList(),
    val isTopics: Boolean = false,
)

data class MemoryDiaryDayGroup(
    val date: LocalDate,
    val scriptDate: String,
    val tag: String,
    val entries: List<MemoryFile>,
)

private val englishMonthDayFormatter = DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH)
private val englishFullDateFormatter = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)
private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

/** 把记忆文件与文件夹整理成日记本的四个固定分册（你 / 话题 / 事务 / 人物）+ 其他目录分册 */
fun buildMemoryDiarySections(
    memories: List<MemoryFile>,
    folders: List<MemoryFolder>,
    titleYou: String,
    titleTopics: String,
    titleAreas: String,
    titlePeople: String,
): List<MemoryDiarySection> {
    val byDirectory = memories.groupBy { it.directory }
    val folderByPath = folders.associateBy { it.path }
    val derivedTopicFolders = memories.map { it.directory }
        .filter { it.startsWith(MemoryFolder.TOPICS_ROOT + "/") }
    val topicFolders = (folders.map { it.path } + derivedTopicFolders)
        .distinct()
        .map { folderByPath[it] ?: MemoryFolder(path = it) }
        .sortedWith(compareBy({ it.sortOrder }, { it.path }))
        .map { folder ->
            MemoryDiaryTopicFolder(
                path = folder.path,
                title = folder.displayTitle,
                count = byDirectory[folder.path]?.size ?: 0,
            )
        }
    val topicFiles = memories.filter {
        it.directory == MemoryFolder.TOPICS_ROOT || it.directory.startsWith(MemoryFolder.TOPICS_ROOT + "/")
    }

    val sections = mutableListOf(
        MemoryDiarySection(
            key = "you",
            directory = "/",
            title = titleYou,
            english = "PROFILE",
            number = "01",
            description = "关于你 · 档案、偏好与近况",
            files = byDirectory["/"].orEmpty(),
        ),
        MemoryDiarySection(
            key = "topics",
            directory = MemoryFolder.TOPICS_ROOT,
            title = titleTopics,
            english = "TOPICS",
            number = "02",
            description = "聊过的事 · 按时间收进分册",
            files = topicFiles,
            folders = topicFolders,
            isTopics = true,
        ),
        MemoryDiarySection(
            key = "areas",
            directory = "/areas",
            title = titleAreas,
            english = "AREAS",
            number = "03",
            description = "正在进行的计划与待办",
            files = byDirectory["/areas"].orEmpty(),
        ),
        MemoryDiarySection(
            key = "people",
            directory = "/people",
            title = titlePeople,
            english = "PEOPLE",
            number = "04",
            description = "你身边的人 · 朋友、家人与同事",
            files = byDirectory["/people"].orEmpty(),
        ),
    )

    val extraDirectories = byDirectory.keys
        .filter {
            it != "/" && it != MemoryFolder.TOPICS_ROOT && it != "/areas" && it != "/people" &&
                !it.startsWith(MemoryFolder.TOPICS_ROOT + "/")
        }
        .sorted()
    extraDirectories.forEachIndexed { index, directory ->
        sections += MemoryDiarySection(
            key = "extra:$directory",
            directory = directory,
            title = memoryTitleOf(directory.removePrefix("/")),
            english = "",
            number = "%02d".format(5 + index),
            description = "其他目录 · $directory",
            files = byDirectory[directory].orEmpty(),
        )
    }
    return sections
}

/** 当前分册 / 分册文件夹对应的文件列表（未排序，时间线前会按更新时间倒序） */
fun memoryEntriesForSection(section: MemoryDiarySection, selectedFolder: String): List<MemoryFile> {
    if (!section.isTopics) return section.files
    return if (selectedFolder == "all") {
        section.files
    } else {
        section.files.filter { it.directory == selectedFolder }
    }
}

/** 英文花体日期标签：scriptDate = December 20；tag = TODAY · SUNDAY */
fun memoryDayLabel(date: LocalDate, today: LocalDate = LocalDate.now()): Pair<String, String> {
    val monthDay = englishMonthDayFormatter.format(date)
    val weekday = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    val tag = when {
        date == today -> "Today · $weekday"
        date == today.minusDays(1) -> "Yesterday · $weekday"
        else -> weekday
    }.uppercase(Locale.ENGLISH)
    val script = if (date.year != today.year) "$monthDay, ${date.year}" else monthDay
    return script to tag
}

/** 分册头 / 目录头里的短日期：December 20（更新到最新一篇的日期） */
fun memoryShortScriptDate(updatedAt: Long): String {
    val date = Instant.ofEpochMilli(updatedAt).atZone(ZoneId.systemDefault()).toLocalDate()
    return englishMonthDayFormatter.format(date)
}

/** 文件页顶部花体日期：December 20, 2026 */
fun memoryFileScriptDate(updatedAt: Long): String {
    val date = Instant.ofEpochMilli(updatedAt).atZone(ZoneId.systemDefault()).toLocalDate()
    return englishFullDateFormatter.format(date)
}

/** 文件页日期下方小字：SUNDAY · UPDATED 14:32 */
fun memoryFileSubDate(updatedAt: Long): String {
    val zoned = Instant.ofEpochMilli(updatedAt).atZone(ZoneId.systemDefault())
    val weekday = zoned.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    return "$weekday · Updated ${timeFormatter.format(zoned)}".uppercase(Locale.ENGLISH)
}

/** 时间线左侧时间：14:32 */
fun memoryTimeLabel(updatedAt: Long): String {
    return timeFormatter.format(Instant.ofEpochMilli(updatedAt).atZone(ZoneId.systemDefault()))
}

/** 按日期分组，组与组内条目都按更新时间倒序 */
fun buildMemoryDiaryTimeline(
    files: List<MemoryFile>,
    today: LocalDate = LocalDate.now(),
): List<MemoryDiaryDayGroup> {
    if (files.isEmpty()) return emptyList()
    val zone = ZoneId.systemDefault()
    val byDate = LinkedHashMap<LocalDate, MutableList<MemoryFile>>()
    files.sortedByDescending { it.updatedAt }.forEach { file ->
        val date = Instant.ofEpochMilli(file.updatedAt).atZone(zone).toLocalDate()
        byDate.getOrPut(date) { mutableListOf() }.add(file)
    }
    return byDate.map { (date, entries) ->
        val (script, tag) = memoryDayLabel(date, today)
        MemoryDiaryDayGroup(date = date, scriptDate = script, tag = tag, entries = entries)
    }
}

/** 目录所在目录对应的四个主分册之一（用于右侧索引签高亮 / 文件页跳转） */
fun memorySectionKeyOfDirectory(directory: String): String? = when {
    directory == "/" -> "you"
    directory == MemoryFolder.TOPICS_ROOT || directory.startsWith(MemoryFolder.TOPICS_ROOT + "/") -> "topics"
    directory == "/areas" -> "areas"
    directory == "/people" -> "people"
    else -> null
}

/** 工具入口直接打开单个文件时：按所在目录取同目录文件列表供左右翻篇 */
fun memoryDiaryFileGroup(files: List<MemoryFile>, path: String): List<MemoryFile> {
    val current = files.find { it.path == path } ?: return emptyList()
    return files.filter { it.directory == current.directory }.sortedByDescending { it.updatedAt }
}
