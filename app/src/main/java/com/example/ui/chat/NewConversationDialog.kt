package com.example.ui.chat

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ChatRepository
import com.example.model.Conversation
import com.example.model.UserProfile
import com.example.ui.components.AvatarDisplay
import com.example.ui.theme.NexusBlue
import com.example.ui.theme.NexusCyan
import com.example.ui.theme.NexusPurple
import com.example.ui.theme.StatusOnline
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun NewConversationDialog(
    currentUserId: String,
    chatRepository: ChatRepository,
    onDismiss: () -> Unit,
    onConversationCreated: (Conversation) -> Unit
) {
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Direct Chat, 1: Create Group

    // Direct Chat State
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    // Group Creation State
    var groupTitle by remember { mutableStateOf("") }
    var groupMemberQuery by remember { mutableStateOf("") }
    var allAvailableUsers by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
    var groupSearchResults by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
    var isLoadingGroupUsers by remember { mutableStateOf(false) }
    val selectedGroupMembers = remember { mutableStateListOf<UserProfile>() }

    var isCreating by remember { mutableStateOf(false) }

    // Load available users initially so Group tab immediately shows registered users to pick from
    LaunchedEffect(Unit) {
        isLoadingGroupUsers = true
        try {
            val users = chatRepository.getAllUsers().filter { it.uid != currentUserId }
            allAvailableUsers = users
            if (groupMemberQuery.isBlank()) {
                groupSearchResults = users
            }
        } catch (e: Exception) {
            // Ignore
        }
        isLoadingGroupUsers = false
    }

    // Search users for Direct Chat tab
    LaunchedEffect(searchQuery) {
        val trimmed = searchQuery.trim()
        if (trimmed.length >= 2) {
            delay(250) // Debounce
            isSearching = true
            try {
                searchResults = chatRepository.searchUserByUsername(trimmed)
            } catch (e: Exception) {
                searchResults = emptyList()
            }
            isSearching = false
        } else {
            searchResults = emptyList()
            isSearching = false
        }
    }

    // Filter or search users for Group Member selection
    LaunchedEffect(groupMemberQuery, allAvailableUsers) {
        val trimmed = groupMemberQuery.trim()
        if (trimmed.isBlank()) {
            groupSearchResults = allAvailableUsers
        } else {
            val clean = trimmed.removePrefix("@").lowercase()
            val localMatches = allAvailableUsers.filter { user ->
                user.uid != currentUserId && (
                    user.username.lowercase().contains(clean) ||
                    user.displayName.lowercase().contains(clean)
                )
            }
            if (localMatches.isNotEmpty() || trimmed.length < 2) {
                groupSearchResults = localMatches
            } else {
                isLoadingGroupUsers = true
                delay(250)
                try {
                    val remote = chatRepository.searchUserByUsername(trimmed)
                    groupSearchResults = remote.filter { it.uid != currentUserId }
                } catch (e: Exception) {
                    groupSearchResults = emptyList()
                }
                isLoadingGroupUsers = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isCreating) onDismiss() },
        title = {
            Text(
                text = if (selectedTab == 0) "Find User & Start Chat" else "Create Group Room",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp
                )
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = Color.Transparent,
                    contentColor = NexusCyan
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Direct Chat", maxLines = 1) },
                        icon = { Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("New Group", maxLines = 1) },
                        icon = { Icon(Icons.Default.Group, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (selectedTab == 0) {
                    // Direct Chat Tab
                    Text(
                        text = "Search by username (@handle) or name:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("e.g. @proobaidur or Alex") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = NexusCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        trailingIcon = {
                            if (isSearching) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = NexusCyan,
                                    strokeWidth = 2.dp
                                )
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NexusCyan
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("direct_chat_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    val displayDirectUsers = if (searchQuery.trim().length >= 2) searchResults else allAvailableUsers

                    if (displayDirectUsers.isNotEmpty()) {
                        Text(
                            text = if (searchQuery.trim().length >= 2) "Found users (${displayDirectUsers.size}):" else "Suggested users (${displayDirectUsers.size}):",
                            style = MaterialTheme.typography.labelSmall,
                            color = NexusCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        LazyColumn(modifier = Modifier.height(165.dp)) {
                            items(displayDirectUsers, key = { it.uid }) { user ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                        .clickable(enabled = !isCreating) {
                                            isCreating = true
                                            scope.launch {
                                                try {
                                                    val conv = chatRepository.createDirectConversation(user)
                                                    isCreating = false
                                                    onConversationCreated(conv)
                                                } catch (e: Exception) {
                                                    isCreating = false
                                                    val conv = chatRepository.createDirectConversation(user.displayName)
                                                    onConversationCreated(conv)
                                                }
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                        .testTag("user_result_${user.username}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(NexusBlue),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AvatarDisplay(
                                            avatarId = user.avatarId,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = user.displayName.ifBlank { user.username },
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (user.username.isNotBlank()) {
                                            Text(
                                                text = "@${user.username}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    color = NexusCyan
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Chat",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = NexusCyan
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                        }
                    } else if (searchQuery.trim().length >= 2 && !isSearching) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                        ) {
                            Text(
                                text = "No user found with username \"$searchQuery\". You can still start a direct chat with this name.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Text(
                            text = "Tip: Users can be found instantly by typing their @username.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                } else {
                    // Create Group Tab with Member Search & Selection
                    OutlinedTextField(
                        value = groupTitle,
                        onValueChange = { groupTitle = it },
                        label = { Text("Group Name") },
                        placeholder = { Text("e.g. Friends Lounge, Team Room") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NexusCyan
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("group_title_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Selected Members Chips Row
                    if (selectedGroupMembers.isNotEmpty()) {
                        Text(
                            text = "Selected Members (${selectedGroupMembers.size}):",
                            style = MaterialTheme.typography.labelSmall,
                            color = NexusCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            items(selectedGroupMembers, key = { it.uid }) { member ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(NexusCyan.copy(alpha = 0.18f))
                                        .border(1.dp, NexusCyan, RoundedCornerShape(16.dp))
                                        .clickable { selectedGroupMembers.removeAll { it.uid == member.uid } }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = member.displayName.ifBlank { "@${member.username}" },
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove",
                                        tint = NexusCyan,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    // Search Field to Add Members
                    OutlinedTextField(
                        value = groupMemberQuery,
                        onValueChange = { groupMemberQuery = it },
                        placeholder = { Text("Search users to add (@username or name)") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.PersonAdd,
                                contentDescription = null,
                                tint = NexusCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            if (groupMemberQuery.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { groupMemberQuery = "" }
                                )
                            } else if (isLoadingGroupUsers) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = NexusCyan,
                                    strokeWidth = 2.dp
                                )
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NexusCyan
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("group_member_search_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = if (groupMemberQuery.isBlank()) "Tap users below to add to group:" else "Matching users (${groupSearchResults.size}):",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    if (groupSearchResults.isEmpty() && !isLoadingGroupUsers) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No users found.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                        ) {
                            items(groupSearchResults, key = { it.uid }) { user ->
                                val isSelected = selectedGroupMembers.any { it.uid == user.uid }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isSelected) NexusCyan.copy(alpha = 0.15f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                        )
                                        .border(
                                            width = if (isSelected) 1.dp else 0.dp,
                                            color = if (isSelected) NexusCyan else Color.Transparent,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable(enabled = !isCreating) {
                                            if (isSelected) {
                                                selectedGroupMembers.removeAll { it.uid == user.uid }
                                            } else {
                                                selectedGroupMembers.add(user)
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                        .testTag("group_user_item_${user.username}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(NexusBlue),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AvatarDisplay(
                                            avatarId = user.avatarId,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = user.displayName.ifBlank { user.username },
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (user.username.isNotBlank()) {
                                            Text(
                                                text = "@${user.username}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    color = NexusCyan
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isSelected) StatusOnline
                                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "Selected",
                                                tint = Color.White,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        } else {
                                            Text(
                                                text = "+",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                        }
                    }
                }

                if (isCreating) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = NexusCyan,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (selectedTab == 0) {
                TextButton(
                    onClick = {
                        val cleanName = searchQuery.trim().removePrefix("@")
                        if (cleanName.isNotBlank() && !isCreating) {
                            isCreating = true
                            scope.launch {
                                try {
                                    val conv = chatRepository.createDirectConversation(cleanName)
                                    isCreating = false
                                    onConversationCreated(conv)
                                } catch (e: Exception) {
                                    isCreating = false
                                    val safeHash = kotlin.math.abs(cleanName.hashCode())
                                    val fallbackConv = Conversation(
                                        id = "dm_${currentUserId}_${safeHash}",
                                        title = cleanName,
                                        isGroup = false,
                                        memberUids = listOf(currentUserId, "usr_$safeHash"),
                                        memberNames = mapOf(
                                            currentUserId to (chatRepository.auth.currentUser?.displayName ?: "User"),
                                            "usr_$safeHash" to cleanName
                                        ),
                                        lastMessageText = "Conversation started",
                                        lastMessageTimestamp = System.currentTimeMillis()
                                    )
                                    onConversationCreated(fallbackConv)
                                }
                            }
                        }
                    },
                    enabled = searchQuery.isNotBlank() && !isCreating,
                    modifier = Modifier.testTag("create_direct_chat_button")
                ) {
                    Text("Start Chat", color = NexusCyan, fontWeight = FontWeight.Bold)
                }
            } else {
                TextButton(
                    onClick = {
                        val cleanTitle = groupTitle.trim()
                        if (cleanTitle.isNotBlank() && !isCreating) {
                            isCreating = true
                            val chosenUids = selectedGroupMembers.map { it.uid }
                            val chosenNames = selectedGroupMembers.associate { user ->
                                user.uid to user.displayName.ifBlank { user.username.ifBlank { "Member" } }
                            }
                            scope.launch {
                                try {
                                    val group = chatRepository.createGroupConversation(
                                        title = cleanTitle,
                                        memberUids = chosenUids,
                                        memberNames = chosenNames
                                    )
                                    isCreating = false
                                    onConversationCreated(group)
                                } catch (e: Exception) {
                                    isCreating = false
                                    val fallbackGroup = Conversation(
                                        id = "group_${System.currentTimeMillis()}",
                                        title = cleanTitle,
                                        isGroup = true,
                                        memberUids = (chosenUids + currentUserId).distinct(),
                                        memberNames = chosenNames + (currentUserId to (chatRepository.auth.currentUser?.displayName ?: "User")),
                                        lastMessageText = "Group created",
                                        lastMessageTimestamp = System.currentTimeMillis()
                                    )
                                    onConversationCreated(fallbackGroup)
                                }
                            }
                        }
                    },
                    enabled = groupTitle.isNotBlank() && !isCreating,
                    modifier = Modifier.testTag("create_group_button")
                ) {
                    Text(
                        text = if (selectedGroupMembers.isEmpty()) "Create Group" else "Create (${selectedGroupMembers.size + 1})",
                        color = NexusCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isCreating
            ) {
                Text("Cancel")
            }
        }
    )
}
