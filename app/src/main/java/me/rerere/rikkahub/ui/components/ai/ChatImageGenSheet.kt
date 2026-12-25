package me.rerere.rikkahub.ui.components.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelType
import me.rerere.ai.ui.ImageGenSize
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.service.ChatImageGenService
import org.koin.compose.koinInject

private val CHAT_IMAGE_GEN_SIZES = listOf(
    ImageGenSize.AUTO to "自动",
    ImageGenSize.SQUARE_1024 to "1:1",
    ImageGenSize.LANDSCAPE_1536 to "16:9",
    ImageGenSize.PORTRAIT_1536 to "9:16",
)

/**
 * 聊天内生图面板（小手机模式 + 助手开启生图时由输入栏图片按钮打开）。
 * 结果成功后由调用方作为用户图片消息插入当前对话（answer=false，不自动触发助手回复）。
 */
@Composable
internal fun ChatImageGenSheet(
    settings: Settings,
    onUpdateModel: (Model) -> Unit,
    onGenerated: (prompt: String, fileUrl: String, modelName: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val service: ChatImageGenService = koinInject()
    val scope = rememberCoroutineScope()
    var prompt by rememberSaveable { mutableStateOf("") }
    var size by rememberSaveable { mutableStateOf(ImageGenSize.AUTO.value) }
    var isGenerating by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun cancel() {
        job?.cancel()
        job = null
        isGenerating = false
    }

    fun dismiss() {
        cancel()
        onDismiss()
    }

    fun startGenerate() {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty() || isGenerating) return
        job?.cancel()
        error = null
        isGenerating = true
        job = scope.launch {
            try {
                val result = service.generate(prompt = trimmed, size = size)
                isGenerating = false
                job = null
                onGenerated(result.prompt, result.fileUrl, result.modelName)
            } catch (e: CancellationException) {
                isGenerating = false
                throw e
            } catch (e: Throwable) {
                isGenerating = false
                error = e.message ?: "生图失败"
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { job?.cancel() }
    }

    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

    ModalBottomSheet(
        sheetState = sheetState,
        onDismissRequest = { dismiss() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "生图",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = "在当前对话内生成图片 · 你与助手共用同一个生图模型",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { dismiss() }) {
                    Icon(HugeIcons.Cancel01, contentDescription = "关闭")
                }
            }

            Text(
                text = "模型",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                ModelSelector(
                    modelId = settings.imageGenerationModelId,
                    providers = settings.providers,
                    type = ModelType.IMAGE,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    onSelect = onUpdateModel,
                )
            }
            Text(
                text = "与设置页「图像生成模型」同步，助手生图也使用它",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text(
                text = "提示词",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                modifier = Modifier.fillMaxWidth(),
                enabled = !isGenerating,
                minLines = 3,
                maxLines = 5,
                placeholder = { Text("描述你想生成的画面…") },
                shape = RoundedCornerShape(14.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CHAT_IMAGE_GEN_SIZES.forEach { (option, label) ->
                    FilterChip(
                        selected = size == option.value,
                        onClick = { if (!isGenerating) size = option.value },
                        enabled = !isGenerating,
                        label = { Text(label) },
                    )
                }
            }

            Text(
                text = "生成完成后作为你的图片消息插入当前对话并落库；继续聊天时助手也能看到这张图。生成期间可点取消中断请求。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.size(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = { dismiss() },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                ) {
                    Text("取消")
                }
                Button(
                    onClick = {
                        if (isGenerating) cancel() else startGenerate()
                    },
                    modifier = Modifier.weight(1.6f),
                    enabled = isGenerating || prompt.isNotBlank(),
                    colors = if (isGenerating) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                ) {
                    if (isGenerating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Spacer(Modifier.size(7.dp))
                        Text("取消生成")
                    } else {
                        Icon(
                            imageVector = HugeIcons.Sparkles,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.size(2.dp))
                        Text("生成并发送")
                    }
                }
            }
        }
    }
}
