package me.rerere.rikkahub.ui.components.message

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.ui.components.richtext.ZoomableAsyncImage

/**
 * generate_image 工具的独立助手图片气泡:直接显示生成的图片 + 提示词小签。
 * 图片保留在 tool.output 的 Image Part 中(模型后续回合也能看到/引用)。
 */
@Composable
internal fun ChatGeneratedImageBubble(tool: UIMessagePart.Tool) {
    val images = remember(tool.output) {
        tool.output.filterIsInstance<UIMessagePart.Image>().filter { it.url.isNotBlank() }
    }
    val prompt = remember(tool.input) {
        (tool.inputAsJson() as? JsonObject)?.get("prompt")
            ?.let { it as? JsonPrimitive }?.contentOrNull?.trim().orEmpty()
    }
    if (images.isEmpty()) return
    val shape = RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
    Surface(
        modifier = Modifier.widthIn(max = 262.dp),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            images.forEach { image ->
                ZoomableAsyncImage(
                    model = image.url,
                    contentDescription = "生成的图片",
                    modifier = Modifier
                        .clip(RoundedCornerShape(11.dp))
                        .widthIn(max = 250.dp)
                        .heightIn(max = 230.dp),
                )
            }
            if (prompt.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    ) {
                        Text(
                            text = "提示词",
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    Text(
                        text = prompt,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
