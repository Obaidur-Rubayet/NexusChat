package com.example.model

import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName

@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val text: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val isEncrypted: Boolean = false,
    val reaction: String = "",
    val replyToMessageId: String = "",
    val replyToSenderName: String = "",
    val replyToText: String = "",
    @get:PropertyName("isEdited")
    @set:PropertyName("isEdited")
    var isEdited: Boolean = false,
    @get:PropertyName("isForwarded")
    @set:PropertyName("isForwarded")
    var isForwarded: Boolean = false,
    val imageBase64: String = "",
    val voiceDurationSec: Int = 0,
    val voiceAudioBase64: String = "",
    // Members who deleted this message for themselves; the document is only removed on delete-for-everyone by the sender.
    val deletedFor: List<String> = emptyList()
)
