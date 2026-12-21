package com.example.ui.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.window.Dialog
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ChatRepository
import com.example.data.PresenceStatus
import com.example.model.Conversation
import com.example.model.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.ui.theme.GlassActiveBorderBrush
import com.example.ui.theme.GlassBorderBrush
import com.example.ui.theme.NexusBlue
import com.example.ui.theme.NexusCyan
import com.example.ui.theme.NexusPurple
import com.example.ui.theme.StatusOnline
import com.example.ui.theme.ambientGlassBackground
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ConversationListScreen(
    currentUserId: String,
    chatRepository: ChatRepository,
    onConversationClick: (Conversation) -> Unit,
    onProfileClick: () -> Unit,
    isDarkTheme: Boolean = true,
    onToggleTheme: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val conversationsFlow = remember(currentUserId, chatRepository) {
        chatRepository.observeConversations(currentUserId)
    }
    val conversations by conversationsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val userProfileFlow = remember(currentUserId, chatRepository) {
        chatRepository.observeUserProfile(currentUserId)
    }
    val userProfile by userProfileFlow.collectAsStateWithLifecycle(initialValue = null)

    var isNetworkConnected by remember { mutableStateOf(true) }

    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                isNetworkConnected = true
            }

            override fun onLost(network: Network) {
                val activeNet = cm?.activeNetwork
                val caps = if (activeNet != null) cm.getNetworkCapabilities(activeNet) else null
                isNetworkConnected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            }
        }
        try {
            val activeNet = cm?.activeNetwork
            val caps = if (activeNet != null) cm.getNetworkCapabilities(activeNet) else null
            isNetworkConnected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ?: true
            cm?.registerDefaultNetworkCallback(callback)
        } catch (_: Exception) {}
        onDispose {
            try {
                cm?.unregisterNetworkCallback(callback)
            } catch (_: Exception) {}
        }
    }

    val scope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var showNewChatDialog by remember { mutableStateOf(false) }
    var conversationForOptions by remember { mutableStateOf<Conversation?>(null) }
    var conversationToDelete by remember { mutableStateOf<Conversation?>(null) }
    var conversationToClear by remember { mutableStateOf<Conversation?>(null) }

    val filteredConversations = conversations.filter { conv ->
        val matchesCategory = when (selectedCategory) {
            "Direct" -> !conv.isGroupChat
            "Groups" -> conv.isGroupChat
            else -> true
        }
        val matchesSearch = if (searchQuery.isBlank()) true else {
            val q = searchQuery.trim()
            conv.title.contains(q, ignoreCase = true) ||
                    conv.lastMessageText.contains(q, ignoreCase = true) ||
                    conv.memberNames.values.any { it.contains(q, ignoreCase = true) }
        }
        matchesCategory && matchesSearch
    }

    val isSelfOnline = isNetworkConnected

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("conversation_list_screen"),
        floatingActionButton = {
            com.example.ui.theme.Soft3DIconTile(
                icon = Icons.Default.Add,
                contentDescription = "New Chat",
                tileSize = 58.dp,
                iconSize = 28.dp,
                cornerRadius = 18.dp,
                isActive = true,
                onClick = { showNewChatDialog = true },
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("new_chat_fab")
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .ambientGlassBackground(isDark = isDarkTheme)
                .padding(innerPadding)
        ) {
            // Soft 3D Pastel Header Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, GlassBorderBrush, RoundedCornerShape(24.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(com.example.ui.theme.SoftTileColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.nexus_chat_logo),
                            contentDescription = "App Logo",
                            modifier = Modifier.size(44.dp),
                            contentScale = ContentScale.Crop
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Nexus ",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Chat",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 20.sp
                                ),
                                color = NexusCyan
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onToggleTheme != null) {
                        com.example.ui.theme.Soft3DIconTile(
                            icon = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Toggle Theme",
                            tileSize = 40.dp,
                            iconSize = 20.dp,
                            cornerRadius = 12.dp,
                            onClick = onToggleTheme,
                            modifier = Modifier.testTag("theme_toggle_button")
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }

                    // Current User Avatar in Soft Squircle Tile
                    Box(
                        modifier = Modifier
                            .clickable(onClick = onProfileClick)
                            .testTag("profile_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(com.example.ui.theme.SoftTileColor)
                                .border(2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(13.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (userProfile != null) {
                                com.example.ui.components.AvatarDisplay(
                                    avatarId = userProfile!!.avatarId,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = (userProfile?.displayName?.take(1)?.uppercase()
                                        ?: chatRepository.auth.currentUser?.displayName?.take(1)?.uppercase()
                                        ?: "U"),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                )
                            }
                        }
                        // Online/Offline Badge
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(if (isSelfOnline) StatusOnline else MaterialTheme.colorScheme.onSurfaceVariant)
                                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                .align(Alignment.BottomEnd)
                        )
                    }
                }
            }

            // Soft Pastel Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search messages, friends, groups...") },
                leadingIcon = {
                    com.example.ui.theme.Soft3DIconTile(
                        icon = Icons.Default.Search,
                        contentDescription = "Search",
                        tileSize = 32.dp,
                        iconSize = 17.dp,
                        cornerRadius = 10.dp
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(imageVector = Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = com.example.ui.theme.SoftTileColor,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("conversation_search_input")
            )

            // Soft 3D Category Filter Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                listOf("All", "Direct", "Groups").forEach { category ->
                    val isSelected = selectedCategory == category
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                brush = if (isSelected) com.example.ui.theme.SoftTileGradientBrush
                                else androidx.compose.ui.graphics.Brush.linearGradient(
                                    listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surface)
                                )
                            )
                            .border(
                                width = 1.dp,
                                brush = if (isSelected) GlassActiveBorderBrush else GlassBorderBrush,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { selectedCategory = category }
                            .padding(horizontal = 18.dp, vertical = 9.dp)
                            .testTag("filter_$category"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = category,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Conversations List
            if (filteredConversations.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        com.example.ui.theme.Soft3DIconTile(
                            icon = Icons.Default.Chat,
                            contentDescription = null,
                            tileSize = 72.dp,
                            iconSize = 36.dp,
                            cornerRadius = 22.dp
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = if (searchQuery.isNotEmpty()) "No results matching \"$searchQuery\""
                            else "No active conversations yet",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Tap the '+' button below to start a direct chat or create a group room.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredConversations, key = { it.id }) { conv ->
                        ConversationItem(
                            conversation = conv,
                            currentUserId = currentUserId,
                            chatRepository = chatRepository,
                            onClick = { onConversationClick(conv) },
                            onLongClick = { conversationForOptions = conv }
                        )
                    }
                }
            }
        }
    }

    if (conversationForOptions != null) {
        val conv = conversationForOptions!!
        val isMuted = conv.mutedBy.contains(currentUserId)
        val isPinned = conv.pinnedBy.contains(currentUserId)

        Dialog(onDismissRequest = { conversationForOptions = null }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("conversation_options_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                ) {
                    Text(
                        text = "Chat Options",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                        modifier = Modifier.padding(bottom = 4.dp)
                    )

                    // Option 1: Mute / Unmute Notifications
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val targetConvId = conv.id
                                conversationForOptions = null
                                scope.launch {
                                    chatRepository.toggleMuteConversation(
                                        conversationId = targetConvId,
                                        userId = currentUserId,
                                        shouldMute = !isMuted
                                    )
                                }
                            }
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                            .testTag("option_mute_conversation"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        com.example.ui.theme.Soft3DIconTile(
                            icon = if (isMuted) Icons.Default.Notifications else Icons.Default.NotificationsOff,
                            contentDescription = if (isMuted) "Unmute Chat" else "Mute Chat",
                            tileSize = 38.dp,
                            iconSize = 19.dp,
                            cornerRadius = 11.dp
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text(
                                text = if (isMuted) "Unmute Notifications" else "Mute Notifications",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isMuted) "Turn notifications back on for this chat" else "Silence notifications from this chat",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Option 2: Pin / Unpin Chat
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val targetConvId = conv.id
                                conversationForOptions = null
                                scope.launch {
                                    chatRepository.togglePinConversation(
                                        conversationId = targetConvId,
                                        userId = currentUserId,
                                        shouldPin = !isPinned
                                    )
                                }
                            }
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                            .testTag("option_pin_conversation"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        com.example.ui.theme.Soft3DIconTile(
                            icon = Icons.Default.PushPin,
                            contentDescription = if (isPinned) "Unpin Chat" else "Pin Chat",
                            tileSize = 38.dp,
                            iconSize = 19.dp,
                            cornerRadius = 11.dp
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text(
                                text = if (isPinned) "Unpin Chat" else "Pin to Top",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isPinned) "Remove chat from top of list" else "Keep this chat pinned at the top",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Option 3: Clear Messages
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val target = conv
                                conversationForOptions = null
                                conversationToClear = target
                            }
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                            .testTag("option_clear_messages"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        com.example.ui.theme.Soft3DIconTile(
                            icon = Icons.Default.CleaningServices,
                            contentDescription = "Clear Messages",
                            tileSize = 38.dp,
                            iconSize = 19.dp,
                            cornerRadius = 11.dp
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text(
                                text = "Clear Messages",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Delete all messages but keep the chat",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                        modifier = Modifier.padding(vertical = 4.dp)
                    )

                    // Option 4: Delete Chat
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val target = conv
                                conversationForOptions = null
                                conversationToDelete = target
                            }
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                            .testTag("option_delete_conversation"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        com.example.ui.theme.Soft3DIconTile(
                            icon = Icons.Default.Delete,
                            contentDescription = "Delete Chat",
                            tileSize = 38.dp,
                            iconSize = 19.dp,
                            cornerRadius = 11.dp,
                            customTileColor = Color(0xFFE5A4B4)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text(
                                text = "Delete Chat",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = "Hide this chat and its history for you only",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (conversationToClear != null) {
        val convToClear = conversationToClear!!
        AlertDialog(
            onDismissRequest = { conversationToClear = null },
            title = {
                Text(
                    text = "Clear Messages",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text("Clear all messages for you only? Other members will still see the chat history.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val idToClear = convToClear.id
                        conversationToClear = null
                        scope.launch {
                            chatRepository.clearChatHistory(idToClear)
                        }
                    },
                    modifier = Modifier.testTag("confirm_clear_conversation_button")
                ) {
                    Text(
                        text = "Clear",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { conversationToClear = null },
                    modifier = Modifier.testTag("cancel_clear_conversation_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (conversationToDelete != null) {
        val convToRemove = conversationToDelete!!
        AlertDialog(
            onDismissRequest = { conversationToDelete = null },
            title = {
                Text(
                    text = "Delete Chat",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text("Hide this chat and clear its history for you only? Other members will not be affected.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val idToDelete = convToRemove.id
                        conversationToDelete = null
                        scope.launch {
                            chatRepository.deleteConversation(idToDelete)
                        }
                    },
                    modifier = Modifier.testTag("confirm_delete_conversation_button")
                ) {
                    Text(
                        text = "Delete",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { conversationToDelete = null },
                    modifier = Modifier.testTag("cancel_delete_conversation_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showNewChatDialog) {
        NewConversationDialog(
            currentUserId = currentUserId,
            chatRepository = chatRepository,
            onDismiss = { showNewChatDialog = false },
            onConversationCreated = { newConv ->
                showNewChatDialog = false
                onConversationClick(newConv)
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationItem(
    conversation: Conversation,
    currentUserId: String,
    chatRepository: ChatRepository,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val formattedTime = remember(conversation.lastMessageTimestamp) {
        val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
        timeFormat.format(Date(conversation.lastMessageTimestamp))
    }

    val isMuted = conversation.mutedBy.contains(currentUserId)
    val isPinned = conversation.pinnedBy.contains(currentUserId)

    val partnerUid = remember(conversation.id, conversation.memberUids, currentUserId, conversation.isGroupChat) {
        if (conversation.isGroupChat) {
            ""
        } else {
            conversation.memberUids.firstOrNull { it != currentUserId }
                ?: conversation.id.removePrefix("dm_").split("_").firstOrNull { it != currentUserId && it.isNotBlank() }
                ?: ""
        }
    }
    val otherGroupMemberUids = remember(conversation.memberUids, currentUserId, conversation.isGroupChat) {
        if (conversation.isGroupChat) {
            conversation.memberUids.filter { it != currentUserId }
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
    val conversationPresence = if (conversation.isGroupChat) groupPresence else partnerPresence

    // Derive display title: if group chat, ALWAYS use conversation.title
    val displayTitle = if (conversation.isGroupChat) {
        conversation.title.ifBlank { "Group Room" }
    } else {
        val rawTitle = partnerProfile?.displayName?.takeIf { it.isNotBlank() }
            ?: partnerProfile?.username?.takeIf { it.isNotBlank() }
            ?: conversation.memberNames.entries.firstOrNull { it.key != currentUserId }?.value?.takeIf { it.isNotBlank() }
            ?: conversation.title.ifBlank { "Direct Chat" }
        if (rawTitle.contains("@")) {
            rawTitle.substringBefore("@").replaceFirstChar { it.uppercase() }
        } else {
            rawTitle
        }
    }

    val lastReadPreview = conversation.lastReadTimestamps[currentUserId] ?: 0L
    val isPlaceholderPreview = conversation.lastMessageText == "Conversation started" ||
            conversation.lastMessageText == "Group created" ||
            conversation.lastMessageText == "Messages cleared" ||
            conversation.lastMessageText == "Message deleted"
    val isUnreadCard = conversation.lastMessageSenderUid.isNotBlank() &&
            conversation.lastMessageSenderUid != currentUserId &&
            !isPlaceholderPreview &&
            conversation.lastMessageTimestamp > lastReadPreview

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(
                if (isUnreadCard || isPinned) {
                    MaterialTheme.colorScheme.surface
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                }
            )
            .border(
                width = if (isUnreadCard || isPinned) 1.5.dp else 1.dp,
                brush = if (isUnreadCard || isPinned) GlassActiveBorderBrush else GlassBorderBrush,
                shape = RoundedCornerShape(22.dp)
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("conversation_item_${conversation.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Conversation Squircle Avatar + Real-Time Online/Offline Badge
        Box(modifier = Modifier.size(54.dp)) {
            if (conversation.isGroupChat) {
                com.example.ui.theme.Soft3DIconTile(
                    icon = Icons.Default.Group,
                    contentDescription = null,
                    tileSize = 52.dp,
                    iconSize = 26.dp,
                    cornerRadius = 15.dp
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(com.example.ui.theme.SoftTileColor)
                        .border(1.5.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(15.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (partnerProfile != null) {
                        com.example.ui.components.AvatarDisplay(
                            avatarId = partnerProfile!!.avatarId,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = displayTitle.take(2).uppercase().ifBlank { "NC" },
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(
                        when (conversationPresence) {
                            PresenceStatus.Online -> StatusOnline
                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        }
                    )
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                    .align(Alignment.BottomEnd)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        // Info Column
        val lastRead = conversation.lastReadTimestamps[currentUserId] ?: 0L
        val isCleared = (conversation.clearedAt[currentUserId] ?: 0L) >= conversation.lastMessageTimestamp
        val isPlaceholderMsg = conversation.lastMessageText == "Conversation started" ||
                conversation.lastMessageText == "Group created" ||
                conversation.lastMessageText == "Messages cleared" ||
                conversation.lastMessageText == "Message deleted"
        val isUnread = !isCleared &&
                conversation.lastMessageSenderUid.isNotBlank() &&
                conversation.lastMessageSenderUid != currentUserId &&
                !isPlaceholderMsg &&
                conversation.lastMessageTimestamp > lastRead

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isPinned) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = "Pinned",
                            tint = NexusCyan,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    if (isMuted) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.NotificationsOff,
                            contentDescription = "Muted",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = formattedTime,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = if (isUnread) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = if (isUnread) NexusCyan else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Real-time Online / Offline status row right below the chat name
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                val presenceColor = when (conversationPresence) {
                    PresenceStatus.Online -> StatusOnline
                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                }
                val presenceLabel = when (conversationPresence) {
                    PresenceStatus.Online -> "Online"
                    is PresenceStatus.Offline -> {
                        if (conversationPresence.lastSeen > 0L) {
                            "Last seen at ${SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(conversationPresence.lastSeen))}"
                        } else "Offline"
                    }
                }
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(presenceColor)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = presenceLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = if (conversationPresence == PresenceStatus.Online) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = presenceColor
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isCleared) "No messages" else conversation.lastMessageText.ifBlank { "No messages" },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = if (isUnread) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = if (isUnread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isUnread) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(brush = com.example.ui.theme.SoftTileGradientBrush)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "NEW",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        )
                    }
                }
            }
        }
    }
}
