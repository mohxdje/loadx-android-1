package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Badge
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.ChatMessageDeliveryStatus
import com.example.core.model.Conversation
import com.example.core.model.ConversationContextType
import com.example.core.model.ConversationListFilter
import com.example.core.model.ConversationStatus
import com.example.core.model.ResolvedChatMessageItem
import com.example.data.StreamResult
import com.example.domain.MessagingLogic
import com.example.ui.screens.driver.DriverEmptyCard
import com.example.ui.screens.driver.DriverErrorCard
import com.example.ui.screens.driver.DriverLoadingCard
import com.example.ui.screens.driver.DriverStatusBadge
import com.example.ui.screens.driver.formatTimestampShort
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessagingHubScreen(
    currentUid: String,
    conversationsStream: StreamResult<Conversation>,
    allConversations: List<Conversation>,
    activeConversationId: String?,
    messages: List<ResolvedChatMessageItem>,
    messagesLoadState: StreamResult<*>,
    hasMoreOlderMessages: Boolean,
    isLoadingOlderMessages: Boolean,
    canReturnToPreviousSection: Boolean = false,
    sectionTestTag: String,
    onOpenConversation: (String) -> Unit,
    onCloseConversation: () -> Unit,
    onReturnToPreviousSection: () -> Unit = {},
    onSendMessage: (Conversation, String) -> Unit,
    onRetryMessage: (Conversation, String) -> Unit,
    onDiscardFailedMessage: (String) -> Unit,
    onLoadOlderMessages: (Conversation) -> Unit,
    onToggleArchive: (Conversation, ConversationStatus) -> Unit
) {
    val activeConv = remember(allConversations, activeConversationId) {
        allConversations.firstOrNull { it.id == activeConversationId }
    }

    if (activeConv != null) {
        BackHandler { onCloseConversation() }
        ConversationDetailScreen(
            currentUid = currentUid,
            conversation = activeConv,
            messages = messages,
            messagesLoadState = messagesLoadState,
            hasMoreOlderMessages = hasMoreOlderMessages,
            isLoadingOlderMessages = isLoadingOlderMessages,
            canReturnToPreviousSection = canReturnToPreviousSection,
            onBack = onCloseConversation,
            onReturnToPreviousSection = onReturnToPreviousSection,
            onSend = { text -> onSendMessage(activeConv, text) },
            onRetry = { clientMessageId -> onRetryMessage(activeConv, clientMessageId) },
            onDiscardFailed = onDiscardFailedMessage,
            onLoadOlder = { onLoadOlderMessages(activeConv) },
            onToggleArchive = {
                val nextStatus = if (activeConv.resolvedStatus() == ConversationStatus.ARCHIVED) {
                    ConversationStatus.OPEN
                } else {
                    ConversationStatus.ARCHIVED
                }
                onToggleArchive(activeConv, nextStatus)
            }
        )
        return
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf(ConversationListFilter.ALL) }

    val openCount = remember(allConversations) {
        allConversations.count { it.resolvedStatus() != ConversationStatus.ARCHIVED }
    }
    val unreadThreadsCount = remember(allConversations, currentUid) {
        allConversations.count {
            it.resolvedStatus() != ConversationStatus.ARCHIVED && it.unreadCountFor(currentUid) > 0
        }
    }
    val archivedCount = remember(allConversations) {
        allConversations.count { it.resolvedStatus() == ConversationStatus.ARCHIVED }
    }

    val filteredConversations = remember(allConversations, currentUid, searchQuery, selectedFilter) {
        MessagingLogic.filterConversations(
            conversations = allConversations,
            currentUid = currentUid,
            query = searchQuery,
            filter = selectedFilter
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag(sectionTestTag),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.driver_messages_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                val totalUnread = MessagingLogic.computeTotalUnreadCount(allConversations, currentUid)
                if (totalUnread > 0) {
                    Badge(containerColor = MaterialTheme.colorScheme.error) {
                        Text(
                            text = totalUnread.toString(),
                            color = MaterialTheme.colorScheme.onError,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.msg_search_placeholder)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("messaging_search_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedFilter == ConversationListFilter.ALL,
                        onClick = { selectedFilter = ConversationListFilter.ALL },
                        label = { Text(stringResource(R.string.msg_filter_all, openCount)) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("msg_filter_all")
                    )
                    FilterChip(
                        selected = selectedFilter == ConversationListFilter.UNREAD,
                        onClick = { selectedFilter = ConversationListFilter.UNREAD },
                        label = { Text(stringResource(R.string.msg_filter_unread, unreadThreadsCount)) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("msg_filter_unread")
                    )
                    FilterChip(
                        selected = selectedFilter == ConversationListFilter.ARCHIVED,
                        onClick = { selectedFilter = ConversationListFilter.ARCHIVED },
                        label = { Text(stringResource(R.string.msg_filter_archived, archivedCount)) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("msg_filter_archived")
                    )
                }
            }
        }

        when (conversationsStream) {
            StreamResult.Loading -> item { DriverLoadingCard() }
            is StreamResult.Error -> item { DriverErrorCard(conversationsStream.message) }
            is StreamResult.Data -> {
                if (allConversations.isEmpty()) {
                    item { DriverEmptyCard(stringResource(R.string.driver_messages_empty)) }
                } else if (filteredConversations.isEmpty()) {
                    item { DriverEmptyCard(stringResource(R.string.msg_no_filtered_results)) }
                } else {
                    items(filteredConversations, key = { it.id }) { conv ->
                        ConversationThreadCard(
                            currentUid = currentUid,
                            conversation = conv,
                            onClick = { onOpenConversation(conv.id) },
                            onToggleArchive = {
                                val next = if (conv.resolvedStatus() == ConversationStatus.ARCHIVED) {
                                    ConversationStatus.OPEN
                                } else {
                                    ConversationStatus.ARCHIVED
                                }
                                onToggleArchive(conv, next)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationThreadCard(
    currentUid: String,
    conversation: Conversation,
    onClick: () -> Unit,
    onToggleArchive: () -> Unit
) {
    val unreadCount = conversation.unreadCountFor(currentUid)
    val isUnread = unreadCount > 0
    val isArchived = conversation.resolvedStatus() == ConversationStatus.ARCHIVED
    val partnerName = conversation.otherParticipantName(currentUid)
    val contextLabel = conversation.resolvedContextType().localizedLabel()
    val preview = when {
        conversation.lastMessageText.isBlank() -> stringResource(R.string.msg_no_messages_yet)
        conversation.lastSenderUid == currentUid ->
            stringResource(R.string.msg_you_prefix, conversation.lastMessageText)
        else -> conversation.lastMessageText
    }
    val timeLabel = formatTimestampShort(conversation.resolvedLastTimestamp())

    ElevatedCard(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (isUnread) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("conversation_card_${conversation.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (isUnread) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                modifier = Modifier.size(46.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChatBubbleOutline,
                    contentDescription = null,
                    tint = if (isUnread) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.padding(11.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = partnerName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isUnread) FontWeight.ExtraBold else FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (timeLabel != "—") {
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isUnread) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DriverStatusBadge(
                        label = contextLabel,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    if (conversation.routeSummary.isNotBlank()) {
                        Text(
                            text = conversation.routeSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }

                if (conversation.contextTitle.isNotBlank()) {
                    Text(
                        text = conversation.contextTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isUnread) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isUnread) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (unreadCount > 0) {
                        Spacer(Modifier.width(8.dp))
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("conv_unread_badge_${conversation.id}")
                        ) {
                            Text(
                                text = unreadCount.toString(),
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = onToggleArchive,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("conv_archive_btn_${conversation.id}")
            ) {
                Icon(
                    imageVector = if (isArchived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                    contentDescription = stringResource(
                        if (isArchived) R.string.msg_reopen_action else R.string.msg_archive_action
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun ConversationDetailScreen(
    currentUid: String,
    conversation: Conversation,
    messages: List<ResolvedChatMessageItem>,
    messagesLoadState: StreamResult<*>,
    hasMoreOlderMessages: Boolean,
    isLoadingOlderMessages: Boolean,
    canReturnToPreviousSection: Boolean,
    onBack: () -> Unit,
    onReturnToPreviousSection: () -> Unit,
    onSend: (String) -> Unit,
    onRetry: (String) -> Unit,
    onDiscardFailed: (String) -> Unit,
    onLoadOlder: () -> Unit,
    onToggleArchive: () -> Unit
) {
    var draft by rememberSaveable(conversation.id) { mutableStateOf("") }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val partnerName = conversation.otherParticipantName(currentUid)
    val isArchived = conversation.resolvedStatus() == ConversationStatus.ARCHIVED

    val isNearBottom by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            if (total == 0) true
            else {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible >= total - 3
            }
        }
    }

    var previousCount by remember(conversation.id) { mutableStateOf(0) }
    LaunchedEffect(conversation.id, messages.size) {
        val lastMessage = messages.lastOrNull()
        val shouldScroll = when {
            messages.isEmpty() -> false
            previousCount == 0 -> true
            messages.size > previousCount && (isNearBottom || lastMessage?.message?.senderUid == currentUid) -> true
            else -> false
        }
        if (shouldScroll) {
            listState.scrollToItem((messages.size - 1).coerceAtLeast(0))
        }
        previousCount = messages.size
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .testTag("conversation_detail_screen")
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("chat_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back_button)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = partnerName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DriverStatusBadge(
                                label = conversation.resolvedContextType().localizedLabel(),
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                            if (conversation.routeSummary.isNotBlank()) {
                                Text(
                                    text = conversation.routeSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (conversation.contextTitle.isNotBlank()) {
                            Text(
                                text = conversation.contextTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleArchive,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("chat_archive_toggle_btn")
                    ) {
                        Icon(
                            imageVector = if (isArchived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                            contentDescription = stringResource(
                                if (isArchived) R.string.msg_reopen_action else R.string.msg_archive_action
                            )
                        )
                    }
                }
                if (canReturnToPreviousSection) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onReturnToPreviousSection,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("chat_return_to_context_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.msg_return_to_context))
                        }
                    }
                }
                HorizontalDivider()
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("chat_messages_list"),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hasMoreOlderMessages || isLoadingOlderMessages) {
                    item(key = "load_older_header") {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            OutlinedButton(
                                onClick = onLoadOlder,
                                enabled = !isLoadingOlderMessages,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("chat_load_older_btn")
                            ) {
                                if (isLoadingOlderMessages) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.msg_loading_older))
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.ExpandLess,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.msg_load_older))
                                }
                            }
                        }
                    }
                } else if (messages.isNotEmpty()) {
                    item(key = "chat_start_banner") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.msg_beginning_of_chat),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                when (messagesLoadState) {
                    StreamResult.Loading -> {
                        if (messages.isEmpty()) {
                            item(key = "loading_state") { DriverLoadingCard() }
                        }
                    }
                    is StreamResult.Error -> {
                        item(key = "error_state") { DriverErrorCard(messagesLoadState.message) }
                    }
                    is StreamResult.Data -> Unit
                }

                if (messages.isEmpty() && messagesLoadState is StreamResult.Data) {
                    item(key = "empty_state") {
                        DriverEmptyCard(stringResource(R.string.msg_no_messages_yet))
                    }
                } else {
                    items(messages, key = { it.stableKey }) { item ->
                        MessageBubbleRow(
                            item = item,
                            isMine = item.message.senderUid == currentUid,
                            onRetry = { onRetry(item.message.clientMessageId.ifBlank { item.stableKey }) },
                            onDiscardFailed = { onDiscardFailed(item.message.clientMessageId.ifBlank { item.stableKey }) }
                        )
                    }
                }
            }

            if (!isNearBottom && messages.isNotEmpty()) {
                SmallFloatingActionButton(
                    onClick = {
                        scope.launch {
                            listState.animateScrollToItem((messages.size - 1).coerceAtLeast(0))
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(14.dp)
                        .testTag("chat_jump_latest_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowDownward,
                        contentDescription = stringResource(R.string.msg_jump_to_latest)
                    )
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { next ->
                            if (next.length <= MessagingLogic.MAX_MESSAGE_LENGTH) {
                                draft = next
                            }
                        },
                        placeholder = { Text(stringResource(R.string.driver_type_message)) },
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                val trimmed = draft.trim()
                                if (trimmed.isNotBlank()) {
                                    onSend(trimmed)
                                    draft = ""
                                }
                            }
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input")
                    )
                    FilledIconButton(
                        onClick = {
                            val trimmed = draft.trim()
                            if (trimmed.isNotBlank()) {
                                onSend(trimmed)
                                draft = ""
                            }
                        },
                        enabled = draft.isNotBlank(),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("chat_send_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.driver_send_message)
                        )
                    }
                }
                if (draft.length >= 750) {
                    Text(
                        text = stringResource(
                            R.string.msg_char_limit_format,
                            draft.length,
                            MessagingLogic.MAX_MESSAGE_LENGTH
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (draft.length >= MessagingLogic.MAX_MESSAGE_LENGTH) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageBubbleRow(
    item: ResolvedChatMessageItem,
    isMine: Boolean,
    onRetry: () -> Unit,
    onDiscardFailed: () -> Unit
) {
    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isMine) 18.dp else 4.dp,
        bottomEnd = if (isMine) 4.dp else 18.dp
    )
    val bubbleColor = when {
        item.isFailed -> MaterialTheme.colorScheme.errorContainer
        isMine -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val textColor = when {
        item.isFailed -> MaterialTheme.colorScheme.onErrorContainer
        isMine -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("msg_bubble_${item.stableKey}"),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Column(
            horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Surface(
                shape = bubbleShape,
                color = bubbleColor,
                border = if (item.isFailed) {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                } else {
                    null
                }
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!isMine && item.message.senderName.isNotBlank()) {
                        Text(
                            text = item.message.senderName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = item.message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = textColor
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatTimestampShort(item.message.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = textColor.copy(alpha = 0.78f)
                        )
                        if (isMine) {
                            when (item.deliveryStatus) {
                                ChatMessageDeliveryStatus.SENDING -> {
                                    Icon(
                                        imageVector = Icons.Rounded.Schedule,
                                        contentDescription = stringResource(R.string.msg_status_sending),
                                        tint = textColor.copy(alpha = 0.8f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                ChatMessageDeliveryStatus.SENT -> {
                                    Icon(
                                        imageVector = Icons.Rounded.Done,
                                        contentDescription = stringResource(R.string.msg_status_sent),
                                        tint = textColor.copy(alpha = 0.85f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                ChatMessageDeliveryStatus.READ -> {
                                    Icon(
                                        imageVector = Icons.Rounded.DoneAll,
                                        contentDescription = stringResource(R.string.msg_status_read),
                                        tint = Color(0xFF80CBC4),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                ChatMessageDeliveryStatus.FAILED -> {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = stringResource(R.string.msg_status_failed),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (item.isFailed) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.msg_status_failed),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(
                        onClick = onRetry,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("retry_msg_${item.stableKey}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.msg_retry_send))
                    }
                    TextButton(
                        onClick = onDiscardFailed,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.msg_discard_failed))
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationContextType.localizedLabel(): String = when (this) {
    ConversationContextType.CARGO_REQUEST -> stringResource(R.string.msg_ctx_cargo)
    ConversationContextType.BOOKING -> stringResource(R.string.msg_ctx_booking)
    ConversationContextType.OFFER -> stringResource(R.string.msg_ctx_offer)
    ConversationContextType.SHIPMENT -> stringResource(R.string.msg_ctx_shipment)
    ConversationContextType.GENERAL -> stringResource(R.string.msg_ctx_general)
}
