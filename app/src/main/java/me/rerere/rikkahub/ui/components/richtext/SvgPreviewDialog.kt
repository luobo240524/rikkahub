package me.rerere.rikkahub.ui.components.richtext

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.ui.components.webview.WebView
import me.rerere.rikkahub.ui.components.webview.rememberWebViewState

/**
 * 判断一个图片源是否是 SVG：data:image/svg+xml 内联、或路径以 .svg 结尾。
 */
fun isSvgSource(source: String?): Boolean {
    val value = source?.trim()?.takeIf { it.isNotEmpty() } ?: return false
    if (value.startsWith("data:image/svg+xml", ignoreCase = true)) return true
    val path = value.substringBefore('?').substringBefore('#').lowercase()
    return path.endsWith(".svg")
}

/**
 * SVG 原样预览对话框：助手发的 SVG（代码块 / 图片消息 / .svg 文件）统一在这里按矢量图渲染，
 * 支持双指缩放。纯白底排版，避免透明底 SVG 在深色主题下看不见。
 */
@Composable
fun SvgPreviewDialog(
    svg: String,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    // 本地文件/内容 URI 先读成 SVG 文本，WebView 才能以内联矢量图渲染（避免 file:// 子资源被拦截）
    var content by remember(svg) { mutableStateOf(svg) }
    LaunchedEffect(svg) {
        val uri = svg.trim()
        if (!uri.startsWith("<") && (uri.startsWith("file:", ignoreCase = true) ||
                uri.startsWith("content:", ignoreCase = true))
        ) {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(Uri.parse(uri))
                        ?.bufferedReader()
                        ?.use { it.readText() }
                }.getOrNull()
            }
            if (!text.isNullOrBlank()) content = text
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .systemBarsPadding(),
        ) {
            val state = rememberWebViewState(
                data = buildSvgPreviewHtml(content),
                baseUrl = "https://rikkahub.local",
                mimeType = "text/html",
                settings = {
                    builtInZoomControls = true
                    displayZoomControls = false
                    useWideViewPort = true
                    loadWithOverviewMode = true
                },
            )
            WebView(
                state = state,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 12.dp, end = 12.dp, top = 56.dp, bottom = 12.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White),
            )
            IconButton(
                onClick = onDismissRequest,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
            ) {
                Icon(
                    imageVector = HugeIcons.Cancel01,
                    contentDescription = stringResource(R.string.cancel),
                    tint = Color.White,
                )
            }
        }
    }
}

private fun buildSvgPreviewHtml(content: String): String {
    val trimmed = content.trim()
    val body = if (trimmed.startsWith("<svg", ignoreCase = true) ||
        (trimmed.contains("<svg", ignoreCase = true) && !trimmed.contains("<html", ignoreCase = true))
    ) {
        trimmed
    } else {
        // data: / http(s) 图片源直接交给 <img>；WebView 与 Coil 均支持矢量图
        """<img src="${escapeHtmlAttribute(trimmed)}" alt="svg"/>"""
    }
    return """<!DOCTYPE html><html><head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1.0"/>
<style>
html,body{margin:0;padding:16px;height:100%;box-sizing:border-box;background:#ffffff;}
body{display:flex;align-items:center;justify-content:center;}
svg,img{max-width:100%;max-height:100%;width:auto;height:auto;}
</style>
</head><body>$body</body></html>"""
}

private fun escapeHtmlAttribute(value: String): String =
    value.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;")
