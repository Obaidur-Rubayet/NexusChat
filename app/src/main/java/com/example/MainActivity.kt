package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AuthManager
import com.example.data.ChatRepository
import com.example.model.Conversation
import com.example.service.ChatSyncService
import com.example.ui.auth.SignInScreen
import com.example.ui.chat.ChatDetailScreen
import com.example.ui.chat.ConversationListScreen
import com.example.ui.components.NotificationData
import com.example.ui.components.TopNotificationBanner
import com.example.ui.profile.ProfileDialog
import com.example.ui.theme.NexusChatTheme
import com.example.util.NotificationHelper
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private lateinit var authManager: AuthManager
    private lateinit var chatRepository: ChatRepository
    private val pendingConversationId = mutableStateOf<String?>(null)

    private fun extractValidatedConversationId(intent: Intent?): String? {
        val raw = intent?.getStringExtra("conversation_id")?.trim() ?: return null
        // Allow only valid alphanumeric, underscore, or hyphen conversation IDs up to 128 chars (CWE-20)
        val validPattern = Regex("^[a-zA-Z0-9_-]{1,128}$")
        return if (validPattern.matches(raw)) raw else null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        NotificationHelper.createNotificationChannel(this)

        pendingConversationId.value = extractValidatedConversationId(intent)

        authManager = AuthManager(this)
        chatRepository = ChatRepository(this)

        val themePrefs = getSharedPreferences("nexus_theme_prefs", Context.MODE_PRIVATE)
        val initialDark = themePrefs.getBoolean("dark_mode_soft_v1", false)

        setContent {
            var isDarkTheme by remember { mutableStateOf(initialDark) }
            NexusChatTheme(darkTheme = isDarkTheme) {
                NexusChatRoot(
                    authManager = authManager,
                    chatRepository = chatRepository,
                    pendingConversationId = pendingConversationId.value,
                    onClearPendingConversation = { pendingConversationId.value = null },
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = {
                        val next = !isDarkTheme
                        isDarkTheme = next
                        themePrefs.edit().putBoolean("dark_mode_soft_v1", next).apply()
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        ChatSyncService.isAppInForeground = true
        val uid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
        if (uid != null) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    chatRepository.updatePresence(true, uid)
                } catch (_: Exception) {}
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ChatSyncService.isAppInForeground = true
    }

    override fun onStop() {
        super.onStop()
        ChatSyncService.isAppInForeground = false
        ChatSyncService.activeConversationId = null
        // WhatsApp style: mark offline (last seen) when the app goes to the background
        val uid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
        if (uid != null) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    chatRepository.updatePresence(false, uid)
                } catch (_: Exception) {}
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        ChatSyncService.isAppInForeground = false
        ChatSyncService.activeConversationId = null
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val convId = extractValidatedConversationId(intent)
        if (convId != null) {
            pendingConversationId.value = convId
        }
    }
}

@Composable
fun NexusChatRoot(
    authManager: AuthManager,
    chatRepository: ChatRepository,
    pendingConversationId: String?,
    onClearPendingConversation: () -> Unit,
    isDarkTheme: Boolean = true,
    onToggleTheme: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val currentUser by authManager.currentUser.collectAsStateWithLifecycle()

    if (currentUser == null) {
        SignInScreen(
            authManager = authManager,
            onAuthSuccess = { /* authStateListener automatically triggers recomposition */ },
            isDarkTheme = isDarkTheme,
            modifier = modifier
        )
    } else {
        NexusChatAuthenticated(
            currentUser = currentUser!!,
            authManager = authManager,
            chatRepository = chatRepository,
            pendingConversationId = pendingConversationId,
            onClearPendingConversation = onClearPendingConversation,
            isDarkTheme = isDarkTheme,
            onToggleTheme = onToggleTheme,
            modifier = modifier
        )
    }
}

@Composable
fun NexusChatAuthenticated(
    currentUser: FirebaseUser,
    authManager: AuthManager,
    chatRepository: ChatRepository,
    pendingConversationId: String?,
    onClearPendingConversation: () -> Unit,
    isDarkTheme: Boolean = true,
    onToggleTheme: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedConversation by remember { mutableStateOf<Conversation?>(null) }
    var showProfileDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    var topNotification by remember { mutableStateOf<NotificationData?>(null) }

    // Request Notification permission for Android 13+
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Permission granted or denied */ }

    LaunchedEffect(Unit) {
        // Allow initial Compose frame and SurfaceSyncGroup transaction to complete cleanly
        delay(800L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasPerm) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        // Start 24/7 background message sync service
        ChatSyncService.start(context)
    }

    LaunchedEffect(selectedConversation?.id) {
        ChatSyncService.activeConversationId = selectedConversation?.id
    }

    val userProfileFlow = remember(currentUser.uid, chatRepository) {
        chatRepository.observeUserProfile(currentUser.uid)
    }
    val userProfile by userProfileFlow.collectAsStateWithLifecycle(initialValue = null)

    val conversationsFlow = remember(currentUser.uid, chatRepository) {
        chatRepository.observeConversations(currentUser.uid)
    }
    val conversationsState by conversationsFlow.collectAsStateWithLifecycle(initialValue = null)
    val conversations = conversationsState ?: emptyList()

    val appStartTime = remember { System.currentTimeMillis() }
    var isInitialConversationsLoaded by remember { mutableStateOf(false) }
    var lastSeenTimestamps by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }

    // If a notification was clicked to open a specific conversation
    LaunchedEffect(pendingConversationId, conversations) {
        if (!pendingConversationId.isNullOrBlank() && conversations.isNotEmpty()) {
            val target = conversations.firstOrNull { it.id == pendingConversationId }
            if (target != null) {
                selectedConversation = target
                onClearPendingConversation()
            }
        }
    }

    LaunchedEffect(conversationsState) {
        val currentConversations = conversationsState ?: return@LaunchedEffect

        if (!isInitialConversationsLoaded) {
            // First time loading from Firestore: record all existing conversation timestamps so we don't notify on app start
            lastSeenTimestamps = currentConversations.associate { it.id to it.lastMessageTimestamp }
            isInitialConversationsLoaded = true
            return@LaunchedEffect
        }

        currentConversations.forEach { conv ->
            val prevTime = lastSeenTimestamps[conv.id]

            // A new message has arrived if timestamp advanced or brand-new conversation appeared
            val isNewMessage = if (prevTime == null) {
                conv.lastMessageTimestamp >= (appStartTime - 10000L) && conv.lastMessageText.isNotBlank()
            } else {
                conv.lastMessageTimestamp > prevTime && conv.lastMessageText.isNotBlank()
            }

            if (isNewMessage) {
                val isPlaceholder = conv.lastMessageText == "Conversation started" ||
                        conv.lastMessageText == "Group created" ||
                        conv.lastMessageText == "Messages cleared" ||
                        conv.lastMessageText == "Message deleted"

                val isMyMessage = if (conv.lastMessageSenderUid.isNotBlank()) {
                    conv.lastMessageSenderUid == currentUser.uid
                } else {
                    val myName = userProfile?.displayName ?: currentUser.displayName ?: ""
                    myName.isNotBlank() && myName != "User" && conv.lastMessageSenderName == myName
                }

                val isMuted = conv.mutedBy.contains(currentUser.uid)
                val isCurrentChatOpen = selectedConversation?.id == conv.id

                if (!isPlaceholder && !isMyMessage && !isMuted && !isCurrentChatOpen) {
                    val cleanTitle = if (conv.isGroupChat) {
                        conv.title.ifBlank { "Group Room" }
                    } else {
                        val partner = conv.memberNames.entries.firstOrNull { it.key != currentUser.uid }?.value
                        val name = partner ?: conv.title
                        if (name.contains("@")) name.substringBefore("@") else name.ifBlank { "Direct Chat" }
                    }
                    val senderName = if (conv.lastMessageSenderName.contains("@")) {
                        conv.lastMessageSenderName.substringBefore("@")
                    } else conv.lastMessageSenderName.ifBlank { "Someone" }

                    val notif = NotificationData(
                        id = "${conv.id}_${conv.lastMessageTimestamp}",
                        title = cleanTitle,
                        message = "$senderName: ${conv.lastMessageText}",
                        conversationId = conv.id,
                        isSent = false
                    )
                    topNotification = notif
                    NotificationHelper.showMessageNotification(
                        context = context,
                        conversationId = conv.id,
                        title = cleanTitle,
                        message = "$senderName: ${conv.lastMessageText}",
                        notificationId = Math.abs(conv.id.hashCode()),
                        messageTimestamp = conv.lastMessageTimestamp
                    )
                }
            }
        }
        lastSeenTimestamps = currentConversations.associate { it.id to it.lastMessageTimestamp }
        if (ChatSyncService.isAppInForeground) {
            withContext(Dispatchers.IO) {
                val prefs = context.getSharedPreferences("nexus_chat_sync_prefs", Context.MODE_PRIVATE)
                val editor = prefs.edit()
                currentConversations.forEach { conv ->
                    editor.putLong("seen_${conv.id}", conv.lastMessageTimestamp)
                }
                editor.putBoolean("is_initialized", true)
                editor.apply()
            }
        }
    }

    // Sync profile once on sign-in (WhatsApp sets online/offline automatically from app lifecycle)
    LaunchedEffect(currentUser.uid) {
        withContext(Dispatchers.IO) {
            chatRepository.syncUserProfile(currentUser, isOnline = true)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        when {
            showProfileDialog -> {
                ProfileDialog(
                    userProfile = userProfile,
                    currentUserId = currentUser.uid,
                    authManager = authManager,
                    chatRepository = chatRepository,
                    onDismiss = { showProfileDialog = false },
                    onSignedOut = {
                        ChatSyncService.stop(context)
                        showProfileDialog = false
                        selectedConversation = null
                    }
                )
            }
            selectedConversation != null -> {
                BackHandler {
                    selectedConversation = null
                }
                ChatDetailScreen(
                    conversation = selectedConversation!!,
                    currentUserId = currentUser.uid,
                    chatRepository = chatRepository,
                    onBackClick = { selectedConversation = null },
                    isDarkTheme = isDarkTheme,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                ConversationListScreen(
                    currentUserId = currentUser.uid,
                    chatRepository = chatRepository,
                    onConversationClick = { conv -> selectedConversation = conv },
                    onProfileClick = { showProfileDialog = true },
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = onToggleTheme,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Top Heads-Up Notification Banner
        TopNotificationBanner(
            notification = topNotification,
            onDismiss = { topNotification = null },
            onClick = { convId ->
                val targetConv = conversations.firstOrNull { it.id == convId }
                if (targetConv != null) {
                    showProfileDialog = false
                    selectedConversation = targetConv
                }
            },
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}
