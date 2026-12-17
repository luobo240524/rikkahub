package me.rerere.rikkahub.ui.pages.groupchat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.groupchat.ModelGroupMember
import me.rerere.rikkahub.data.groupchat.ModelGroupMessage
import me.rerere.rikkahub.data.groupchat.ModelGroupRepository
import me.rerere.rikkahub.data.groupchat.ModelGroupState
import me.rerere.rikkahub.service.ModelConsultService
import kotlin.uuid.Uuid

/** 「拉模型进群」列表里的一项(来自当前设置里已配置的模型) */
data class GroupModelOption(
    val modelId: String,
    val label: String,
    val providerName: String = "",
    val rawModelId: String = "",
)

data class ModelGroupUiState(
    val loading: Boolean = true,
    val assistantId: String = "",
    val hostName: String = "",
    val members: List<ModelGroupMember> = emptyList(),
    val messages: List<ModelGroupMessage> = emptyList(),
    val options: List<GroupModelOption> = emptyList(),
    val sending: Boolean = false,
    val status: String? = null,
    val error: String? = null,
)

/**
 * 模型群聊:当前助手(带人设与记忆)+ 选进来的顾问模型(无记忆,只给建议)。
 * 一轮发言 = 用户消息 → 当前助手回复(流式) → 每个顾问依次给建议(流式);记录按助手存 JSON。
 */
class ModelGroupChatVM(
    private val assistantIdParam: String,
    private val settingsStore: SettingsStore,
    private val repository: ModelGroupRepository,
    private val consult: ModelConsultService,
) : ViewModel() {
    private val _state = MutableStateFlow(ModelGroupUiState())
    val state: StateFlow<ModelGroupUiState> = _state.asStateFlow()

    private var assistantId: String = assistantIdParam

    init {
        viewModelScope.launch { initGroup() }
    }

    private suspend fun initGroup() {
        val settings = settingsStore.settingsFlow.first()
        val assistant = settings.assistants.firstOrNull { it.id.toString() == assistantIdParam }
            ?: settings.getCurrentAssistant()
        assistantId = assistant.id.toString()
        val saved = repository.load(assistantId)
        val hostName = consult.assistantModelNickname(assistantId)
        _state.update {
            it.copy(
                loading = false,
                assistantId = assistantId,
                hostName = hostName,
                members = saved.members,
                messages = saved.messages,
                options = buildOptions(settings),
            )
        }
    }

    private fun buildOptions(settings: Settings): List<GroupModelOption> =
        settings.providers.filter { it.enabled }.flatMap { provider ->
            provider.models.map { model ->
                GroupModelOption(
                    modelId = model.id.toString(),
                    label = consult.modelDisplayName(model),
                    providerName = provider.name,
                    rawModelId = model.modelId,
                )
            }
        }.distinctBy { it.modelId }

    fun toggleMember(option: GroupModelOption) {
        if (_state.value.sending) return
        val exists = _state.value.members.any { it.modelId == option.modelId }
        val next = if (exists) {
            _state.value.members.filterNot { it.modelId == option.modelId }
        } else {
            _state.value.members + ModelGroupMember(
                modelId = option.modelId,
                displayName = option.label,
                providerName = option.providerName,
            )
        }
        _state.update { it.copy(members = next) }
        persist()
    }

    fun removeMember(modelId: String) {
        if (_state.value.sending) return
        _state.update { it.copy(members = it.members.filterNot { m -> m.modelId == modelId }) }
        persist()
    }

    fun clearMessages() {
        if (_state.value.sending) return
        _state.update { it.copy(messages = emptyList()) }
        persist()
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    private fun persist() {
        val s = _state.value
        if (assistantId.isBlank()) return
        repository.save(assistantId, ModelGroupState(members = s.members, messages = s.messages))
    }

    fun send(text: String) {
        val content = text.trim()
        if (content.isEmpty() || _state.value.sending || _state.value.loading) return
        val userMsg = ModelGroupMessage(
            id = Uuid.random().toString(),
            role = "user",
            authorKey = "user",
            authorName = "我",
            content = content,
            createdAt = System.currentTimeMillis(),
        )
        _state.update { it.copy(messages = it.messages + userMsg, sending = true, error = null, status = null) }
        persist()
        viewModelScope.launch {
            try {
                runRound(content)
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                _state.update { it.copy(error = e.message ?: "发言失败") }
            } finally {
                _state.update { it.copy(sending = false, status = null) }
                persist()
            }
        }
    }

    private suspend fun runRound(userContent: String) {
        val settings = settingsStore.settingsFlow.first()
        val host = consult.resolveAssistantModel(settings, assistantId)
        if (host == null) {
            _state.update { it.copy(error = "没有可用的助手模型，请先在模型设置里配置模型") }
            return
        }
        val hostName = _state.value.hostName.ifBlank { host.modelName }
        val hostMsgId = Uuid.random().toString()
        appendPlaceholder(hostMsgId, "host", "host", hostName, "")
        _state.update { it.copy(status = "$hostName 正在想…") }

        val hostSystem = buildString {
            append(consult.assistantSystemPrompt(assistantId, includeMemory = true, userTexts = listOf(userContent)))
            appendLine()
            appendLine()
            append(HOST_GROUP_PROMPT)
        }
        val hostText = runCatching {
            consult.generate(
                model = host.model,
                provider = host.provider,
                messages = listOf(UIMessage.system(hostSystem), UIMessage.user(buildTranscriptPrompt(hostName, host = true))),
                temperature = host.assistant.temperature,
                maxTokens = host.assistant.maxTokens,
                onPartial = { partial -> updateMessageContent(hostMsgId, partial) },
            )
        }.getOrElse { e ->
            if (e is CancellationException) throw e
            updateMessageContent(hostMsgId, "（没能发言：${e.message ?: "生成失败"}）")
            _state.update { it.copy(error = e.message ?: "$hostName 发言失败") }
            ""
        }
        if (hostText.isNotBlank()) updateMessageContent(hostMsgId, hostText)
        persist()
        if (hostText.isBlank()) return

        val advisors = _state.value.members.toList()
        for (member in advisors) {
            val settingsNow = settingsStore.settingsFlow.first()
            val resolved = consult.resolveModel(settingsNow, member.modelId)
            if (resolved == null) {
                val msgId = Uuid.random().toString()
                appendPlaceholder(
                    msgId, "advisor", member.modelId,
                    member.displayName.ifBlank { member.providerName.ifBlank { "顾问模型" } },
                    "（这个模型已经不在设置里了，没能发言）",
                    modelLabel = member.providerName,
                )
                persist()
                continue
            }
            val (model, provider) = resolved
            val displayName = consult.modelDisplayName(model)
            val msgId = Uuid.random().toString()
            appendPlaceholder(msgId, "advisor", member.modelId, displayName, "", modelLabel = member.providerName)
            _state.update { it.copy(status = "等待 $displayName 发言…") }

            val advisorSystem = ADVISOR_GROUP_PROMPT.replace("{name}", displayName)
            val advisorText = runCatching {
                consult.generate(
                    model = model,
                    provider = provider,
                    messages = listOf(
                        UIMessage.system(advisorSystem),
                        UIMessage.user(buildTranscriptPrompt(displayName, host = false)),
                    ),
                    onPartial = { partial -> updateMessageContent(msgId, partial) },
                )
            }.getOrElse { e ->
                if (e is CancellationException) throw e
                updateMessageContent(msgId, "（$displayName 没能发言：${e.message ?: "生成失败"}）")
                _state.update { it.copy(error = e.message ?: "顾问 $displayName 生成失败") }
                ""
            }
            if (advisorText.isNotBlank()) updateMessageContent(msgId, advisorText)
            persist()
        }
    }

    private fun appendPlaceholder(
        id: String,
        role: String,
        authorKey: String,
        authorName: String,
        content: String,
        modelLabel: String = "",
    ) {
        _state.update {
            it.copy(
                messages = it.messages + ModelGroupMessage(
                    id = id,
                    role = role,
                    authorKey = authorKey,
                    authorName = authorName,
                    modelLabel = modelLabel,
                    content = content,
                    createdAt = System.currentTimeMillis(),
                )
            )
        }
    }

    private fun updateMessageContent(id: String, content: String) {
        _state.update { s ->
            s.copy(messages = s.messages.map { if (it.id == id) it.copy(content = content) else it })
        }
    }

    private fun buildTranscriptPrompt(roleLabel: String, host: Boolean): String {
        val lines = _state.value.messages
            .filter { it.content.isNotBlank() }
            .takeLast(24)
            .joinToString("\n") { m ->
                val who = when (m.role) {
                    "user" -> "用户"
                    "host" -> "${m.authorName}(当前助手)"
                    "advisor" -> "顾问 ${m.authorName}"
                    else -> m.authorName
                }
                "[$who] ${m.content.take(1400)}"
            }
        return if (host) {
            "以下是模型群聊的最近记录(按时间顺序):\n$lines\n\n" +
                "现在轮到你($roleLabel，当前助手)发言。先回应用户的消息，需要时可以把问题交给顾问们。" +
                "只输出你的回复正文。"
        } else {
            "以下是模型群聊的最近记录(按时间顺序):\n$lines\n\n" +
                "现在轮到你(顾问 $roleLabel)发言:针对当前助手最后提出的问题或求助，给出简洁、直接、可执行的建议或解答。" +
                "只输出你的回复正文。"
        }
    }

    private companion object {
        const val HOST_GROUP_PROMPT =
            "【模型群聊】\n你正在参加一个由你发起的模型群聊:群里有你(当前助手，带着你的记忆与你们的关系)" +
                "和被你拉进来的顾问模型。\n请以你自己的身份说话:先回应用户的消息;" +
                "遇到拿不准的问题可以请顾问们帮忙或直接提问。不要替其他成员发言，不要提“作为 AI”之类的话。"

        const val ADVISOR_GROUP_PROMPT =
            "你是谁:你是被当前助手拉进「模型群聊」的顾问模型「{name}」。\n" +
                "你没有当前助手的记忆与人设，也不是助手本人;你的任务是针对当前助手遇到的问题或请求，" +
                "给出简洁、直接、可执行的建议或解答。\n不要寒暄，不要重复别人说过的内容，不要替用户或助手做决定，用中文回答。"
    }
}
