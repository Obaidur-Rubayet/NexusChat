package com.example.data

import android.content.Context
import com.example.R
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.UserProfile
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID

// WhatsApp-style presence: a contact is either "Online" right now, or "Offline" with a last-seen time.
sealed class PresenceStatus {
    object Online : PresenceStatus()
    data class Offline(val lastSeen: Long) : PresenceStatus()
}

private data class PrivateProfileFields(
    val email: String? = null,
    val phoneNumber: String? = null,
    val blockedUsers: List<String>? = null
)

class ChatRepository(
    val db: FirebaseFirestore,
    val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context) ?: FirebaseApp.getInstance()
            } else {
                FirebaseApp.getInstance()
            },
            context.getString(R.string.firestore_database_id)
        ),
        FirebaseAuth.getInstance()
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be authenticated before performing Firestore operations.")
    }

    private fun privateProfileRef(uid: String) =
        db.collection("users").document(uid).collection("private").document("profile")

    // Public user documents are readable by every signed-in user, so they must never contain private fields.
    private fun UserProfile.toPublicMap(): Map<String, Any> = mapOf(
        "uid" to uid,
        "displayName" to displayName,
        "username" to username,
        "usernameNormalized" to usernameNormalized,
        "avatarId" to avatarId,
        "photoUrl" to photoUrl,
        "bio" to bio,
        "isOnline" to isOnline,
        "lastSeen" to lastSeen,
        "createdAt" to createdAt,
        "updatedAt" to updatedAt
    )

    private suspend fun resolveCurrentUserDisplayName(uid: String): String {
        return try {
            val snap = db.collection("users").document(uid).get().await()
            val profileName = (snap.getString("displayName") ?: "").trim()
            if (profileName.isNotBlank()) {
                profileName
            } else {
                auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
                    ?: auth.currentUser?.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                    ?: "User"
            }
        } catch (e: Exception) {
            auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
                ?: auth.currentUser?.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                ?: "User"
        }
    }

    // --- User Profile & Status ---

    suspend fun isUsernameAvailable(username: String, currentUserId: String): Boolean {
        val clean = username.trim().removePrefix("@").filter { it.isLetterOrDigit() || it == '_' }.lowercase()
        if (clean.length < 3) return false

        return try {
            val query = db.collection("users")
                .whereEqualTo("usernameNormalized", clean)
                .limit(1)
                .get()
                .await()

            if (query.isEmpty) {
                true
            } else {
                val doc = query.documents.first()
                doc.id == currentUserId // Available if it belongs to current user
            }
        } catch (e: Exception) {
            true
        }
    }

    suspend fun generateUniqueDefaultUsername(base: String, currentUserId: String): String {
        val cleanBase = base.filter { it.isLetterOrDigit() || it == '_' }.lowercase().ifBlank { "user" }
        if (isUsernameAvailable(cleanBase, currentUserId)) {
            return cleanBase
        }
        for (i in 1..5) {
            val candidate = "${cleanBase}_${(100..999).random()}"
            if (isUsernameAvailable(candidate, currentUserId)) {
                return candidate
            }
        }
        return "${cleanBase}_${currentUserId.take(4).lowercase()}"
    }

    suspend fun syncUserProfile(firebaseUser: FirebaseUser, isOnline: Boolean = true) {
        val uid = firebaseUser.uid
        val docRef = db.collection("users").document(uid)
        try {
            val existing = docRef.get().await()
            val now = System.currentTimeMillis()
            val existingData = if (existing.exists()) existing.data ?: emptyMap() else emptyMap()

            // Move private fields out of the world-readable user doc into owner-only users/{uid}/private/profile.
            try {
                val privateRef = privateProfileRef(uid)
                val privateData = mutableMapOf<String, Any>(
                    "email" to (firebaseUser.email ?: ""),
                    "phoneNumber" to (firebaseUser.phoneNumber ?: "")
                )
                val legacyBlocked = existingData["blockedUsers"] as? List<*>
                if (legacyBlocked != null) {
                    val privateExisting = privateRef.get().await()
                    if (!privateExisting.exists() || !privateExisting.contains("blockedUsers")) {
                        privateData["blockedUsers"] = legacyBlocked.filterIsInstance<String>()
                    }
                }
                privateRef.set(privateData, SetOptions.merge()).await()
                if (existingData.keys.any { it == "email" || it == "phoneNumber" || it == "blockedUsers" }) {
                    try {
                        docRef.update(
                            mapOf(
                                "email" to FieldValue.delete(),
                                "phoneNumber" to FieldValue.delete(),
                                "blockedUsers" to FieldValue.delete()
                            )
                        ).await()
                    } catch (_: Exception) {
                        // Best-effort scrub; next sync retries
                    }
                }
            } catch (_: Exception) {
                // Private sync is best-effort so presence still updates; retried on next sync
            }

            if (existing.exists()) {
                val data = existingData
                val existingUsername = (data["username"] as? String)?.trim().orEmpty()
                if (existingUsername.isNotBlank()) {
                    // Fast path for returning users: update online status and timestamp on both profile and presence doc
                    docRef.update(
                        mapOf(
                            "isOnline" to isOnline,
                            "lastSeen" to now,
                            "updatedAt" to now
                        )
                    ).await()
                    try {
                        docRef.collection("status").document("presence").set(
                            mapOf(
                                "isOnline" to isOnline,
                                "lastSeen" to now
                            ),
                            SetOptions.merge()
                        ).await()
                    } catch (_: Exception) {}
                    return
                }
            }

            val baseUsername = firebaseUser.email?.substringBefore("@")
                ?.filter { it.isLetterOrDigit() || it == '_' }
                ?.lowercase()
                ?.ifBlank { "user" } ?: "user"

            val profile = if (existing.exists()) {
                val data = existing.data ?: emptyMap()
                val currentDisplayName = data["displayName"] as? String ?: firebaseUser.displayName ?: "User"
                val currentBio = data["bio"] as? String ?: "Available"
                val currentAvatarId = (data["avatarId"] as? Number)?.toInt() ?: 0
                val generatedUsername = generateUniqueDefaultUsername(baseUsername, uid)
                UserProfile(
                    id = uid,
                    uid = uid,
                    email = firebaseUser.email ?: "",
                    displayName = currentDisplayName,
                    username = generatedUsername,
                    usernameNormalized = generatedUsername.lowercase(),
                    avatarId = currentAvatarId,
                    bio = currentBio,
                    phoneNumber = firebaseUser.phoneNumber ?: "",
                    isOnline = isOnline,
                    lastSeen = now,
                    createdAt = (data["createdAt"] as? Number)?.toLong() ?: now,
                    updatedAt = now
                )
            } else {
                val defaultName = firebaseUser.displayName ?: firebaseUser.email?.substringBefore("@") ?: "User"
                val uniqueDefaultUsername = generateUniqueDefaultUsername(baseUsername, uid)
                UserProfile(
                    id = uid,
                    uid = uid,
                    email = firebaseUser.email ?: "",
                    displayName = defaultName,
                    username = uniqueDefaultUsername,
                    usernameNormalized = uniqueDefaultUsername.lowercase(),
                    photoUrl = firebaseUser.photoUrl?.toString() ?: "",
                    bio = "Available",
                    phoneNumber = firebaseUser.phoneNumber ?: "",
                    isOnline = isOnline,
                    lastSeen = now,
                    createdAt = now,
                    updatedAt = now
                )
            }
            docRef.set(profile.toPublicMap(), SetOptions.merge()).await()
            try {
                docRef.collection("status").document("presence").set(
                    mapOf(
                        "isOnline" to isOnline,
                        "lastSeen" to now
                    ),
                    SetOptions.merge()
                ).await()
            } catch (_: Exception) {}
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
        }
    }

    suspend fun updateProfile(displayName: String, username: String, bio: String, avatarId: Int = 0): Pair<Boolean, String?> {
        val uid = requireUserId()
        val docRef = db.collection("users").document(uid)
        val cleanUsername = username.trim().removePrefix("@").filter { it.isLetterOrDigit() || it == '_' }.lowercase()

        if (cleanUsername.isNotBlank()) {
            if (cleanUsername.length < 3) {
                return Pair(false, "Username must be at least 3 characters")
            }
            val isAvailable = isUsernameAvailable(cleanUsername, uid)
            if (!isAvailable) {
                return Pair(false, "Username @$cleanUsername is already taken. Please choose another one.")
            }
        }

        try {
            val updates = mutableMapOf<String, Any>(
                "displayName" to displayName.trim(),
                "bio" to bio.trim(),
                "avatarId" to avatarId,
                "updatedAt" to System.currentTimeMillis()
            )
            if (cleanUsername.isNotBlank()) {
                updates["username"] = cleanUsername
                updates["usernameNormalized"] = cleanUsername
            }
            docRef.update(updates).await()
            // Also keep memberNames in existing conversations synced with the new displayName
            val trimmedName = displayName.trim()
            if (trimmedName.isNotBlank()) {
                try {
                    val convs = db.collection("conversations")
                        .whereArrayContains("visibleFor", uid)
                        .get()
                        .await()
                    convs.documents.forEach { convDoc ->
                        val currentMap = (convDoc.get("memberNames") as? Map<*, *>)
                            ?.mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }
                            ?.toMap()
                            ?.toMutableMap() ?: mutableMapOf()
                        currentMap[uid] = trimmedName
                        convDoc.reference.set(mapOf("memberNames" to currentMap), SetOptions.merge())
                    }
                } catch (_: Exception) {
                    // Best-effort sync
                }
            }
            return Pair(true, null)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            return Pair(false, "Failed to update profile: ${e.message}")
        }
    }

    suspend fun updateProfile(displayName: String, bio: String) {
        updateProfile(displayName = displayName, username = "", bio = bio)
    }

    suspend fun searchUserByUsername(query: String): List<UserProfile> {
        val cleanQuery = query.trim().removePrefix("@").lowercase()
        if (cleanQuery.isBlank()) return emptyList()
        val currentUid = auth.currentUser?.uid ?: ""

        return try {
            val snapshot = db.collection("users")
                .whereGreaterThanOrEqualTo("usernameNormalized", cleanQuery)
                .whereLessThanOrEqualTo("usernameNormalized", cleanQuery + "\uf8ff")
                .limit(20)
                .get()
                .await()

            val results = snapshot.toObjects(UserProfile::class.java).filter { it.uid != currentUid }
            if (results.isNotEmpty()) {
                results
            } else {
                val fallbackSnapshot = db.collection("users").limit(50).get().await()
                fallbackSnapshot.toObjects(UserProfile::class.java).filter { user ->
                    user.uid != currentUid && (
                        user.usernameNormalized.contains(cleanQuery) ||
                        user.username.contains(cleanQuery, ignoreCase = true) ||
                        user.displayName.contains(cleanQuery, ignoreCase = true)
                    )
                }
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "users")
            emptyList()
        }
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> {
        if (uid.isBlank()) return flowOf(null)
        val publicFlow = observePublicProfile(uid)
        if (auth.currentUser?.uid != uid) return publicFlow
        return combine(publicFlow, observePrivateProfile(uid)) { profile, private ->
            if (profile == null || private == null) {
                profile
            } else {
                profile.copy(
                    email = private.email ?: profile.email,
                    phoneNumber = private.phoneNumber ?: profile.phoneNumber,
                    blockedUsers = private.blockedUsers ?: profile.blockedUsers
                )
            }
        }
    }

    private fun observePublicProfile(uid: String): Flow<UserProfile?> = callbackFlow {
        val path = "users/$uid"
        val listener = db.collection("users").document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.GET, path)
                    trySend(null)
                    return@addSnapshotListener
                }
                try {
                    if (snapshot != null && snapshot.exists()) {
                        trySend(snapshot.toObject(UserProfile::class.java))
                    } else {
                        trySend(null)
                    }
                } catch (e: Exception) {
                    trySend(null)
                }
            }
        awaitClose { listener.remove() }
    }

    private fun observePrivateProfile(uid: String): Flow<PrivateProfileFields?> = callbackFlow {
        val listener = privateProfileRef(uid).addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null || !snapshot.exists()) {
                trySend(null)
                return@addSnapshotListener
            }
            try {
                trySend(
                    PrivateProfileFields(
                        email = snapshot.getString("email"),
                        phoneNumber = snapshot.getString("phoneNumber"),
                        blockedUsers = (snapshot.get("blockedUsers") as? List<*>)?.filterIsInstance<String>()
                    )
                )
            } catch (e: Exception) {
                trySend(null)
            }
        }
        awaitClose { listener.remove() }
    }

    suspend fun updatePresence(isOnline: Boolean, explicitUid: String? = null) {
        val uid = explicitUid?.takeIf { it.isNotBlank() } ?: auth.currentUser?.uid ?: return
        val path = "users/$uid/status/presence"
        val now = System.currentTimeMillis()
        val payload = mapOf(
            "isOnline" to isOnline,
            "lastSeen" to now
        )
        try {
            val userRef = db.collection("users").document(uid)
            val presenceRef = userRef.collection("status").document("presence")
            presenceRef.set(payload, SetOptions.merge()).await()
            try {
                userRef.set(payload, SetOptions.merge()).await()
            } catch (_: Exception) {
                // Best-effort sync to parent user profile document
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
        }
    }

    fun observePresence(uid: String): Flow<PresenceStatus> = callbackFlow {
        if (uid.isBlank()) {
            trySend(PresenceStatus.Offline(0L))
            close()
            return@callbackFlow
        }
        val path = "users/$uid/status/presence"
        var statusOnline: Boolean? = null
        var statusLastSeen: Long = 0L
        var profileOnline: Boolean? = null
        var profileLastSeen: Long = 0L

        fun emitCurrentPresence() {
            val isOnline = when {
                statusOnline != null && profileOnline != null -> {
                    if (statusLastSeen >= profileLastSeen) {
                        statusOnline ?: false
                    } else {
                        profileOnline ?: false
                    }
                }
                statusOnline != null -> statusOnline ?: false
                profileOnline != null -> profileOnline ?: false
                else -> false
            }
            val lastSeen = maxOf(statusLastSeen, profileLastSeen)
            trySend(if (isOnline) PresenceStatus.Online else PresenceStatus.Offline(lastSeen))
        }

        val presenceListener = db.collection("users").document(uid)
            .collection("status").document("presence")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.GET, path)
                    return@addSnapshotListener
                }
                if (snapshot != null && snapshot.exists()) {
                    statusOnline = snapshot.getBoolean("isOnline") ?: false
                    statusLastSeen = snapshot.getLong("lastSeen") ?: 0L
                }
                emitCurrentPresence()
            }

        val profileListener = db.collection("users").document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    return@addSnapshotListener
                }
                if (snapshot != null && snapshot.exists()) {
                    profileOnline = snapshot.getBoolean("isOnline") ?: false
                    profileLastSeen = snapshot.getLong("lastSeen") ?: 0L
                }
                emitCurrentPresence()
            }

        awaitClose {
            presenceListener.remove()
            profileListener.remove()
        }
    }.distinctUntilChanged()

    fun observeAnyMemberOnline(uids: List<String>): Flow<PresenceStatus> {
        val cleanUids = uids.filter { it.isNotBlank() }.distinct().take(10)
        if (cleanUids.isEmpty()) return flowOf(PresenceStatus.Offline(0L))
        if (cleanUids.size == 1) return observePresence(cleanUids.first())
        return combine(cleanUids.map { observePresence(it) }) { states ->
            val online = states.any { it == PresenceStatus.Online }
            val lastSeen = states.mapNotNull {
                if (it is PresenceStatus.Offline) it.lastSeen else null
            }.maxOrNull() ?: 0L
            if (online) PresenceStatus.Online else PresenceStatus.Offline(lastSeen)
        }.distinctUntilChanged()
    }

    suspend fun getAllUsers(): List<UserProfile> {
        val path = "users"
        return try {
            val snapshot = db.collection(path).limit(50).get().await()
            snapshot.toObjects(UserProfile::class.java)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            emptyList()
        }
    }

    // --- Conversations ---

    fun observeConversations(userId: String): Flow<List<Conversation>> = callbackFlow {
        if (userId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val path = "conversations"
        val listener = db.collection(path)
            .whereArrayContains("visibleFor", userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                try {
                    val list = (snapshot?.toObjects(Conversation::class.java) ?: emptyList())
                        .filter { conv ->
                            val deletedAt = conv.deletedAt[userId] ?: 0L
                            deletedAt == 0L || conv.lastMessageTimestamp > deletedAt
                        }
                    val sorted = list.sortedWith(
                        compareByDescending<Conversation> { it.pinnedBy.contains(userId) }
                            .thenByDescending { it.lastMessageTimestamp }
                    )
                    trySend(sorted)
                } catch (e: Exception) {
                    trySend(emptyList())
                }
            }
        awaitClose { listener.remove() }
    }

    private suspend fun revealDeletedConversation(conversationId: String, uid: String) {
        try {
            db.collection("conversations").document(conversationId)
                .set(mapOf("deletedAt" to mapOf(uid to 0L)), SetOptions.merge())
                .await()
        } catch (_: Exception) {
            // Best-effort: new messages also bring a hidden chat back automatically
        }
    }

    suspend fun createDirectConversation(contactName: String): Conversation {
        val currentUid = requireUserId()
        val currentName = auth.currentUser?.displayName ?: "User"
        val cleanName = contactName.trim().ifBlank { "Contact" }
        val partnerUid = "usr_" + kotlin.math.abs(cleanName.lowercase().hashCode())

        // Symmetrical conversation ID for direct chats
        val convId = if (currentUid < partnerUid) "dm_${currentUid}_${partnerUid}" else "dm_${partnerUid}_${currentUid}"
        val docRef = db.collection("conversations").document(convId)

        val existing = try {
            docRef.get().await()
        } catch (e: Exception) {
            null
        }

        if (existing != null && existing.exists()) {
            val existingConv = existing.toObject(Conversation::class.java)
            if (existingConv != null) {
                if ((existingConv.deletedAt[currentUid] ?: 0L) != 0L) {
                    revealDeletedConversation(convId, currentUid)
                }
                return existingConv
            }
        }

        val conv = Conversation(
            id = convId,
            title = cleanName,
            isGroup = false,
            memberUids = listOf(currentUid, partnerUid),
            visibleFor = listOf(currentUid, partnerUid),
            memberNames = mapOf(
                currentUid to currentName,
                partnerUid to cleanName
            ),
            lastMessageText = "Conversation started",
            lastMessageSenderName = currentName,
            lastMessageSenderUid = currentUid,
            lastMessageTimestamp = System.currentTimeMillis(),
            category = "Direct"
        )
        try {
            docRef.set(conv).await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
        }
        return conv
    }

    suspend fun createDirectConversation(partnerUser: UserProfile): Conversation {
        val currentUid = requireUserId()
        val currentName = resolveCurrentUserDisplayName(currentUid)
        val partnerUid = partnerUser.uid

        // Symmetrical conversation ID for direct chats
        val convId = if (currentUid < partnerUid) "dm_${currentUid}_${partnerUid}" else "dm_${partnerUid}_${currentUid}"
        val docRef = db.collection("conversations").document(convId)

        val existing = try {
            docRef.get().await()
        } catch (e: Exception) {
            null
        }

        if (existing != null && existing.exists()) {
            val existingConv = existing.toObject(Conversation::class.java)
            if (existingConv != null) {
                if ((existingConv.deletedAt[currentUid] ?: 0L) != 0L) {
                    revealDeletedConversation(convId, currentUid)
                }
                return existingConv
            }
            return Conversation(id = convId)
        }

        val convTitle = partnerUser.displayName.ifBlank {
            partnerUser.username.ifBlank { "Contact" }
        }

        val conv = Conversation(
            id = convId,
            title = convTitle,
            isGroup = false,
            memberUids = listOf(currentUid, partnerUid),
            visibleFor = listOf(currentUid, partnerUid),
            memberNames = mapOf(
                currentUid to currentName,
                partnerUid to convTitle
            ),
            lastMessageText = "Conversation started",
            lastMessageSenderName = currentName,
            lastMessageSenderUid = currentUid,
            lastMessageTimestamp = System.currentTimeMillis(),
            category = "Direct"
        )
        try {
            docRef.set(conv).await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
        }
        return conv
    }

    suspend fun createGroupConversation(title: String, memberUids: List<String>, memberNames: Map<String, String>): Conversation {
        val currentUid = requireUserId()
        val currentName = resolveCurrentUserDisplayName(currentUid)
        val allMembers = (memberUids + currentUid).distinct()
        val allNames = memberNames + (currentUid to currentName)
        val convId = "group_${UUID.randomUUID()}"
        val docRef = db.collection("conversations").document(convId)

        val group = Conversation(
            id = convId,
            title = title,
            isGroup = true,
            memberUids = allMembers,
            visibleFor = allMembers,
            memberNames = allNames,
            groupAdminUids = listOf(currentUid),
            lastMessageText = "Group created",
            lastMessageSenderName = currentName,
            lastMessageSenderUid = currentUid,
            lastMessageTimestamp = System.currentTimeMillis(),
            category = "Groups"
        )
        try {
            docRef.set(group).await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
        }
        return group
    }

    fun observeConversation(conversationId: String): Flow<Conversation?> = callbackFlow {
        if (conversationId.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val path = "conversations/$conversationId"
        val listener = db.collection("conversations").document(conversationId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.GET, path)
                    trySend(null)
                    return@addSnapshotListener
                }
                try {
                    if (snapshot != null && snapshot.exists()) {
                        trySend(snapshot.toObject(Conversation::class.java))
                    } else {
                        trySend(null)
                    }
                } catch (e: Exception) {
                    trySend(null)
                }
            }
        awaitClose { listener.remove() }
    }

    suspend fun addMembersToGroup(conversationId: String, newUsers: List<UserProfile>) {
        if (conversationId.isBlank() || newUsers.isEmpty()) return
        val path = "conversations/$conversationId"
        val docRef = db.collection("conversations").document(conversationId)
        try {
            val snapshot = docRef.get().await()
            val existingConv = snapshot.toObject(Conversation::class.java) ?: return
            val updatedUids = (existingConv.memberUids + newUsers.map { it.uid }).distinct()
            val updatedNames = existingConv.memberNames.toMutableMap()
            newUsers.forEach { user ->
                val cleanName = user.displayName.ifBlank { user.username.ifBlank { "Member" } }
                updatedNames[user.uid] = cleanName
            }
            docRef.set(
                mapOf(
                    "memberUids" to updatedUids,
                    "visibleFor" to updatedUids,
                    "memberNames" to updatedNames
                ),
                SetOptions.merge()
            ).await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
        }
    }

    // --- Messages ---

    fun observeMessages(conversationId: String): Flow<List<ChatMessage>> {
        if (conversationId.isBlank()) return flowOf(emptyList())
        val uid = auth.currentUser?.uid ?: ""
        val clearedAtFlow = observeConversation(conversationId)
            .map { it?.clearedAt?.get(uid) ?: 0L }
            .distinctUntilChanged()
        return combine(observeRawMessages(conversationId), clearedAtFlow) { messages, clearedAt ->
            messages.filter { msg ->
                !msg.deletedFor.contains(uid) && msg.timestamp > clearedAt
            }
        }
    }

    private fun observeRawMessages(conversationId: String): Flow<List<ChatMessage>> = callbackFlow {
        val path = "conversations/$conversationId/messages"
        val listener = db.collection("conversations")
            .document(conversationId)
            .collection("messages")
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .limit(100)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                try {
                    val messages = snapshot?.toObjects(ChatMessage::class.java) ?: emptyList()
                    trySend(messages)
                } catch (e: Exception) {
                    trySend(emptyList())
                }
            }
        awaitClose { listener.remove() }
    }

    suspend fun sendMessage(
        conversationId: String,
        text: String,
        replyToMessageId: String = "",
        replyToSenderName: String = "",
        replyToText: String = "",
        imageBase64: String = "",
        isForwarded: Boolean = false
    ): ChatMessage {
        val currentUid = requireUserId()
        val currentName = resolveCurrentUserDisplayName(currentUid)
        val messageId = "msg_${UUID.randomUUID()}"
        val now = System.currentTimeMillis()

        val displayPreview = when {
            imageBase64.isNotBlank() && text.isBlank() -> "📷 Photo"
            else -> text.trim()
        }

        val chatMessage = ChatMessage(
            id = messageId,
            conversationId = conversationId,
            senderUid = currentUid,
            senderName = currentName,
            text = text.trim(),
            timestamp = now,
            isEncrypted = false,
            replyToMessageId = replyToMessageId,
            replyToSenderName = replyToSenderName,
            replyToText = replyToText,
            isEdited = false,
            isForwarded = isForwarded,
            imageBase64 = imageBase64
        )

        val messageRef = db.collection("conversations")
            .document(conversationId)
            .collection("messages")
            .document(messageId)

        val convRef = db.collection("conversations").document(conversationId)

        try {
            messageRef.set(chatMessage).await()
            try {
                convRef.set(
                    mapOf(
                        "lastMessageText" to displayPreview,
                        "lastMessageSenderName" to currentName,
                        "lastMessageSenderUid" to currentUid,
                        "lastMessageTimestamp" to now,
                        "lastReadTimestamps" to mapOf(currentUid to now)
                    ),
                    SetOptions.merge()
                ).await()
            } catch (convEx: Exception) {
                // Non-fatal if last message sync fails
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, messageRef.path)
        }
        return chatMessage
    }

    suspend fun editMessage(conversationId: String, messageId: String, newText: String) {
        if (conversationId.isBlank() || messageId.isBlank() || newText.isBlank()) return
        val trimmedText = newText.trim()
        val path = "conversations/$conversationId/messages/$messageId"
        try {
            val convRef = db.collection("conversations").document(conversationId)
            convRef.collection("messages")
                .document(messageId)
                .update(
                    mapOf(
                        "text" to trimmedText,
                        "isEdited" to true
                    )
                )
                .await()

            // Best-effort sync of conversation's pinnedMessageText & lastMessageText if this message is pinned or latest
            try {
                val convSnap = convRef.get().await()
                val updates = mutableMapOf<String, Any>()
                if (convSnap.getString("pinnedMessageId") == messageId) {
                    updates["pinnedMessageText"] = trimmedText
                }
                val latestSnap = convRef.collection("messages")
                    .orderBy("timestamp", Query.Direction.DESCENDING)
                    .limit(1)
                    .get()
                    .await()
                val latestDoc = latestSnap.documents.firstOrNull()
                if (latestDoc != null && latestDoc.id == messageId) {
                    updates["lastMessageText"] = trimmedText
                }
                if (updates.isNotEmpty()) {
                    convRef.set(updates, SetOptions.merge()).await()
                }
            } catch (_: Exception) {
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
        }
    }

    suspend fun markConversationRead(conversationId: String) {
        val currentUid = auth.currentUser?.uid ?: return
        if (conversationId.isBlank()) return
        val path = "conversations/$conversationId"
        try {
            db.collection("conversations")
                .document(conversationId)
                .set(
                    mapOf("lastReadTimestamps" to mapOf(currentUid to System.currentTimeMillis())),
                    SetOptions.merge()
                )
                .await()
        } catch (e: Exception) {
            // Best-effort read receipt update
        }
    }

    suspend fun pinMessageInConversation(conversationId: String, message: ChatMessage?) {
        if (conversationId.isBlank()) return
        val path = "conversations/$conversationId"
        try {
            val preview = if (message == null) "" else {
                when {
                    message.text.isNotBlank() -> message.text
                    message.imageBase64.isNotBlank() -> "📷 Photo"
                    else -> "Pinned message"
                }
            }
            db.collection("conversations")
                .document(conversationId)
                .update(
                    mapOf(
                        "pinnedMessageId" to (message?.id ?: ""),
                        "pinnedMessageText" to preview,
                        "pinnedMessageSender" to (message?.senderName ?: "")
                    )
                )
                .await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
        }
    }

    suspend fun renameGroup(conversationId: String, newTitle: String) {
        if (conversationId.isBlank() || newTitle.isBlank()) return
        val path = "conversations/$conversationId"
        try {
            db.collection("conversations")
                .document(conversationId)
                .update("title", newTitle.trim())
                .await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
        }
    }

    suspend fun removeMemberFromGroup(conversationId: String, memberUid: String) {
        if (conversationId.isBlank() || memberUid.isBlank()) return
        val path = "conversations/$conversationId"
        val docRef = db.collection("conversations").document(conversationId)
        try {
            val snapshot = docRef.get().await()
            val existingConv = snapshot.toObject(Conversation::class.java) ?: return
            val updatedUids = existingConv.memberUids.filter { it != memberUid }
            val updatedNames = existingConv.memberNames.toMutableMap().apply { remove(memberUid) }
            val updatedAdmins = existingConv.groupAdminUids.filter { it != memberUid }
            docRef.update(
                mapOf(
                    "memberUids" to updatedUids,
                    "visibleFor" to updatedUids,
                    "memberNames" to updatedNames,
                    "groupAdminUids" to updatedAdmins
                )
            ).await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
        }
    }

    suspend fun leaveGroup(conversationId: String) {
        val currentUid = auth.currentUser?.uid ?: return
        removeMemberFromGroup(conversationId, currentUid)
    }

    suspend fun toggleBlockUser(targetUid: String, shouldBlock: Boolean) {
        val currentUid = auth.currentUser?.uid ?: return
        if (targetUid.isBlank()) return
        val path = "users/$currentUid/private/profile"
        val convRef = db.collection("conversations").document(
            if (currentUid < targetUid) "dm_${currentUid}_${targetUid}" else "dm_${targetUid}_${currentUid}"
        )
        suspend fun updateVisibility(blocked: Boolean) {
            try {
                convRef.update(
                    "visibleFor",
                    if (blocked) FieldValue.arrayRemove(targetUid) else FieldValue.arrayUnion(targetUid)
                ).await()
            } catch (e: FirebaseFirestoreException) {
                // Legacy name-hashed direct chats have no canonical dm_ document.
                if (e.code != FirebaseFirestoreException.Code.NOT_FOUND) throw e
            }
        }
        try {
            if (shouldBlock) {
                // Hide the preview first; the blocked user must not keep seeing it while the block write lands.
                updateVisibility(true)
            }
            val updateVal = if (shouldBlock) {
                FieldValue.arrayUnion(targetUid)
            } else {
                FieldValue.arrayRemove(targetUid)
            }
            privateProfileRef(currentUid)
                .set(mapOf("blockedUsers" to updateVal), SetOptions.merge())
                .await()
            if (!shouldBlock) {
                // Rules only allow re-adding a member after the unblock write is visible.
                updateVisibility(false)
            }
        } catch (e: Exception) {
            // Best-effort rollback of list visibility if only one half of the change succeeded.
            try {
                updateVisibility(!shouldBlock)
            } catch (_: Exception) {}
            handleFirestoreError(e, OperationType.UPDATE, path)
        }
    }

    suspend fun addReaction(conversationId: String, messageId: String, emoji: String) {
        val path = "conversations/$conversationId/messages/$messageId"
        try {
            db.collection("conversations")
                .document(conversationId)
                .collection("messages")
                .document(messageId)
                .update("reaction", emoji)
                .await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
        }
    }

    // --- Realtime Typing Indicators ---

    fun observeTypingStatus(conversationId: String): Flow<Map<String, Boolean>> = callbackFlow {
        if (conversationId.isBlank()) {
            trySend(emptyMap())
            close()
            return@callbackFlow
        }
        val path = "conversations/$conversationId/typing"
        val listener = db.collection("conversations")
            .document(conversationId)
            .collection("typing")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    trySend(emptyMap())
                    return@addSnapshotListener
                }
                try {
                    val map = mutableMapOf<String, Boolean>()
                    snapshot?.documents?.forEach { doc ->
                        val isTyping = doc.getBoolean("isTyping") ?: false
                        map[doc.id] = isTyping
                    }
                    trySend(map)
                } catch (e: Exception) {
                    trySend(emptyMap())
                }
            }
        awaitClose { listener.remove() }
    }

    suspend fun setTyping(conversationId: String, isTyping: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        val path = "conversations/$conversationId/typing/$uid"
        try {
            db.collection("conversations")
                .document(conversationId)
                .collection("typing")
                .document(uid)
                .set(
                    mapOf(
                        "isTyping" to isTyping,
                        "updatedAt" to System.currentTimeMillis()
                    ),
                    SetOptions.merge()
                ).await()
        } catch (e: Exception) {
            // Typing status is best-effort transient indicator; do not report or log error
        }
    }

    suspend fun deleteMessage(conversationId: String, messageId: String) {
        if (conversationId.isBlank() || messageId.isBlank()) return
        val path = "conversations/$conversationId/messages/$messageId"
        try {
            val convRef = db.collection("conversations").document(conversationId)
            convRef.collection("messages")
                .document(messageId)
                .delete()
                .await()

            // Best-effort sync of conversation's lastMessageText & pinnedMessageId after deletion
            try {
                val convSnap = convRef.get().await()
                val updates = mutableMapOf<String, Any>()
                if (convSnap.getString("pinnedMessageId") == messageId) {
                    updates["pinnedMessageId"] = ""
                    updates["pinnedMessageText"] = ""
                    updates["pinnedMessageSender"] = ""
                }
                val latestSnap = convRef.collection("messages")
                    .orderBy("timestamp", Query.Direction.DESCENDING)
                    .limit(1)
                    .get()
                    .await()
                if (latestSnap.isEmpty) {
                    updates["lastMessageText"] = "Message deleted"
                    updates["lastMessageSenderName"] = ""
                    updates["lastMessageSenderUid"] = ""
                } else {
                    val lastMsg = latestSnap.documents.first().toObject(ChatMessage::class.java)
                    if (lastMsg != null) {
                        val preview = when {
                            lastMsg.imageBase64.isNotBlank() && lastMsg.text.isBlank() -> "📷 Photo"
                            lastMsg.voiceDurationSec > 0 && lastMsg.text.isBlank() -> "🎤 Voice message (${lastMsg.voiceDurationSec}s)"
                            else -> lastMsg.text.ifBlank { "Message" }
                        }
                        updates["lastMessageText"] = preview
                        updates["lastMessageSenderName"] = lastMsg.senderName
                        updates["lastMessageSenderUid"] = lastMsg.senderUid
                        updates["lastMessageTimestamp"] = lastMsg.timestamp
                    }
                }
                if (updates.isNotEmpty()) {
                    convRef.set(updates, SetOptions.merge()).await()
                }
            } catch (_: Exception) {
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
        }
    }

    // Hides the message only for the current user; the shared message stays for everyone else.
    suspend fun deleteMessageForMe(conversationId: String, messageId: String) {
        val uid = auth.currentUser?.uid ?: return
        if (conversationId.isBlank() || messageId.isBlank()) return
        val path = "conversations/$conversationId/messages/$messageId"
        try {
            db.collection("conversations")
                .document(conversationId)
                .collection("messages")
                .document(messageId)
                .update("deletedFor", FieldValue.arrayUnion(uid))
                .await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
        }
    }

    suspend fun deleteConversation(conversationId: String) {
        val uid = auth.currentUser?.uid ?: return
        if (conversationId.isBlank()) return
        val path = "conversations/$conversationId"
        val now = System.currentTimeMillis()
        try {
            // Per-user delete: hide the chat (and clear its history) only for this user.
            db.collection("conversations").document(conversationId)
                .set(
                    mapOf(
                        "deletedAt" to mapOf(uid to now),
                        "clearedAt" to mapOf(uid to now)
                    ),
                    SetOptions.merge()
                )
                .await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
        }
    }

    suspend fun toggleMuteConversation(conversationId: String, userId: String, shouldMute: Boolean) {
        if (conversationId.isBlank() || userId.isBlank()) return
        val path = "conversations/$conversationId"
        try {
            val fieldUpdate = if (shouldMute) {
                FieldValue.arrayUnion(userId)
            } else {
                FieldValue.arrayRemove(userId)
            }
            db.collection("conversations")
                .document(conversationId)
                .update("mutedBy", fieldUpdate)
                .await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
        }
    }

    suspend fun togglePinConversation(conversationId: String, userId: String, shouldPin: Boolean) {
        if (conversationId.isBlank() || userId.isBlank()) return
        val path = "conversations/$conversationId"
        try {
            val fieldUpdate = if (shouldPin) {
                FieldValue.arrayUnion(userId)
            } else {
                FieldValue.arrayRemove(userId)
            }
            db.collection("conversations")
                .document(conversationId)
                .update("pinnedBy", fieldUpdate)
                .await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
        }
    }

    suspend fun clearChatHistory(conversationId: String) {
        val uid = auth.currentUser?.uid ?: return
        if (conversationId.isBlank()) return
        val path = "conversations/$conversationId"
        try {
            // Per-user clear: messages stay for other members; this user only sees messages newer than clearedAt.
            db.collection("conversations").document(conversationId)
                .set(
                    mapOf("clearedAt" to mapOf(uid to System.currentTimeMillis())),
                    SetOptions.merge()
                )
                .await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
        }
    }
}
