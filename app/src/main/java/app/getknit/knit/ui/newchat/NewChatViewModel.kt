package app.getknit.knit.ui.newchat

import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.getknit.knit.data.BlobRepository
import app.getknit.knit.data.CommunityModerationEngine
import app.getknit.knit.data.message.Conversations
import app.getknit.knit.data.DevCosmeticsCodec
import app.getknit.knit.data.group.GroupEntity
import app.getknit.knit.data.group.GroupMembersStore
import app.getknit.knit.data.GroupRepository
import app.getknit.knit.identity.Identity
import app.getknit.knit.data.MessageRepository
import app.getknit.knit.data.PeerRepository
import app.getknit.knit.data.message.StatusNotices
import app.getknit.knit.data.settings.AppUiPrefsStore
import app.getknit.knit.data.settings.SettingsStore
import app.getknit.knit.data.group.toGroupInfo
import app.getknit.knit.mesh.MeshController
import app.getknit.knit.ui.theme.AppLocaleManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "NewChatViewModel"

class NewChatViewModel(
    private val context: Context,
    private val identity: Identity,
    private val peerRepository: PeerRepository,
    private val groupRepository: GroupRepository,
    private val messageRepository: MessageRepository,
    private val meshController: MeshController,
    private val blobs: BlobRepository,
    private val settingsStore: SettingsStore,
    private val appUiPrefsStore: AppUiPrefsStore,
) : ViewModel() {
    private val moderationEngine by lazy { CommunityModerationEngine.shared(context) }
    private val avatarCache = ConcurrentHashMap<String, String>()
    private val _isCreatingGroup = MutableStateFlow(false)
    private val _uiState = MutableStateFlow(NewChatUiState())
    val uiState: StateFlow<NewChatUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            combine(
                peerRepository.observeDirectory(),
                meshController.neighbors,
                moderationEngine.stateFlow,
                appUiPrefsStore.state,
                _isCreatingGroup,
            ) { dir, neighbors, _, prefs, creating ->
                val myId = identity.nodeId()
                val onlineIds = neighbors.map { it.nodeId }.toSet()
                val verifiedSet =
                    moderationEngine
                        .snapshot(includeAuditLog = false)
                        .verifiedUsers
                        .map { it.trim().lowercase() }
                        .toSet()

                val rows = mutableListOf<NewChatContactRow>()
                for (p in dir.peers) {
                    if (p.nodeId.isBlank() || p.nodeId == myId || p.nodeId.startsWith("g-")) continue
                    val label =
                        dir.label(p.nodeId).text.ifBlank {
                            p.name.takeIf { it.isNotBlank() } ?: p.nodeId.take(8)
                        }
                    val cleanStatus = DevCosmeticsCodec.decode(p.status).cleanText.trim()
                    rows.add(
                        NewChatContactRow(
                            nodeId = p.nodeId,
                            name = label,
                            status = cleanStatus,
                            avatar = loadAvatarB64(p.avatarHash),
                            online = p.nodeId in onlineIds,
                            verified = p.nodeId.trim().lowercase() in verifiedSet,
                            isNearby = p.nodeId == Conversations.NEARBY,
                        ),
                    )
                }
                rows.sortWith(
                    compareByDescending<NewChatContactRow> { it.online }
                        .thenBy { it.name.lowercase() },
                )

                NewChatUiState(
                    contacts = rows,
                    onlineCount = rows.count { it.online },
                    isCreatingGroup = creating,
                    isDark = prefs.isDark,
                    isAmoled = prefs.isDark && prefs.amoledMode,
                    isLiquidGlass = prefs.liquidGlass,
                    isEnglish = prefs.language == AppLocaleManager.LANG_EN,
                )
            }.collect { state ->
                _uiState.value = state
            }
        }
    }

    private suspend fun loadAvatarB64(hash: String?): String? {
        if (hash.isNullOrBlank()) return null
        avatarCache[hash]?.let { return it }
        val bytes = blobs.bytes(hash) ?: return null
        val encoded = "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        if (avatarCache.size > 120) avatarCache.clear()
        avatarCache[hash] = encoded
        return encoded
    }

    fun createGroup(
        memberIds: List<String>,
        groupName: String,
        onCreated: (String) -> Unit,
    ) {
        if (_isCreatingGroup.value) return
        val selectedIds =
            memberIds
                .map { it.trim() }
                .filter { it.isNotBlank() && it != Conversations.NEARBY && !it.startsWith("g-") }
                .distinct()
                .take(MAX_GROUP_SELECTED_MEMBERS)
        if (selectedIds.isEmpty()) return

        _isCreatingGroup.value = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val me = identity.nodeId()
                val members = (selectedIds + me).distinct().take(MAX_GROUP_SELECTED_MEMBERS + 1)
                val groupId = Conversations.groupIdFor(members)
                val existing = groupRepository.find(groupId)
                val now = System.currentTimeMillis()
                val cleanName = normalizeGroupName(groupName)

                val entity =
                    if (existing == null || existing.left) {
                        val created =
                            GroupEntity(
                                groupId = groupId,
                                name = cleanName,
                                members = GroupMembersStore.encode(members),
                                createdBy = me,
                                createdAt = now,
                                nameUpdatedAt = if (cleanName.isNotBlank()) now else 0L,
                                left = false,
                            )
                        groupRepository.upsert(created)
                        messageRepository.save(StatusNotices.groupCreated(groupId, me, now))
                        created
                    } else if (cleanName.isNotBlank() && existing.name != cleanName) {
                        val updated = existing.copy(name = cleanName, nameUpdatedAt = now)
                        groupRepository.upsert(updated)
                        messageRepository.save(StatusNotices.groupRenamed(groupId, me, cleanName, now))
                        updated
                    } else {
                        existing
                    }

                settingsStore.accept(groupId)
                meshController.mintGroupRoots()
                runCatching { meshController.sendGroupUpdate(entity.toGroupInfo()) }

                withContext(Dispatchers.Main) {
                    _isCreatingGroup.value = false
                    onCreated(groupId)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to create encrypted group", e)
                withContext(Dispatchers.Main) {
                    _isCreatingGroup.value = false
                }
            }
        }
    }
}
