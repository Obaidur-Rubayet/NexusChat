package com.example.model

import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName

@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val title: String = "",
    @get:PropertyName("isGroup")
    @set:PropertyName("isGroup")
    var isGroup: Boolean = false,
    val memberUids: List<String> = emptyList(),
    val memberNames: Map<String, String> = emptyMap(),
    // Conversation list visibility: direct-chat members not blocked by the other member; groups match memberUids.
    val visibleFor: List<String> = emptyList(),
    val groupAdminUids: List<String> = emptyList(),
    val lastMessageText: String = "",
    val lastMessageSenderName: String = "",
    val lastMessageSenderUid: String = "",
    val lastMessageTimestamp: Long = System.currentTimeMillis(),
    val photoUrl: String = "",
    val category: String = "Chats",
    val mutedBy: List<String> = emptyList(),
    val pinnedBy: List<String> = emptyList(),
    val lastReadTimestamps: Map<String, Long> = emptyMap(),
    val pinnedMessageId: String = "",
    val pinnedMessageText: String = "",
    val pinnedMessageSender: String = "",
    // Per-user clear/delete state: uid -> timestamp (messages at or before clearedAt are hidden for that user only).
    val clearedAt: Map<String, Long> = emptyMap(),
    val deletedAt: Map<String, Long> = emptyMap()
) {
    val isGroupChat: Boolean
        get() = isGroup || category == "Groups" || id.startsWith("group_")
}
