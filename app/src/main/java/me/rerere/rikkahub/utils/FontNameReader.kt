package me.rerere.rikkahub.utils

import java.io.File

/**
 * 读取字体文件内部的家族名（TTF / OTF / TTC 的 name 表）。
 *
 * 只用于补旧数据：早期「每助手自定义字体」只存了内部文件名
 * （assistant_font.<uuid>.ttf），下拉里会显示成一段 UUID 乱码。
 * 新导入的字体已在 Assistant.chatCustomFontName 里存了原文件名，不需要走这里。
 *
 * 解析失败一律返回 null（调用方兜底「自定义字体」），不影响字体加载本身。
 */
internal object FontNameReader {

    fun readFamilyName(file: File): String? = runCatching {
        if (file.isFile) parse(file.readBytes()) else null
    }.getOrNull()

    private fun parse(bytes: ByteArray): String? {
        if (bytes.size < 12) return null

        var tableDirectory = 0
        if (tag(bytes, 0) == "ttcf") {
            // TrueType Collection: 12 字节处是第一个字体表的绝对偏移
            if (bytes.size < 16) return null
            val first = u32(bytes, 12)
            if (first <= 0 || first + 12 > bytes.size) return null
            tableDirectory = first.toInt()
        }

        if (tableDirectory + 12 > bytes.size) return null
        val numTables = u16(bytes, tableDirectory + 4)
        if (numTables <= 0 || numTables > 512) return null

        for (i in 0 until numTables) {
            val record = tableDirectory + 12 + i * 16
            if (record + 16 > bytes.size) break
            if (tag(bytes, record) != "name") continue
            val offset = u32(bytes, record + 8)
            val length = u32(bytes, record + 12)
            if (offset <= 0 || length < 6 || offset + length > bytes.size) return null
            return parseNameTable(bytes, offset.toInt(), length.toInt())
        }
        return null
    }

    private fun parseNameTable(bytes: ByteArray, table: Int, tableLength: Int): String? {
        if (table + 6 > bytes.size) return null
        val count = u16(bytes, table + 2)
        val stringsBase = table + u16(bytes, table + 4)
        if (count <= 0 || count > 4096) return null

        var best: String? = null
        var bestScore = Int.MIN_VALUE

        for (i in 0 until count) {
            val record = table + 6 + i * 12
            if (record + 12 > table + tableLength || record + 12 > bytes.size) break
            val platform = u16(bytes, record)
            val language = u16(bytes, record + 4)
            val nameId = u16(bytes, record + 6)
            if (nameId != 1 && nameId != 16) continue // 1=家族名，16=排版家族名
            val length = u16(bytes, record + 8)
            val offset = stringsBase + u16(bytes, record + 10)
            if (length <= 1 || length > 256 || offset < 0 || offset + length > bytes.size) continue

            val text = decode(bytes.copyOfRange(offset, offset + length), platform)
                ?.trim { it <= ' ' }
                ?.takeIf { it.isNotEmpty() }
                ?: continue
            if (text.any { it.code < 0x20 }) continue

            var score = if (nameId == 16) 4 else 2
            score += when (platform) {
                3 -> 3 // Windows
                0 -> 2 // Unicode
                1 -> 1 // Mac
                else -> 0
            }
            // 简体中文优先，其次英文；繁体作为兜底（分数低，仍可被选中）
            if (language == 0x0804) score += 2
            else if (language == 0x0409) score += 1
            if (score > bestScore) {
                bestScore = score
                best = text
            }
        }
        return best?.take(48)
    }

    private fun decode(raw: ByteArray, platform: Int): String? = when (platform) {
        1, 2 -> String(raw, Charsets.ISO_8859_1) // Mac / ISO，字体名基本是 ASCII
        else -> String(raw, Charsets.UTF_16BE)
    }

    private fun tag(bytes: ByteArray, offset: Int): String =
        if (offset + 4 <= bytes.size) String(bytes, offset, 4, Charsets.ISO_8859_1) else ""

    private fun u16(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)

    private fun u32(bytes: ByteArray, offset: Int): Long =
        ((bytes[offset].toLong() and 0xFF) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 8) or
            (bytes[offset + 3].toLong() and 0xFF)
}
