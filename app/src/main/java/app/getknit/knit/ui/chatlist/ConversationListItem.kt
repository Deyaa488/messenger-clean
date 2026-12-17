package app.getknit.knit.ui.chatlist

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.getknit.knit.R
import app.getknit.knit.data.message.Conversations
import app.getknit.knit.translate.TranslateLang
import app.getknit.knit.ui.chat.deliveryIcon
import app.getknit.knit.ui.chat.deliveryLabel
import app.getknit.knit.ui.chat.resolve
import app.getknit.knit.ui.components.Avatar
import app.getknit.knit.ui.components.GroupAvatar
import app.getknit.knit.ui.components.PeerNameText
import app.getknit.knit.ui.components.RoomAvatar
import app.getknit.knit.ui.components.peerBadge
import app.getknit.knit.ui.icons.KnitIcons
import app.getknit.knit.ui.theme.KnitMotion
import app.getknit.knit.ui.translate.languageName
import app.getknit.knit.ui.util.compactTimeAgo
import app.getknit.knit.ui.util.relativeTimeLabels

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ConversationListItem(
    row: ConversationRow,
    now: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onDelete: (conversationId: String) -> Unit = {},
) {
    // Nearby and the Meshtastic room are cleared rather than removed: the history goes, Nearby's row stays,
    // and the Meshtastic row stays while a radio is bound. A commons is left from its relay row, so it gets a
    // plain tap with no long-press menu.
    val isNearby = row.id == Conversations.NEARBY
    val deletable = !row.isRoom || row.isBridged || isNearby
    var menuOpen by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    val clickModifier =
        if (deletable) {
            Modifier.combinedClickable(onClick = onClick, onLongClick = { menuOpen = true })
        } else {
            Modifier.clickable(onClick = onClick)
        }

    val preview =
        row.draft?.let { stringResource(R.string.chat_list_draft_preview, it) }
            ?: row.lastPreview
            ?: stringResource(R.string.chat_list_empty_preview)
    val spokenTime =
        row.lastMessageAt?.let {
            DateUtils.getRelativeTimeSpanString(it, now, DateUtils.MINUTE_IN_MILLIS).toString()
        }
    val spokenUnread =
        if (row.unreadCount > 0) {
            pluralStringResource(R.plurals.chat_list_unread_count, row.unreadCount, row.unreadCount)
        } else {
            null
        }
    val spokenStatus =
        row.lastStatus?.let { deliveryLabel(it, row.lastDeliveredVia, mine = true).resolve() }
    val mark = row.previewMark?.takeIf { row.draft == null }
    val spokenMark =
        (mark as? PreviewMark.Translated)?.let {
            stringResource(
                R.string.translate_label,
                languageName(TranslateLang(it.from)),
            )
        }
    val rowDescription =
        listOfNotNull(row.title, spokenMark, preview, spokenTime, spokenStatus, spokenUnread).joinToString(", ")
    val deleteLabel = stringResource(R.string.chat_list_delete_action)

    Box(modifier = modifier) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(clickModifier)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .clearAndSetSemantics {
                        testTag = "chat_row_${row.id}"
                        contentDescription = rowDescription
                        role = Role.Button
                        onClick {
                            onClick()
                            true
                        }
                        if (deletable) {
                            customActions =
                                listOf(
                                    CustomAccessibilityAction(deleteLabel) {
                                        showConfirm = true
                                        true
                                    },
                                )
                        }
                    },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LeadingVisual(row)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                PeerNameText(
                    text = row.title,
                    discriminator = row.discriminator,
                    nodeId = row.id.takeIf { !row.isGroup && !row.isRoom },
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (mark != null) {
                        Icon(
                            imageVector =
                                when (mark) {
                                    PreviewMark.Transfer -> KnitIcons.DirectTransfer
                                    is PreviewMark.Translated -> Icons.Filled.Translate
                                },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontStyle = if (row.draft != null) FontStyle.Italic else null,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    row.lastStatus?.let { status ->
                        val tickEnter = KnitMotion.enterPop()
                        val tickExit = KnitMotion.exitPop()
                        AnimatedContent(
                            targetState = deliveryIcon(status),
                            transitionSpec = { tickEnter togetherWith tickExit },
                            label = "chatListTick",
                        ) { icon ->
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    row.lastMessageAt?.let { sentAt ->
                        Text(
                            text = compactTimeAgo(sentAt, now, labels = relativeTimeLabels()),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                AnimatedVisibility(
                    visible = row.unreadCount > 0,
                    enter = KnitMotion.enterPop(),
                    exit = KnitMotion.exitPop(),
                ) {
                    Column(horizontalAlignment = Alignment.End) {
                        Spacer(Modifier.height(4.dp))
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) {
                            Text(
                                text = row.unreadCount.toString(),
                                modifier = Modifier.animateContentSize(KnitMotion.fastSpatial()),
                            )
                        }
                    }
                }
            }
        }
        if (deletable) {
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.chat_list_delete_action),
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = {
                        menuOpen = false
                        showConfirm = true
                    },
                )
            }
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = {
                Text(
                    stringResource(
                        if (isNearby) R.string.chat_list_clear_nearby_confirm_title else R.string.chat_list_delete_confirm_title,
                    ),
                )
            },
            text = {
                Text(
                    stringResource(
                        if (isNearby) R.string.chat_list_clear_nearby_confirm_body else R.string.chat_list_delete_confirm_body,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(row.id)
                    showConfirm = false
                }) {
                    Text(
                        text = stringResource(R.string.chat_list_delete_action),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}

/**
 * The circular leading glyph: the knit logo for the room, a [GroupAvatar] (the photo, else the members'
 * cluster) for a group, an [Avatar] for a DM.
 */
@Composable
private fun LeadingVisual(row: ConversationRow) {
    val size = 52.dp
    when {
        row.isRoom -> {
            RoomAvatar(size = size)
        }

        row.isGroup -> {
            GroupAvatar(photoHash = row.avatarHash, groupId = row.id, faces = row.faces, size = size)
        }

        else -> {
            Avatar(avatarHash = row.avatarHash, name = row.title, nodeId = row.id, size = size, badge = peerBadge(row.id))
        }
    }
}
