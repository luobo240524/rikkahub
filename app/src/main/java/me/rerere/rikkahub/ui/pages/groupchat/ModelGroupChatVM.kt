package me.rerere.rikkahub.ui.pages.groupchat

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.groupchat.ModelGroupMember
import me.rerere.rikkahub.data.groupchat.ModelGroupRepository
import me.rerere.rikkahub.data.groupchat.ModelGroupSession
import me.rerere.rikkahub.data.groupchat.ModelGroupState
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.META_GROUP_AUTHOR
import me.rerere.rikkahub.data.model.META_GROUP_AUTHOR_NAME
import me.rerere.rikkahub.data.model.META_GROUP_END
import me.rerere.rikkahub.data.model.META_GROUP_ID
import me.rerere.rikkahub.data.model.META_GROUP_MODEL_ID
import me.rerere.rikkahub.data.model.groupMetaText
import me.rerere.rikkahub.data.model.metaString
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.service.ChatService
import me.rerere.rikkahub.service.ModelConsultService
import me.rerere.rikkahub.ui.hooks.readStringPreference
import kotlin.uuid.Uuid

/** 「拉模型进群」列表里的一项(来自当前设置里已配置的模型) */
data class GroupModelOption(
    val modelId: String,
    val label: String,
    val providerName: String = "",
    val rawModelId: String = "",
)

/** 群聊页里展示的一条消息(来自当前对话里带 group_id 元数据的消息) */
data class GroupMessageUi(
    val id: String,
    val role: String, // user | host | guest
    val authorName: String,
    val modelId: String? = null,
    val content: String = "",
    val timeText: String = "",
)

data class StreamingGuestUi(
    val modelId: String,
    val name: String,
    val text: String = "",
)

data class ModelGroupUiState(
    val loading: Boolean = true,
    val conversationId: String = "",
    val assistantId: String = "",
    val assistantName: String = "",
    val assistantAvatar: Avatar = Avatar.Dummy,
    val userAlias: String = "你",
    val session: ModelGroupSession? = null,
    val messages: List<GroupMessageUi> = emptyList(),
    val streamingGuest: StreamingGuestUi? = null,
    val options: List<GroupModelOption> = emptyList(),
    val roundActive: Boolean = false,
    val status: String? = null,
    val error: String? = null,
)

/**
 * 群聊:绑定当前对话(消息带 group_chat/group_id 元数据写进对话,结束时 ChatList 折叠成群聊卡)。
 * 当前助手是 host(自己的昵称/头像/人设/记忆,无额外群聊提示词);其他模型零 system prompt,
 * 只收到带说话人名字的群聊记录。发言顺序与成员主动性只在 App 层决定叫谁。
 */
class ModelGroupChatVM(
    private val conversationIdParam: String,
    private val settingsStore: SettingsStore,
    private val repository: ModelGroupRepository,
    private val consult: ModelConsultService,
    private val chatService: ChatService,
    private val conversationRepository: ConversationRepository,
    private val context: Context,
) : ViewModel() {
    private val _state = MutableStateFlow(ModelGroupUiState())
    val state: StateFlow<ModelGroupUiState> = _state.asStateFlow()

    private var conversationId: Uuid? = null

    init {
        viewModelScope.launch { initGroup() }
    }

    private suspend fun initGroup() {
        val settings = settingsStore.settingsFlow.first()
        val assistant = settings.getCurrentAssistant()
        val cid = resolveConversationId(settings, assistant)
        conversationId = cid
        chatService.addConversationReference(cid)
        chatService.initializeConversation(cid)
        // 以会话实际归属的助手为准(initializeConversation 会把当前助手切到该会话助手)
        val convAssistantId = chatService.getConversationSnapshot(cid)?.assistantId
        val effectiveAssistant = convAssistantId
            ?.let { id -> settings.assistants.firstOrNull { it.id == id } }
            ?: assistant
        val loaded = repository.load(cid.toString()).session
        val assistantName = effectiveAssistant.name.ifBlank { "助手" }
        _state.update {
            it.copy(
                loading = false,
                conversationId = cid.toString(),
                assistantId = effectiveAssistant.id.toString(),
                assistantName = assistantName,
                assistantAvatar = effectiveAssistant.avatar,
                userAlias = effectiveAssistant.userNickname?.takeIf { n -> n.isNotBlank() }
                    ?: settings.displaySetting.userNickname.takeIf { n -> n.isNotBlank() }
                    ?: "你",
                session = loaded,
                options = buildOptions(settings),
            )
        }
        viewModelScope.launch {
            chatService.getConversationFlow(cid).collect { conv ->
                val st = _state.value
                val gid = st.session?.takeIf { it.active }?.groupId
                _state.update {
                    it.copy(messages = if (gid != null) extractMessages(conv, gid, st.assistantName) else emptyList())
                }
            }
        }
        viewModelScope.launch {
            chatService.groupRoundState.collect { rs ->
                if (rs.conversationId == cid.toString()) {
                    _state.update { st ->
                        st.copy(
                            roundActive = rs.active,
                            streamingGuest = rs.streamingModelId?.let { id ->
                                StreamingGuestUi(
                                    modelId = id,
                                    name = rs.streamingName?.takeIf { it.isNotBlank() } ?: "模型",
                                    text = rs.streamingText,
                                )
                            },
                            status = rs.status,
                            error = rs.error ?: if (rs.active) null else st.error,
                        )
                    }
                }
            }
        }
    }

    private suspend fun resolveConversationId(settings: Settings, assistant: me.rerere.rikkahub.data.model.Assistant): Uuid {
        if (conversationIdParam.isNotBlank()) {
            runCatching { return Uuid.parse(conversationIdParam) }
        }
        val lastId = context.readStringPreference("lastConversationId", null)
        if (lastId != null) {
            val uuid = runCatching { Uuid.parse(lastId) }.getOrNull()
            if (uuid != null) {
                val conv = conversationRepository.getConversationById(uuid)
                if (conv?.assistantId == assistant.id) return uuid
            }
        }
        return conversationRepository.getRecentConversations(assistant.id, 1).firstOrNull()?.id
            ?: Uuid.random()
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

    private fun extractMessages(
        conversation: Conversation,
        groupId: String,
        assistantName: String,
    ): List<GroupMessageUi> {
        return conversation.currentMessages.mapNotNull { msg ->
            if (msg.isSynthetic) return@mapNotNull null
            val meta = msg.groupMetaText() ?: return@mapNotNull null
            if (meta.metaString(META_GROUP_ID) != groupId) return@mapNotNull null
            if (meta.metaString(META_GROUP_END) == "true") return@mapNotNull null
            val author = meta.metaString(META_GROUP_AUTHOR).orEmpty()
            val role = when (author) {
                "user" -> "user"
                "host" -> "host"
                else -> "guest"
            }
            val name = meta.metaString(META_GROUP_AUTHOR_NAME)?.takeIf { it.isNotBlank() }
                ?: when (role) {
                    "user" -> "你"
                    "host" -> assistantName
                    else -> "模型"
                }
            val text = msg.parts.filterIsInstance<UIMessagePart.Text>()
                .joinToString("\n") { it.text }
                .let { me.rerere.rikkahub.service.stripChatControlMarkers(it) }
                .trim()
            GroupMessageUi(
                id = msg.id.toString(),
                role = role,
                authorName = name,
                modelId = meta.metaString(META_GROUP_MODEL_ID),
                content = text,
                timeText = "%02d:%02d".format(msg.createdAt.hour, msg.createdAt.minute),
            )
        }
    }

    private fun updateSession(session: ModelGroupSession) {
        val cid = _state.value.conversationId
        if (cid.isBlank()) return
        repository.save(cid, ModelGroupState(session = session))
        _state.update { it.copy(session = session) }
    }

    fun startGroup(selected: List<GroupModelOption>) {
        val s = _state.value
        if (s.loading || s.session?.active == true || selected.isEmpty()) return
        val session = ModelGroupSession(
            groupId = Uuid.random().toString(),
            conversationId = s.conversationId,
            assistantId = s.assistantId,
            members = selected.map {
                ModelGroupMember(
                    modelId = it.modelId,
                    displayName = it.label,
                    providerName = it.providerName,
                    initiative = "random",
                )
            },
            order = "sequential",
            hostInitiative = "always",
            active = true,
            createdAt = System.currentTimeMillis(),
        )
        repository.save(s.conversationId, ModelGroupState(session = session))
        _state.update { it.copy(session = session, messages = emptyList(), error = null) }
    }

    fun toggleMember(option: GroupModelOption) {
        val s = _state.value
        val session = s.session?.takeIf { it.active } ?: return
        if (s.roundActive) return
        val exists = session.members.any { it.modelId == option.modelId }
        val members = if (exists) {
            session.members.filterNot { it.modelId == option.modelId }
        } else {
            session.members + ModelGroupMember(
                modelId = option.modelId,
                displayName = option.label,
                providerName = option.providerName,
                initiative = "random",
            )
        }
        updateSession(session.copy(members = members))
    }

    fun removeMember(modelId: String) {
        val s = _state.value
        val session = s.session?.takeIf { it.active } ?: return
        if (s.roundActive) return
        updateSession(session.copy(members = session.members.filterNot { it.modelId == modelId }))
    }

    fun setOrder(order: String) {
        val s = _state.value
        val session = s.session?.takeIf { it.active } ?: return
        updateSession(session.copy(order = order))
    }

    fun setHostInitiative(initiative: String) {
        val s = _state.value
        val session = s.session?.takeIf { it.active } ?: return
        updateSession(session.copy(hostInitiative = initiative))
    }

    fun setMemberInitiative(modelId: String, initiative: String) {
        val s = _state.value
        val session = s.session?.takeIf { it.active } ?: return
        updateSession(
            session.copy(
                members = session.members.map { m ->
                    if (m.modelId == modelId) m.copy(initiative = initiative) else m
                }
            )
        )
    }

    fun endGroup() {
        val s = _state.value
        val session = s.session?.takeIf { it.active } ?: return
        if (s.roundActive) return
        val ended = session.copy(active = false, endedAt = System.currentTimeMillis())
        repository.save(s.conversationId, ModelGroupState(session = ended))
        _state.update { it.copy(session = ended, messages = emptyList(), error = null) }
        val cid = conversationId ?: return
        chatService.endGroupChat(cid, session.groupId)
    }

    fun send(text: String) {
        val content = text.trim()
        val s = _state.value
        val session = s.session?.takeIf { it.active } ?: return
        if (content.isEmpty() || s.roundActive) return
        val cid = conversationId ?: return
        _state.update { it.copy(error = null) }
        chatService.sendGroupRound(cid, session.groupId, content)
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    override fun onCleared() {
        conversationId?.let { chatService.removeConversationReference(it) }
        super.onCleared()
    }
}
