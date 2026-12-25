package me.rerere.rikkahub.service

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import me.rerere.ai.provider.ImageGenerationParams
import me.rerere.ai.provider.ProviderManager
import me.rerere.ai.ui.ImageGenSize
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.findModelById
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.files.FilesManager
import java.util.Locale

data class ChatImageGenResult(
    val fileUrl: String,
    val prompt: String,
    val modelName: String,
)

/**
 * 聊天内生图共用逻辑:用户面板与助手 generate_image 工具都走这里。
 * - 模型复用全局 imageGenerationModelId(与设置页/旧生图页同步)
 * - 图片存到聊天 upload 目录(createChatFilesByByteArrays,受文件管理跟踪)，不进 images 相册
 * - 取消时协程取消会经 Call.await() 的 invokeOnCancellation 中断底层网络请求(r491 起)
 */
class ChatImageGenService(
    private val settingsStore: SettingsStore,
    private val providerManager: ProviderManager,
    private val filesManager: FilesManager,
) {
    suspend fun generate(
        prompt: String,
        size: String = ImageGenSize.AUTO.value,
    ): ChatImageGenResult {
        val cleanPrompt = prompt.trim()
        require(cleanPrompt.isNotEmpty()) { "提示词不能为空" }
        val settings = settingsStore.settingsFlow.first()
        val model = settings.findModelById(settings.imageGenerationModelId)
            ?: throw IllegalStateException("请先在设置里选择图像生成模型")
        val provider = model.findProvider(settings.providers)
            ?: throw IllegalStateException("找不到该生图模型所属的供应商")
        val params = ImageGenerationParams(
            model = model,
            prompt = cleanPrompt,
            numOfImages = 1,
            size = size,
            customHeaders = model.customHeaders,
            customBody = model.customBodies,
        )
        val item = providerManager.getProviderByType(provider)
            .generateImage(provider, params)
            .firstOrNull { !it.partial }
            ?: throw IllegalStateException("生图模型没有返回图片")
        val rawData = if (item.data.startsWith("data:")) {
            item.data.substringAfter("base64,")
        } else {
            item.data
        }
        val bytes = withContext(Dispatchers.Default) {
            Base64.decode(rawData, Base64.DEFAULT)
        }
        val mimeType = item.mimeType.ifBlank { "image/png" }
        val extension = when (mimeType.lowercase(Locale.ROOT)) {
            "image/jpeg", "image/jpg" -> "jpg"
            "image/webp" -> "webp"
            else -> "png"
        }
        val fileName = "imggen_${System.currentTimeMillis()}.$extension"
        val uri = withContext(Dispatchers.IO) {
            filesManager.createChatFilesByByteArrays(
                byteArrays = listOf(bytes),
                displayName = fileName,
                mimeType = mimeType,
            ).firstOrNull() ?: throw IllegalStateException("保存生成的图片失败")
        }
        return ChatImageGenResult(
            fileUrl = uri.toString(),
            prompt = cleanPrompt,
            modelName = model.displayName.ifBlank { model.modelId },
        )
    }
}
