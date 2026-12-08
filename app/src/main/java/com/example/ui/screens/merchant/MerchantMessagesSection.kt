package com.example.ui.screens.merchant

import androidx.compose.runtime.Composable
import com.example.core.model.Conversation
import com.example.core.model.ConversationStatus
import com.example.ui.components.MessagingHubScreen

@Composable
fun MerchantMessagesSection(
    currentMerchantUid: String,
    uiState: MerchantDashboardUiState,
    onOpenConversation: (String) -> Unit,
    onCloseConversation: () -> Unit,
    onReturnToPreviousSection: () -> Unit,
    onSendMessage: (Conversation, String) -> Unit,
    onRetryMessage: (Conversation, String) -> Unit,
    onDiscardFailedMessage: (String) -> Unit,
    onLoadOlderMessages: (Conversation) -> Unit,
    onToggleArchive: (Conversation, ConversationStatus) -> Unit
) {
    MessagingHubScreen(
        currentUid = currentMerchantUid,
        conversationsStream = uiState.conversations,
        allConversations = uiState.allConversations,
        activeConversationId = uiState.activeConversationId,
        messages = uiState.resolvedActiveMessages,
        messagesLoadState = uiState.activeMessages,
        hasMoreOlderMessages = uiState.hasMoreOlderMessages,
        isLoadingOlderMessages = uiState.isLoadingOlderMessages,
        canReturnToPreviousSection = uiState.previousSectionBeforeMessages != null,
        sectionTestTag = "merchant_messages_section",
        onOpenConversation = onOpenConversation,
        onCloseConversation = onCloseConversation,
        onReturnToPreviousSection = onReturnToPreviousSection,
        onSendMessage = onSendMessage,
        onRetryMessage = onRetryMessage,
        onDiscardFailedMessage = onDiscardFailedMessage,
        onLoadOlderMessages = onLoadOlderMessages,
        onToggleArchive = onToggleArchive
    )
}
