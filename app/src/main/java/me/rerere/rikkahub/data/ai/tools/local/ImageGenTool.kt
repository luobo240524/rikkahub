package me.rerere.rikkahub.data.ai.tools.local

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.ImageGenSize
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.service.ChatImageGenService

private const val IMAGE_GEN_TAG = "ImageGenTool"

private val ALLOWED_IMAGE_GEN_SIZES = setOf(
    ImageGenSize.AUTO.value,
    ImageGenSize.SQUARE_1024.value,
    ImageGenSize.LANDSCAPE_1536.value,
    ImageGenSize.PORTRAIT_1536.value,
)

private const val IMAGE_GEN_SYSTEM_PROMPT =
    "生图（generate_image）：当用户想让你画图/生成图片，或一张画面确实能帮助表达时，可以写完整提示词调用 generate_image 生成一张图，图片会直接显示在当前对话里。" +
        "提示词写清主体、风格、光线与构图；默认 1 张，不要频繁调用；不要在正文里输出工具名、提示词标记或图片链接。"

/**
 * generate_image：助手写提示词在当前对话生图。
 * 结果返回「文字摘要 + Image Part」：渲染端(ChatMessageCot.GeneratedImageBlock)显示独立助手图片气泡，
 * Image Part 同时保留在工具结果里供后续回合/识图模型查看。
 */
internal fun buildImageGenTool(service: ChatImageGenService): Tool = Tool(
    name = "generate_image",
    description = "Generate an image from a text prompt with the configured image generation model and show it " +
        "directly in the current chat. Use when the user asks you to draw/paint/generate a picture, or when " +
        "an image genuinely helps the conversation. Write a clear prompt (subject, style, lighting, composition). " +
        "Generates one image per call; do not call repeatedly unless asked.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("prompt", buildJsonObject {
                    put("type", "string")
                    put("description", "Complete text-to-image prompt describing the picture to generate.")
                })
                put("size", buildJsonObject {
                    put("type", "string")
                    put("enum", JsonArray(listOf(
                        ImageGenSize.AUTO.value,
                        ImageGenSize.SQUARE_1024.value,
                        ImageGenSize.LANDSCAPE_1536.value,
                        ImageGenSize.PORTRAIT_1536.value,
                    ).map { JsonPrimitive(it) }))
                    put("description", "Optional aspect ratio: auto (default), 1024x1024 square, 1536x1024 landscape, 1024x1536 portrait.")
                })
            },
            required = listOf("prompt"),
        )
    },
    systemPrompt = { _, _ -> IMAGE_GEN_SYSTEM_PROMPT },
    execute = { args ->
        val obj = args as? JsonObject
        val prompt = (obj?.get("prompt") as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        if (prompt.isBlank()) {
            listOf(UIMessagePart.Text("生图失败：prompt 不能为空"))
        } else {
            val size = (obj?.get("size") as? JsonPrimitive)?.contentOrNull?.trim()
                ?.takeIf { it in ALLOWED_IMAGE_GEN_SIZES } ?: ImageGenSize.AUTO.value
            try {
                val result = service.generate(prompt = prompt, size = size)
                listOf(
                    UIMessagePart.Text(
                        "已生成图片并显示在当前对话中（模型：${result.modelName}；提示词：${result.prompt}）。"
                    ),
                    UIMessagePart.Image(
                        url = result.fileUrl,
                        metadata = buildJsonObject {
                            put("generated_image", true)
                            put("prompt", result.prompt)
                            put("image_model", result.modelName)
                        }
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w(IMAGE_GEN_TAG, "generate_image failed", e)
                listOf(UIMessagePart.Text("生图失败：${e.message ?: e.javaClass.simpleName}"))
            }
        }
    }
)
