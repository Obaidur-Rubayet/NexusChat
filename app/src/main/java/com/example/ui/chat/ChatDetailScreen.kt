package com.example.ui.chat

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ChatRepository
import com.example.data.PresenceStatus
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.ui.components.AvatarDisplay
import com.example.ui.theme.BubbleIncomingDark
import com.example.ui.theme.BubbleOutgoing
import com.example.ui.theme.GlassActiveBorderBrush
import com.example.ui.theme.GlassBorderBrush
import com.example.ui.theme.GlassIncomingBubbleBrush
import com.example.ui.theme.GlassOutgoingBubbleBrush
import com.example.ui.theme.NexusBlue
import com.example.ui.theme.NexusCyan
import com.example.ui.theme.NexusPurple
import com.example.ui.theme.StatusOnline
import com.example.ui.theme.ambientGlassBackground
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatDetailScreen(
    conversation: Conversation,
    currentUserId: String,
    chatRepository: ChatRepository,
    onBackClick: () -> Unit,
    onMessageSent: ((String) -> Unit)? = null,
    isDarkTheme: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val conversationFlow = remember(conversation.id, chatRepository) {
        chatRepository.observeConversation(conversation.id)
    }
    val liveConversation by conversationFlow.collectAsStateWithLifecycle(initialValue = conversation)
    val activeConversation = liveConversation ?: conversation

    val messagesFlow = remember(conversation.id, chatRepository) {
        chatRepository.observeMessages(conversation.id)
    }
    val messages by messagesFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val typingFlow = remember(conversation.id, chatRepository) {
        chatRepository.observeTypingStatus(conversation.id)
    }
    val typingMap by typingFlow.collectAsStateWithLifecycle(initialValue = emptyMap())

    val myProfileFlow = remember(currentUserId, chatRepository) {
        chatRepository.observeUserProfile(currentUserId)
    }
    val myProfile by myProfileFlow.collectAsStateWithLifecycle(initialValue = null)

    val partnerUid = remember(activeConversation.id, activeConversation.memberUids, currentUserId, activeConversation.isGroupChat) {
        if (activeConversation.isGroupChat) {
            ""
        } else {
            activeConversation.memberUids.firstOrNull { it != currentUserId }
                ?: activeConversation.id.removePrefix("dm_").split("_").firstOrNull { it != currentUserId && it.isNotBlank() }
                ?: ""
        }
    }
    val otherGroupMemberUids = remember(activeConversation.memberUids, currentUserId, activeConversation.isGroupChat) {
        if (activeConversation.isGroupChat) {
            activeConversation.memberUids.filter { it != currentUserId }
        } else {
            emptyList()
        }
    }
    val partnerProfileFlow = remember(partnerUid, chatRepository) {
        chatRepository.observeUserProfile(partnerUid)
    }
    val partnerProfile by partnerProfileFlow.collectAsStateWithLifecycle(initialValue = null)

    val partnerPresenceFlow = remember(partnerUid, chatRepository) {
        chatRepository.observePresence(partnerUid)
    }
    val partnerPresence by partnerPresenceFlow.collectAsStateWithLifecycle(initialValue = PresenceStatus.Offline(0L))

    val groupPresenceFlow = remember(otherGroupMemberUids, chatRepository) {
        chatRepository.observeAnyMemberOnline(otherGroupMemberUids)
    }
    val groupPresence by groupPresenceFlow.collectAsStateWithLifecycle(initialValue = PresenceStatus.Offline(0L))
    val chatPresence = if (activeConversation.isGroupChat) groupPresence else partnerPresence

    val isPartnerBlocked = remember(myProfile?.blockedUsers, partnerUid) {
        partnerUid.isNotBlank() && (myProfile?.blockedUsers?.contains(partnerUid) == true)
    }
    val isGroupAdmin = remember(activeConversation.groupAdminUids, currentUserId) {
        activeConversation.groupAdminUids.isEmpty() || activeConversation.groupAdminUids.contains(currentUserId)
    }

    var showAddGroupMembersDialog by remember { mutableStateOf(false) }
    var showHeaderInfoDialog by remember { mutableStateOf(false) }

    val headerTitle = remember(activeConversation, partnerProfile, currentUserId) {
        if (activeConversation.isGroupChat) {
            activeConversation.title.ifBlank { conversation.title.ifBlank { "Group Room" } }
        } else {
            val rawTitle = partnerProfile?.displayName?.takeIf { it.isNotBlank() }
                ?: partnerProfile?.username?.takeIf { it.isNotBlank() }
                ?: activeConversation.memberNames.entries.firstOrNull { it.key != currentUserId }?.value?.takeIf { it.isNotBlank() }
                ?: activeConversation.title.ifBlank { "Direct Chat" }
            if (rawTitle.contains("@")) {
                rawTitle.substringBefore("@").replaceFirstChar { it.uppercase() }
            } else {
                rawTitle
            }
        }
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var inputText by remember { mutableStateOf("") }
    var showEmojiBar by remember { mutableStateOf(false) }
    var selectedMessageForReaction by remember { mutableStateOf<String?>(null) }
    var messageToDelete by remember { mutableStateOf<ChatMessage?>(null) }
    var replyingToMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var fullScreenImageMessage by remember { mutableStateOf<ChatMessage?>(null) }

    // In-chat search state
    var showInChatSearch by remember { mutableStateOf(false) }
    var inChatSearchQuery by remember { mutableStateOf("") }

    // Zero-permission Photo Picker for sharing images
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            Toast.makeText(context, "Sending photo...", Toast.LENGTH_SHORT).show()
            scope.launch(Dispatchers.IO) {
                try {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    if (bytes != null) {
                        val original = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (original != null) {
                            val maxDim = 420
                            val ratio = minOf(maxDim.toFloat() / original.width, maxDim.toFloat() / original.height, 1f)
                            val targetW = (original.width * ratio).toInt().coerceAtLeast(1)
                            val targetH = (original.height * ratio).toInt().coerceAtLeast(1)
                            val scaled = Bitmap.createScaledBitmap(original, targetW, targetH, true)
                            val out = ByteArrayOutputStream()
                            scaled.compress(Bitmap.CompressFormat.JPEG, 68, out)
                            val base64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                            chatRepository.sendMessage(
                                conversationId = conversation.id,
                                text = "",
                                imageBase64 = base64
                            )
                        }
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    val displayedMessages = remember(messages, showInChatSearch, inChatSearchQuery) {
        if (!showInChatSearch || inChatSearchQuery.isBlank()) {
            messages
        } else {
            messages.filter {
                it.text.contains(inChatSearchQuery.trim(), ignoreCase = true) ||
                        it.senderName.contains(inChatSearchQuery.trim(), ignoreCase = true)
            }
        }
    }

    // Mark conversation read when messages load or change
    LaunchedEffect(conversation.id, messages.size) {
        if (messages.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                chatRepository.markConversationRead(conversation.id)
            }
        }
    }

    val activeTypingUsers = typingMap.filter { it.key != currentUserId && it.value }.keys
    var isCurrentlyTyping by remember { mutableStateOf(false) }

    LaunchedEffect(inputText) {
        val typing = inputText.isNotBlank()
        if (typing != isCurrentlyTyping) {
            isCurrentlyTyping = typing
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    chatRepository.setTyping(conversation.id, typing)
                } catch (e: Exception) {
                    // Ignore
                }
            }
        }
    }

    DisposableEffect(conversation.id) {
        onDispose {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    chatRepository.setTyping(conversation.id, false)
                } catch (e: Exception) {
                    // Ignore
                }
            }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty() && !showInChatSearch) {
            listState.scrollToItem(messages.size - 1)
        }
    }

    val handleSendAction = {
        if (inputText.isNotBlank()) {
            val textToSend = inputText.trim()
            val currentReply = replyingToMessage
            val currentEdit = editingMessage
            inputText = ""
            replyingToMessage = null
            editingMessage = null
            isCurrentlyTyping = false
            onMessageSent?.invoke(textToSend)
            scope.launch {
                try {
                    chatRepository.setTyping(conversation.id, false)
                    if (currentEdit != null) {
                        chatRepository.editMessage(conversation.id, currentEdit.id, textToSend)
                    } else {
                        val replyPreview = when {
                            currentReply == null -> ""
                            currentReply.text.isNotBlank() -> currentReply.text
                            currentReply.imageBase64.isNotBlank() -> "📷 Photo"
                            else -> ""
                        }
                        chatRepository.sendMessage(
                            conversationId = conversation.id,
                            text = textToSend,
                            replyToMessageId = currentReply?.id.orEmpty(),
                            replyToSenderName = currentReply?.senderName.orEmpty(),
                            replyToText = replyPreview
                        )
                    }
                } catch (e: Exception) {
                    // Prevent crash on sending
                }
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .testTag("chat_detail_screen"),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, GlassBorderBrush, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .navigationBarsPadding()
            ) {
                if (isPartnerBlocked) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Block,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "You blocked this user",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        TextButton(
                            onClick = {
                                scope.launch {
                                    chatRepository.toggleBlockUser(partnerUid, false)
                                }
                            }
                        ) {
                            Text("Unblock", color = NexusCyan, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    // Reply / Edit Banner
                    AnimatedVisibility(visible = replyingToMessage != null || editingMessage != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (editingMessage != null) Icons.Default.Edit else Icons.AutoMirrored.Filled.Reply,
                                contentDescription = null,
                                tint = NexusCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (editingMessage != null) "Editing message"
                                    else "Replying to ${replyingToMessage?.senderName?.ifBlank { "User" }}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = NexusCyan
                                    )
                                )
                                val bannerSubtext = editingMessage?.text
                                    ?: replyingToMessage?.text?.ifBlank {
                                        if (replyingToMessage?.imageBase64?.isNotBlank() == true) "📷 Photo" else "Message"
                                    }.orEmpty()
                                Text(
                                    text = bannerSubtext,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (editingMessage != null) {
                                        editingMessage = null
                                        inputText = ""
                                    } else {
                                        replyingToMessage = null
                                    }
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Cancel",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    // Emoji Quick Bar
                    AnimatedVisibility(visible = showEmojiBar) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceAround
                        ) {
                            listOf("😊", "🚀", "⚡", "🙌", "✨", "💯", "👋", "💬").forEach { emoji ->
                                Text(
                                    text = emoji,
                                    fontSize = 24.sp,
                                    modifier = Modifier
                                        .clickable {
                                            inputText += emoji
                                        }
                                        .padding(4.dp)
                                )
                            }
                        }
                    }

                    // Soft 3D Bottom Input Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Soft 3D Squircle Photo Picker Button
                        com.example.ui.theme.Soft3DIconTile(
                            icon = Icons.Default.Image,
                            contentDescription = "Send Photo",
                            tileSize = 44.dp,
                            iconSize = 21.dp,
                            cornerRadius = 14.dp,
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("attach_photo_button")
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        // Soft Pastel Input Container
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.background)
                                .border(1.dp, GlassBorderBrush, RoundedCornerShape(18.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                com.example.ui.theme.Soft3DIconTile(
                                    icon = Icons.Default.EmojiEmotions,
                                    contentDescription = "Emoji",
                                    tileSize = 32.dp,
                                    iconSize = 18.dp,
                                    cornerRadius = 10.dp,
                                    isActive = showEmojiBar,
                                    onClick = { showEmojiBar = !showEmojiBar }
                                )

                                Spacer(modifier = Modifier.width(8.dp))

                                Box(modifier = Modifier.weight(1f)) {
                                    if (inputText.isEmpty()) {
                                        Text(
                                            text = if (editingMessage != null) "Edit message..." else "Type a message...",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    BasicTextField(
                                        value = inputText,
                                        onValueChange = { inputText = it },
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 15.sp
                                        ),
                                        maxLines = 4,
                                        cursorBrush = SolidColor(NexusCyan),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                        keyboardActions = KeyboardActions(onSend = { handleSendAction() }),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("chat_message_input")
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        // Soft 3D Squircle Send Button
                        com.example.ui.theme.Soft3DIconTile(
                            icon = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send",
                            tileSize = 44.dp,
                            iconSize = 20.dp,
                            cornerRadius = 14.dp,
                            isActive = inputText.isNotBlank(),
                            onClick = {
                                if (inputText.isNotBlank()) {
                                    handleSendAction()
                                }
                            },
                            modifier = Modifier.testTag("send_button")
                        )
                    }
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .ambientGlassBackground(isDark = isDarkTheme)
                .padding(paddingValues)
                .statusBarsPadding()
        ) {
            // Soft 3D Pastel Top App Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, GlassBorderBrush, RoundedCornerShape(22.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                com.example.ui.theme.Soft3DIconTile(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tileSize = 38.dp,
                    iconSize = 19.dp,
                    cornerRadius = 11.dp,
                    onClick = onBackClick,
                    modifier = Modifier.testTag("chat_back_button")
                )

                Spacer(modifier = Modifier.width(8.dp))

                // Clickable Avatar + Name area to open User Profile or Group Info
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showHeaderInfoDialog = true }
                        .padding(vertical = 2.dp, horizontal = 4.dp)
                        .testTag("chat_header_info_trigger"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(42.dp)) {
                        if (activeConversation.isGroupChat) {
                            com.example.ui.theme.Soft3DIconTile(
                                icon = Icons.Default.Group,
                                contentDescription = null,
                                tileSize = 40.dp,
                                iconSize = 21.dp,
                                cornerRadius = 12.dp
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(com.example.ui.theme.SoftTileColor)
                                    .border(1.5.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (partnerProfile != null) {
                                    AvatarDisplay(
                                        avatarId = partnerProfile!!.avatarId,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Text(
                                        text = headerTitle.take(2).uppercase().ifBlank { "NC" },
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            fontSize = 15.sp
                                        )
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(
                                    if (chatPresence == PresenceStatus.Online) StatusOnline
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                )
                                .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                .align(Alignment.BottomEnd)
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val statusText = when {
                            activeTypingUsers.isNotEmpty() -> "typing..."
                            activeConversation.isGroupChat -> {
                                if (groupPresence == PresenceStatus.Online) "Online • ${activeConversation.memberUids.size} members"
                                else "Offline • ${activeConversation.memberUids.size} members"
                            }
                            chatPresence == PresenceStatus.Online -> "Online"
                            else -> {
                                if (chatPresence is PresenceStatus.Offline && chatPresence.lastSeen > 0L) {
                                    "Last seen at ${SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(chatPresence.lastSeen))}"
                                } else "Offline"
                            }
                        }
                        val statusColor = when {
                            activeTypingUsers.isNotEmpty() -> NexusCyan
                            chatPresence == PresenceStatus.Online -> StatusOnline
                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (activeTypingUsers.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                            }
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 12.sp,
                                    fontWeight = if (chatPresence == PresenceStatus.Online || activeTypingUsers.isNotEmpty()) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = statusColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("chat_online_status_text")
                            )
                        }
                    }
                }

                // Soft 3D In-Chat Search Button
                com.example.ui.theme.Soft3DIconTile(
                    icon = Icons.Default.Search,
                    contentDescription = "Search in Chat",
                    tileSize = 38.dp,
                    iconSize = 19.dp,
                    cornerRadius = 11.dp,
                    isActive = showInChatSearch,
                    onClick = {
                        showInChatSearch = !showInChatSearch
                        if (!showInChatSearch) inChatSearchQuery = ""
                    },
                    modifier = Modifier.testTag("in_chat_search_button")
                )

                Spacer(modifier = Modifier.width(6.dp))

                if (activeConversation.isGroupChat) {
                    if (isGroupAdmin) {
                        com.example.ui.theme.Soft3DIconTile(
                            icon = Icons.Default.PersonAdd,
                            contentDescription = "Add Members",
                            tileSize = 38.dp,
                            iconSize = 19.dp,
                            cornerRadius = 11.dp,
                            onClick = { showAddGroupMembersDialog = true },
                            modifier = Modifier.testTag("add_group_members_button")
                        )
                    }
                } else {
                    com.example.ui.theme.Soft3DIconTile(
                        icon = Icons.Default.Info,
                        contentDescription = "Contact Info",
                        tileSize = 38.dp,
                        iconSize = 19.dp,
                        cornerRadius = 11.dp,
                        onClick = { showHeaderInfoDialog = true },
                        modifier = Modifier.testTag("partner_info_button")
                    )
                }
            }

            // Expandable In-Chat Search Bar
            AnimatedVisibility(visible = showInChatSearch) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = inChatSearchQuery,
                        onValueChange = { inChatSearchQuery = it },
                        placeholder = { Text("Search messages in this chat...") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = NexusCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            if (inChatSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { inChatSearchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear Search",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NexusCyan),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("in_chat_search_input")
                    )
                }
            }

            // Pinned Message Banner
            AnimatedVisibility(
                visible = activeConversation.pinnedMessageId.isNotBlank() &&
                        displayedMessages.any { it.id == activeConversation.pinnedMessageId }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f))
                        .clickable {
                            val idx = displayedMessages.indexOfFirst { it.id == activeConversation.pinnedMessageId }
                            if (idx >= 0) {
                                scope.launch { listState.animateScrollToItem(idx) }
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = "Pinned Message",
                        tint = NexusCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pinned Message",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = NexusCyan,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = activeConversation.pinnedMessageText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                chatRepository.pinMessageInConversation(conversation.id, null)
                            }
                        },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Unpin",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            // Messages List
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val otherReadMaxTime = remember(activeConversation.lastReadTimestamps, currentUserId) {
                    activeConversation.lastReadTimestamps
                        .filterKeys { it != currentUserId }
                        .values
                        .maxOrNull() ?: 0L
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item { Spacer(modifier = Modifier.height(10.dp)) }

                    items(displayedMessages, key = { it.id }) { message ->
                        val isOutgoing = message.senderUid == currentUserId
                        val isSeen = isOutgoing && otherReadMaxTime >= message.timestamp
                        MessageBubble(
                            message = message,
                            isOutgoing = isOutgoing,
                            isGroup = activeConversation.isGroupChat,
                            isSeen = isSeen,
                            isDarkTheme = isDarkTheme,
                            onMessageLongClick = { selectedMessageForReaction = message.id },
                            onImageClick = { msg -> fullScreenImageMessage = msg },
                            onQuotedReplyClick = { replyMsgId ->
                                val idx = displayedMessages.indexOfFirst { it.id == replyMsgId }
                                if (idx >= 0) {
                                    scope.launch { listState.animateScrollToItem(idx) }
                                }
                            }
                        )
                    }

                    item { Spacer(modifier = Modifier.height(8.dp)) }
                }

                // Message Options Overlay (Soft 3D Pastel UI)
                selectedMessageForReaction?.let { msgId ->
                    val targetMessage = messages.firstOrNull { it.id == msgId }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.28f))
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() }
                            ) {
                                selectedMessageForReaction = null
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 16.dp, vertical = 20.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(26.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.2.dp, GlassBorderBrush, RoundedCornerShape(26.dp))
                                .padding(horizontal = 16.dp, vertical = 16.dp)
                                .clickable(enabled = false) {}
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Message Options",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(bottom = 10.dp)
                                )
                                // Soft Squircle Emoji Reactions Row
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    listOf("❤️", "👍", "🔥", "😂", "🎉", "👏").forEach { emoji ->
                                        val isSelected = targetMessage?.reaction == emoji
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(RoundedCornerShape(13.dp))
                                                .background(
                                                    if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                                    else MaterialTheme.colorScheme.background
                                                )
                                                .border(
                                                    width = if (isSelected) 1.5.dp else 1.dp,
                                                    color = if (isSelected) NexusCyan else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                                    shape = RoundedCornerShape(13.dp)
                                                )
                                                .clickable {
                                                    scope.launch {
                                                        val newReaction = if (isSelected) "" else emoji
                                                        chatRepository.addReaction(conversation.id, msgId, newReaction)
                                                        selectedMessageForReaction = null
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(text = emoji, fontSize = 21.sp)
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                Spacer(modifier = Modifier.height(10.dp))

                                if (targetMessage != null) {
                                    // Action Grid: Soft 3D Icon Tiles for Reply, Copy, Forward, Pin, Edit
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // Reply
                                        MessageActionChip(
                                            icon = Icons.AutoMirrored.Filled.Reply,
                                            label = "Reply",
                                            tint = NexusCyan,
                                            onClick = {
                                                replyingToMessage = targetMessage
                                                editingMessage = null
                                                selectedMessageForReaction = null
                                            }
                                        )
                                        // Copy (for text messages)
                                        if (targetMessage.text.isNotBlank()) {
                                            MessageActionChip(
                                                icon = Icons.Default.ContentCopy,
                                                label = "Copy",
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                onClick = {
                                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                    clipboard?.setPrimaryClip(ClipData.newPlainText("message", targetMessage.text))
                                                    Toast.makeText(context, "Message copied", Toast.LENGTH_SHORT).show()
                                                    selectedMessageForReaction = null
                                                }
                                            )
                                        }
                                        // Forward
                                        MessageActionChip(
                                            icon = Icons.AutoMirrored.Filled.Forward,
                                            label = "Forward",
                                            tint = NexusBlue,
                                            onClick = {
                                                forwardingMessage = targetMessage
                                                selectedMessageForReaction = null
                                            }
                                        )
                                        // Pin / Unpin
                                        val isPinned = activeConversation.pinnedMessageId == targetMessage.id
                                        MessageActionChip(
                                            icon = Icons.Default.PushPin,
                                            label = if (isPinned) "Unpin" else "Pin",
                                            tint = NexusCyan,
                                            onClick = {
                                                scope.launch {
                                                    chatRepository.pinMessageInConversation(
                                                        conversation.id,
                                                        if (isPinned) null else targetMessage
                                                    )
                                                    selectedMessageForReaction = null
                                                }
                                            }
                                        )
                                        // Edit (only for sender's own text messages)
                                        if (targetMessage.senderUid == currentUserId && targetMessage.text.isNotBlank()) {
                                            MessageActionChip(
                                                icon = Icons.Default.Edit,
                                                label = "Edit",
                                                tint = StatusOnline,
                                                onClick = {
                                                    editingMessage = targetMessage
                                                    replyingToMessage = null
                                                    inputText = targetMessage.text
                                                    selectedMessageForReaction = null
                                                }
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                    Spacer(modifier = Modifier.height(10.dp))

                                    // Dedicated Soft 3D Delete Message Button
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(Color(0xFFE5A4B4).copy(alpha = 0.25f))
                                            .border(
                                                width = 1.dp,
                                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                                                shape = RoundedCornerShape(16.dp)
                                            )
                                            .clickable {
                                                messageToDelete = targetMessage
                                                selectedMessageForReaction = null
                                            }
                                            .padding(vertical = 10.dp, horizontal = 12.dp)
                                            .testTag("long_press_delete_message_button"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        com.example.ui.theme.Soft3DIconTile(
                                            icon = Icons.Default.Delete,
                                            contentDescription = "Delete",
                                            tileSize = 30.dp,
                                            iconSize = 16.dp,
                                            cornerRadius = 9.dp,
                                            customTileColor = Color(0xFFE5A4B4)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = "Delete Message",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.error,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Delete Confirmation Dialog
            messageToDelete?.let { msg ->
                val isOwnMessage = msg.senderUid == currentUserId
                AlertDialog(
                    onDismissRequest = { messageToDelete = null },
                    title = { Text(if (isOwnMessage) "Delete Message for Everyone?" else "Delete Message for You?") },
                    text = {
                        Text(
                            if (isOwnMessage) "This message will be removed for everyone in this chat. This action cannot be undone."
                            else "This message will be hidden only for you. Other members will still see it."
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                val idToDelete = msg.id
                                if (replyingToMessage?.id == idToDelete) {
                                    replyingToMessage = null
                                }
                                if (editingMessage?.id == idToDelete) {
                                    editingMessage = null
                                    inputText = ""
                                }
                                messageToDelete = null
                                scope.launch {
                                    try {
                                        if (isOwnMessage) {
                                            chatRepository.deleteMessage(conversation.id, idToDelete)
                                        } else {
                                            chatRepository.deleteMessageForMe(conversation.id, idToDelete)
                                        }
                                    } catch (e: Exception) {
                                        // Ignore
                                    }
                                }
                            }
                        ) {
                            Text(
                                if (isOwnMessage) "Delete for Everyone" else "Delete for Me",
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { messageToDelete = null }) {
                            Text("Cancel")
                        }
                    }
                )
            }

            if (showAddGroupMembersDialog && isGroupAdmin) {
                AddGroupMembersDialog(
                    conversation = activeConversation,
                    currentUserId = currentUserId,
                    chatRepository = chatRepository,
                    onDismiss = { showAddGroupMembersDialog = false }
                )
            }

            if (showHeaderInfoDialog) {
                if (activeConversation.isGroupChat) {
                    GroupInfoDialog(
                        conversation = activeConversation,
                        currentUserId = currentUserId,
                        chatRepository = chatRepository,
                        onAddMembersClick = { showAddGroupMembersDialog = true },
                        onLeftGroup = { onBackClick() },
                        onDismiss = { showHeaderInfoDialog = false }
                    )
                } else {
                    UserProfileInfoDialog(
                        partnerProfile = partnerProfile,
                        fallbackName = headerTitle,
                        isOnline = partnerPresence == PresenceStatus.Online,
                        isBlocked = isPartnerBlocked,
                        onToggleBlock = {
                            scope.launch {
                                chatRepository.toggleBlockUser(partnerUid, !isPartnerBlocked)
                            }
                        },
                        onDismiss = { showHeaderInfoDialog = false }
                    )
                }
            }

            forwardingMessage?.let { msgToForward ->
                ForwardMessageDialog(
                    message = msgToForward,
                    currentUserId = currentUserId,
                    chatRepository = chatRepository,
                    onDismiss = { forwardingMessage = null },
                    onForwarded = {
                        forwardingMessage = null
                        Toast.makeText(context, "Message forwarded!", Toast.LENGTH_SHORT).show()
                    }
                )
            }

            fullScreenImageMessage?.let { imgMsg ->
                FullScreenImageDialog(
                    base64Image = imgMsg.imageBase64,
                    onDismiss = { fullScreenImageMessage = null },
                    onDeleteImage = {
                        fullScreenImageMessage = null
                        messageToDelete = imgMsg
                    }
                )
            }
        }
    }
}

@Composable
private fun MessageActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        com.example.ui.theme.Soft3DIconTile(
            icon = icon,
            contentDescription = label,
            tileSize = 40.dp,
            iconSize = 19.dp,
            cornerRadius = 12.dp
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    message: ChatMessage,
    isOutgoing: Boolean,
    isGroup: Boolean,
    isSeen: Boolean,
    isDarkTheme: Boolean = false,
    onMessageLongClick: () -> Unit,
    onImageClick: (ChatMessage) -> Unit,
    onQuotedReplyClick: ((String) -> Unit)? = null
) {
    val formattedTime = remember(message.timestamp) {
        val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
        timeFormat.format(Date(message.timestamp))
    }

    val decodedBitmap = remember(message.imageBase64) {
        if (message.imageBase64.isBlank()) null else {
            try {
                val bytes = Base64.decode(message.imageBase64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            } catch (e: Exception) {
                null
            }
        }
    }

    val primaryTextColor = if (isOutgoing) Color.White else MaterialTheme.colorScheme.onSurface
    val secondaryTextColor = if (isOutgoing) Color.White.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start
    ) {
        val bubbleShape = RoundedCornerShape(
            topStart = 20.dp,
            topEnd = 20.dp,
            bottomStart = if (isOutgoing) 20.dp else 6.dp,
            bottomEnd = if (isOutgoing) 6.dp else 20.dp
        )
        val incomingBrush = if (isDarkTheme) com.example.ui.theme.SoftDarkIncomingBubbleBrush else GlassIncomingBubbleBrush
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(bubbleShape)
                .background(
                    brush = if (isOutgoing) GlassOutgoingBubbleBrush else incomingBrush
                )
                .border(
                    width = 1.dp,
                    brush = if (isOutgoing) GlassActiveBorderBrush else GlassBorderBrush,
                    shape = bubbleShape
                )
                .combinedClickable(
                    onClick = {},
                    onLongClick = { onMessageLongClick() }
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Column {
                if (!isOutgoing && isGroup && message.senderName.isNotBlank()) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = NexusCyan
                        ),
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }

                // Forwarded Indicator
                if (message.isForwarded) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Forward,
                            contentDescription = null,
                            tint = secondaryTextColor,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Forwarded",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontStyle = FontStyle.Italic,
                                fontSize = 11.sp,
                                color = secondaryTextColor
                            )
                        )
                    }
                }

                // Quoted Reply Box (Tap to scroll to original message, Long-Press to open Message Options)
                if (message.replyToText.isNotBlank() || message.replyToSenderName.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isOutgoing) Color.Black.copy(alpha = 0.14f)
                                else com.example.ui.theme.SoftTileColor.copy(alpha = 0.35f)
                            )
                            .combinedClickable(
                                onClick = {
                                    if (message.replyToMessageId.isNotBlank()) {
                                        onQuotedReplyClick?.invoke(message.replyToMessageId)
                                    }
                                },
                                onLongClick = { onMessageLongClick() }
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = message.replyToSenderName.ifBlank { "Reply" },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = if (isOutgoing) Color.White else NexusCyan
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = message.replyToText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                color = primaryTextColor.copy(alpha = 0.88f)
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Shared Image Display (Tap to view full screen, Long-Press to React / Reply / Forward / Pin / Delete)
                if (decodedBitmap != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .combinedClickable(
                                onClick = { onImageClick(message) },
                                onLongClick = { onMessageLongClick() }
                            )
                    ) {
                        Image(
                            bitmap = decodedBitmap,
                            contentDescription = "Shared Image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (message.text.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }

                // Message Text
                if (message.text.isNotBlank()) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 15.sp,
                            color = primaryTextColor
                        )
                    )
                } else if (decodedBitmap == null) {
                    Text(
                        text = "Message",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontStyle = FontStyle.Italic,
                            color = secondaryTextColor
                        )
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (message.isEdited) {
                        Text(
                            text = "edited • ",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontStyle = FontStyle.Italic,
                                color = secondaryTextColor
                            )
                        )
                    }
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            color = secondaryTextColor
                        )
                    )
                    if (isOutgoing) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.DoneAll,
                            contentDescription = if (isSeen) "Seen" else "Delivered",
                            tint = if (isSeen) Color.White else Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(14.dp)
                        )
                        if (isSeen) {
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = "Seen",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            )
                        }
                    }
                }
            }
        }

        // Reaction display (Soft Pastel Pill)
        if (message.reaction.isNotBlank()) {
            Box(
                modifier = Modifier
                    .padding(top = 2.dp, start = if (!isOutgoing) 8.dp else 0.dp, end = if (isOutgoing) 8.dp else 0.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .clickable { onMessageLongClick() }
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(text = message.reaction, fontSize = 12.sp)
            }
        }
    }
}
