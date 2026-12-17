package me.rerere.ai.provider

import java.net.URI

/**
 * 模型身份守卫:每次响应核对「请求的 modelId」与端点响应里声明的 model。
 *
 * 中转站常见做法是把请求的贵模型偷偷路由成便宜模型。响应里的 model 字段(流式在首个/末尾带 model
 * 的分块、非流式在 JSON 顶层)如果和请求明显不同,就抛这个异常中止本次回复,由上层丢弃结果;
 * 合法的常见别名(provider/ 前缀、日期快照后缀、-latest/-preview 等)在 [normalize] 里归一化放行。
 */
class ModelRouteGuardException(
    val requestedModel: String,
    val actualModel: String,
    val endpoint: String? = null,
) : Exception(
    buildString {
        append("检测到模型被路由替换，已拦截：请求 ")
        append(requestedModel)
        append("，实际返回 ")
        append(actualModel)
        if (!endpoint.isNullOrBlank()) {
            append("（端点 ")
            append(endpoint)
            append(" 疑似中转站换模型）")
        }
    }
)

object ModelRouteGuard {
    private val DATE_OR_VERSION_SUFFIX = Regex(
        "-(20\\d{2}-\\d{2}-\\d{2}|20\\d{6}|\\d{4}-\\d{2}-\\d{2}|\\d{2}-\\d{2}|\\d{8}|\\d{6}|\\d{4})$"
    )
    private val LABEL_SUFFIX = Regex("-(latest|preview|experimental|exp|beta|alpha|stable|it)$")

    /**
     * 归一化模型名,只用于守卫比较:
     * 去 provider/ 前缀、小写、点号转折线(gpt-4.1 == gpt-4-1)、逐层去掉日期/版本/预览后缀。
     * 不做「前缀包含」之类的宽松判断——gpt-4o 与 gpt-4o-mini 必须视为不同模型。
     */
    fun normalize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var s = raw.trim().lowercase()
        s = s.substringAfterLast('/')
        s = s.replace('.', '-')
        if (s.startsWith("chatgpt-")) s = "gpt-" + s.removePrefix("chatgpt-")
        repeat(5) {
            s = s.replace(DATE_OR_VERSION_SUFFIX, "")
            s = s.replace(LABEL_SUFFIX, "")
        }
        return s
    }

    fun isMismatch(requested: String?, actual: String?): Boolean {
        val expected = normalize(requested)
        val got = normalize(actual)
        if (expected.isBlank() || got.isBlank()) return false
        return expected != got
    }

    /** 不一致时抛出 [ModelRouteGuardException];响应没带 model 字段时无法比对,放行 */
    fun check(requested: String?, actual: String?, endpoint: String? = null) {
        if (isMismatch(requested, actual)) {
            throw ModelRouteGuardException(
                requestedModel = requested.orEmpty(),
                actualModel = actual.orEmpty(),
                endpoint = endpoint,
            )
        }
    }

    fun hostOf(baseUrl: String?): String? = runCatching {
        baseUrl?.takeIf { it.isNotBlank() }?.let { URI(it).host }
    }.getOrNull()?.takeIf { it.isNotBlank() }
}
