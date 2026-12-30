package app.getknit.knit.ui.newchat

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import org.koin.androidx.compose.koinViewModel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

@Composable
fun NewChatRoute(
    onBack: () -> Unit,
    onSelectContact: (String) -> Unit,
    onAddFriendQr: () -> Unit,
    onGroupCreated: (String) -> Unit,
    viewModel: NewChatViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    NewChatScreen(
        state = state,
        isDark = state.isDark,
        isAmoled = state.isAmoled,
        isLiquidGlass = state.isLiquidGlass,
        isEnglish = state.isEnglish,
        onBack = onBack,
        onSelectContact = onSelectContact,
        onAddFriendQr = onAddFriendQr,
        onCreateGroup = { memberIds, groupName ->
            viewModel.createGroup(memberIds, groupName, onCreated = onGroupCreated)
        },
    )
}

@Composable
fun NewChatScreen(
    state: NewChatUiState,
    isDark: Boolean,
    isAmoled: Boolean,
    isLiquidGlass: Boolean,
    isEnglish: Boolean,
    initialMode: NewChatMode = NewChatMode.NEW_CHAT,
    onBack: () -> Unit,
    onSelectContact: (String) -> Unit,
    onAddFriendQr: () -> Unit,
    onCreateGroup: (memberIds: List<String>, groupName: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = rememberNewChatPalette(isDark = isDark, isAmoled = isAmoled, isLiquidGlass = isLiquidGlass)
    var mode by remember(initialMode) { mutableStateOf(initialMode) }
    var searchQuery by remember { mutableStateOf("") }
    var groupName by remember { mutableStateOf("") }
    var selectedMemberIds by remember { mutableStateOf<List<String>>(emptyList()) }

    BackHandler {
        if (mode == NewChatMode.CREATE_GROUP) {
            mode = NewChatMode.NEW_CHAT
            searchQuery = ""
        } else {
            onBack()
        }
    }

    val filteredContacts =
        remember(state.contacts, searchQuery, mode) {
            filterNewChatContacts(
                contacts = state.contacts,
                query = searchQuery,
                excludeNearby = mode == NewChatMode.CREATE_GROUP,
            )
        }

    val selectedRows =
        remember(state.contacts, selectedMemberIds) {
            val byId = state.contacts.associateBy { it.nodeId }
            selectedMemberIds.mapNotNull { byId[it] }
        }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(palette.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
    ) {
        NewChatTopBar(
            palette = palette,
            mode = mode,
            isEnglish = isEnglish,
            onlineCount = state.onlineCount,
            selectedCount = selectedMemberIds.size,
            onBack = {
                if (mode == NewChatMode.CREATE_GROUP) {
                    mode = NewChatMode.NEW_CHAT
                    searchQuery = ""
                } else {
                    onBack()
                }
            },
        )

        AnimatedContent(
            targetState = mode,
            transitionSpec = {
                fadeIn(tween(180)) togetherWith fadeOut(tween(140))
            },
            label = "newChatModeTransition",
            modifier = Modifier.weight(1f),
        ) { activeMode ->
            Column(modifier = Modifier.fillMaxSize()) {
                if (activeMode == NewChatMode.CREATE_GROUP) {
                    GroupNameInputCard(
                        palette = palette,
                        groupName = groupName,
                        isEnglish = isEnglish,
                        onGroupNameChange = { groupName = it.take(MAX_GROUP_NAME_LENGTH) },
                    )

                    AnimatedVisibility(visible = selectedRows.isNotEmpty()) {
                        SelectedMembersStrip(
                            palette = palette,
                            selected = selectedRows,
                            onRemove = { id ->
                                selectedMemberIds = toggleGroupMemberSelection(selectedMemberIds, id)
                            },
                        )
                    }
                } else {
                    QuickActionCardsRow(
                        palette = palette,
                        isEnglish = isEnglish,
                        onAddFriendQr = onAddFriendQr,
                        onOpenCreateGroup = {
                            mode = NewChatMode.CREATE_GROUP
                            searchQuery = ""
                        },
                    )
                }

                NewChatSearchField(
                    palette = palette,
                    query = searchQuery,
                    placeholder =
                        if (activeMode == NewChatMode.CREATE_GROUP) {
                            if (isEnglish) "Search members to add..." else "ابحث عن أعضاء لإضافتهم..."
                        } else {
                            if (isEnglish) "Search contacts or nearby devices..." else "بحث في جهات الاتصال والأجهزة..."
                        },
                    onQueryChange = { searchQuery = it },
                )

                val sectionLabel =
                    if (activeMode == NewChatMode.CREATE_GROUP) {
                        if (isEnglish) "Select members (up to $MAX_GROUP_SELECTED_MEMBERS)" else "اختر الأعضاء (حتى $MAX_GROUP_SELECTED_MEMBERS)"
                    } else {
                        if (isEnglish) "Contacts & Nearby" else "جهات الاتصال والأجهزة المتصلة"
                    }
                Text(
                    text = sectionLabel,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )

                if (filteredContacts.isEmpty()) {
                    NewChatEmptyState(
                        palette = palette,
                        isEnglish = isEnglish,
                        hasQuery = searchQuery.isNotBlank(),
                        onAddFriendQr = onAddFriendQr,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(filteredContacts, key = { it.nodeId }) { contact ->
                            val isSelected = contact.nodeId in selectedMemberIds
                            val limitReached =
                                activeMode == NewChatMode.CREATE_GROUP &&
                                    !isSelected &&
                                    selectedMemberIds.size >= MAX_GROUP_SELECTED_MEMBERS
                            NewChatContactItem(
                                contact = contact,
                                palette = palette,
                                isEnglish = isEnglish,
                                selectable = activeMode == NewChatMode.CREATE_GROUP,
                                selected = isSelected,
                                enabled = !limitReached,
                                onClick = {
                                    if (activeMode == NewChatMode.CREATE_GROUP) {
                                        selectedMemberIds = toggleGroupMemberSelection(selectedMemberIds, contact.nodeId)
                                    } else {
                                        onSelectContact(contact.nodeId)
                                    }
                                },
                            )
                        }
                        item { Spacer(Modifier.height(12.dp)) }
                    }
                }

                if (activeMode == NewChatMode.CREATE_GROUP) {
                    val canSubmit = canCreateEncryptedGroup(selectedMemberIds) && !state.isCreatingGroup
                    Surface(
                        color = palette.headerBackground,
                        tonalElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .border(width = 0.5.dp, color = palette.divider)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Button(
                                onClick = {
                                    if (canSubmit) {
                                        onCreateGroup(selectedMemberIds, normalizeGroupName(groupName))
                                    }
                                },
                                enabled = canSubmit,
                                shape = RoundedCornerShape(16.dp),
                                colors =
                                    ButtonDefaults.buttonColors(
                                        containerColor = palette.accent,
                                        contentColor = Color.White,
                                        disabledContainerColor = palette.surface2,
                                        disabledContentColor = palette.textTertiary,
                                    ),
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .height(50.dp),
                            ) {
                                if (state.isCreatingGroup) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(
                                    text =
                                        if (isEnglish) {
                                            if (selectedMemberIds.isEmpty()) "Create Encrypted Group" else "Create Encrypted Group (${selectedMemberIds.size})"
                                        } else {
                                            if (selectedMemberIds.isEmpty()) "إنشاء المجموعة المشفرة" else "إنشاء المجموعة المشفرة (${selectedMemberIds.size})"
                                        },
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NewChatTopBar(
    palette: NewChatPalette,
    mode: NewChatMode,
    isEnglish: Boolean,
    onlineCount: Int,
    selectedCount: Int,
    onBack: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(palette.pillBackground)
                    .border(1.dp, palette.pillBorder, CircleShape)
                    .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = if (isEnglish) "Back" else "رجوع",
                tint = palette.textPrimary,
                modifier = Modifier.size(20.dp),
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text =
                    when (mode) {
                        NewChatMode.NEW_CHAT -> if (isEnglish) "New Chat" else "محادثة جديدة"
                        NewChatMode.CREATE_GROUP -> if (isEnglish) "Encrypted Group" else "إنشاء مجموعة مشفرة"
                    },
                color = palette.textPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text =
                    when (mode) {
                        NewChatMode.NEW_CHAT ->
                            if (isEnglish) "End-to-end encrypted direct & group chats" else "محادثات مباشرة ومجموعات مشفرة بالكامل"
                        NewChatMode.CREATE_GROUP ->
                            if (isEnglish) "Private peer-to-peer group (max $MAX_GROUP_SELECTED_MEMBERS)" else "مجموعة محلية مشفرة (حتى $MAX_GROUP_SELECTED_MEMBERS أعضاء)"
                    },
                color = palette.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (mode == NewChatMode.CREATE_GROUP) palette.accentContainer else palette.pillBackground,
            border = BorderStroke(1.dp, if (mode == NewChatMode.CREATE_GROUP) palette.accent.copy(alpha = 0.4f) else palette.pillBorder),
        ) {
            Text(
                text =
                    if (mode == NewChatMode.CREATE_GROUP) {
                        "$selectedCount / $MAX_GROUP_SELECTED_MEMBERS"
                    } else {
                        if (isEnglish) "$onlineCount online" else "$onlineCount متصل"
                    },
                color = if (mode == NewChatMode.CREATE_GROUP) palette.accent else palette.green,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
private fun QuickActionCardsRow(
    palette: NewChatPalette,
    isEnglish: Boolean,
    onAddFriendQr: () -> Unit,
    onOpenCreateGroup: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        QuickActionTile(
            palette = palette,
            icon = Icons.Rounded.QrCodeScanner,
            iconTint = palette.accent,
            title = if (isEnglish) "Add Friend" else "إضافة صديق",
            subtitle = if (isEnglish) "QR code or link" else "عبر QR أو رابط",
            onClick = onAddFriendQr,
            modifier = Modifier.weight(1f),
        )
        QuickActionTile(
            palette = palette,
            icon = Icons.Rounded.GroupAdd,
            iconTint = palette.green,
            title = if (isEnglish) "Encrypted Group" else "مجموعة مشفرة",
            subtitle = if (isEnglish) "Up to $MAX_GROUP_SELECTED_MEMBERS peers" else "حتى $MAX_GROUP_SELECTED_MEMBERS أجهزة",
            onClick = onOpenCreateGroup,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun QuickActionTile(
    palette: NewChatPalette,
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.pillBorder),
        modifier =
            modifier
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(19.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun GroupNameInputCard(
    palette: NewChatPalette,
    groupName: String,
    isEnglish: Boolean,
    onGroupNameChange: (String) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.pillBorder),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(palette.accentContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.GroupAdd,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                if (groupName.isEmpty()) {
                    Text(
                        text = if (isEnglish) "Group name (optional)" else "اسم المجموعة (اختياري)",
                        color = palette.textTertiary,
                        fontSize = 15.sp,
                    )
                }
                BasicTextField(
                    value = groupName,
                    onValueChange = onGroupNameChange,
                    singleLine = true,
                    textStyle =
                        TextStyle(
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(
                text = "${groupName.length}/$MAX_GROUP_NAME_LENGTH",
                color = palette.textTertiary,
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun SelectedMembersStrip(
    palette: NewChatPalette,
    selected: List<NewChatContactRow>,
    onRemove: (String) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(selected, key = { it.nodeId }) { member ->
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.accentContainer,
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.35f)),
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onRemove(member.nodeId) },
            ) {
                Row(
                    modifier = Modifier.padding(start = 6.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    NewChatAvatar(
                        name = member.name,
                        avatar = member.avatar,
                        size = 22.dp,
                    )
                    Text(
                        text = member.name,
                        color = palette.textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun NewChatSearchField(
    palette: NewChatPalette,
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.pillBackground)
                .border(1.dp, palette.pillBorder, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = palette.textTertiary,
            modifier = Modifier.size(18.dp),
        )
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    color = palette.textTertiary,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle =
                    TextStyle(
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                    ),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = null,
                tint = palette.textSecondary,
                modifier =
                    Modifier
                        .size(18.dp)
                        .clickable { onQueryChange("") },
            )
        }
    }
}

@Composable
private fun NewChatContactItem(
    contact: NewChatContactRow,
    palette: NewChatPalette,
    isEnglish: Boolean,
    selectable: Boolean,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val rowBg = if (selected) palette.activeRowBg else palette.surface
    val rowBorder = if (selected) palette.activeRowBorder else palette.pillBorder.copy(alpha = 0.6f)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = rowBg,
        border = BorderStroke(1.dp, rowBorder),
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(modifier = Modifier.size(44.dp)) {
                NewChatAvatar(
                    name = contact.name,
                    avatar = contact.avatar,
                    size = 44.dp,
                )
                if (contact.online) {
                    Box(
                        modifier =
                            Modifier
                                .size(12.dp)
                                .align(Alignment.BottomEnd)
                                .clip(CircleShape)
                                .background(palette.green)
                                .border(2.dp, rowBg, CircleShape),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = contact.name,
                        color = if (enabled) palette.textPrimary else palette.textTertiary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (contact.verified) {
                        UserVerifiedBadgeIcon(size = 16.dp)
                    }
                }
                val subtitle =
                    contact.status.ifBlank {
                        if (contact.online) {
                            if (isEnglish) "Online nearby" else "متصل الآن"
                        } else {
                            if (isEnglish) "Saved contact" else "جهة اتصال محفوظة"
                        }
                    }
                Text(
                    text = subtitle,
                    color = if (contact.online) palette.green else palette.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (selectable) {
                Box(
                    modifier =
                        Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (selected) palette.accent else Color.Transparent)
                            .border(
                                width = 1.5.dp,
                                color = if (selected) palette.accent else palette.textTertiary.copy(alpha = 0.6f),
                                shape = CircleShape,
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NewChatEmptyState(
    palette: NewChatPalette,
    isEnglish: Boolean,
    hasQuery: Boolean,
    onAddFriendQr: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(palette.accentContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (hasQuery) Icons.Rounded.Search else Icons.Rounded.PersonAdd,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text =
                if (hasQuery) {
                    if (isEnglish) "No matching contacts" else "لا توجد نتائج مطابقة"
                } else {
                    if (isEnglish) "No contacts yet" else "لا توجد جهات اتصال بعد"
                },
            color = palette.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text =
                if (hasQuery) {
                    if (isEnglish) "Try a different name or clear the search." else "جرّب اسماً آخر أو امسح البحث."
                } else {
                    if (isEnglish) "Add a friend via QR code or invite link to start chatting." else "أضف صديقاً عبر رمز QR أو رابط الدعوة لبدء المحادثة."
                },
            color = palette.textSecondary,
            fontSize = 13.sp,
        )
        if (!hasQuery) {
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onAddFriendQr,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White),
            ) {
                Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isEnglish) "Add Friend (QR / Link)" else "إضافة صديق (QR / رابط)")
            }
        }
    }
}

@Composable
private fun NewChatAvatar(
    name: String,
    avatar: String?,
    size: Dp,
) {
    val bitmap =
        remember(avatar) {
            if (avatar.isNullOrBlank()) {
                null
            } else {
                runCatching {
                    val clean = avatar.substringAfter("base64,", avatar)
                    val bytes = Base64.decode(clean, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }.getOrNull()
            }
        }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier
                    .size(size)
                    .clip(CircleShape),
        )
    } else {
        val huePalette =
            remember(name) {
                val options =
                    listOf(
                        listOf(Color(0xFF2563EB), Color(0xFF38BDF8)),
                        listOf(Color(0xFF059669), Color(0xFF34D399)),
                        listOf(Color(0xFF7C3AED), Color(0xFFA78BFA)),
                        listOf(Color(0xFFD97706), Color(0xFFFBBF24)),
                        listOf(Color(0xFFDB2777), Color(0xFFF472B6)),
                    )
                options[abs(name.hashCode()) % options.size]
            }
        val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
        Box(
            modifier =
                Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(huePalette)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initial,
                color = Color.White,
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
