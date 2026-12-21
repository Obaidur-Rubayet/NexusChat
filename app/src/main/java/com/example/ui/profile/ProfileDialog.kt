package com.example.ui.profile

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.AuthManager
import com.example.data.ChatRepository
import com.example.model.UserProfile
import com.example.ui.components.AvatarDisplay
import com.example.ui.theme.NexusBlue
import com.example.ui.theme.NexusCyan
import com.example.ui.theme.StatusOnline
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ProfileDialog(
    userProfile: UserProfile?,
    currentUserId: String,
    authManager: AuthManager,
    chatRepository: ChatRepository,
    onDismiss: () -> Unit,
    onSignedOut: () -> Unit
) {
    BackHandler {
        onDismiss()
    }

    val scope = rememberCoroutineScope()
    var displayName by remember { mutableStateOf(userProfile?.displayName.orEmpty()) }
    var username by remember { mutableStateOf(userProfile?.username.orEmpty()) }
    var bio by remember { mutableStateOf(userProfile?.bio ?: "Available") }
    var selectedAvatarId by remember { mutableIntStateOf(userProfile?.avatarId ?: 0) }
    var hasSyncedInitialProfile by remember { mutableStateOf(userProfile != null) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(userProfile) {
        if (userProfile != null && !hasSyncedInitialProfile) {
            if (displayName.isBlank()) displayName = userProfile.displayName
            if (username.isBlank()) username = userProfile.username
            if (bio == "Available" && userProfile.bio.isNotBlank()) bio = userProfile.bio
            selectedAvatarId = userProfile.avatarId
            hasSyncedInitialProfile = true
        }
    }

    // Username uniqueness checking state
    var isCheckingUsername by remember { mutableStateOf(false) }
    var isUsernameAvailable by remember { mutableStateOf<Boolean?>(null) }

    val cleanInputUsername = username.trim().removePrefix("@").filter { it.isLetterOrDigit() || it == '_' }.lowercase()
    val initialCleanUsername = userProfile?.username.orEmpty().lowercase()

    LaunchedEffect(cleanInputUsername) {
        if (cleanInputUsername.isBlank()) {
            isUsernameAvailable = null
            isCheckingUsername = false
        } else if (cleanInputUsername == initialCleanUsername) {
            isUsernameAvailable = true
            isCheckingUsername = false
        } else if (cleanInputUsername.length < 3) {
            isUsernameAvailable = false
            isCheckingUsername = false
        } else {
            isCheckingUsername = true
            delay(350)
            val available = chatRepository.isUsernameAvailable(cleanInputUsername, currentUserId)
            isUsernameAvailable = available
            isCheckingUsername = false
        }
    }

    val isSaveEnabled = !isSaving && displayName.isNotBlank() &&
            !isCheckingUsername &&
            (isUsernameAvailable != false || cleanInputUsername == initialCleanUsername)

    // Full-screen top-anchored Surface so the layout NEVER jumps or re-centers when the keyboard opens or switches fields
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Fixed Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    com.example.ui.theme.Soft3DIconTile(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Close",
                        tileSize = 38.dp,
                        iconSize = 19.dp,
                        cornerRadius = 11.dp,
                        onClick = onDismiss
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Account & Profile",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(end = 4.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                try {
                                    chatRepository.updatePresence(false, currentUserId)
                                } catch (_: Exception) {}
                                authManager.signOut {
                                    onDismiss()
                                    onSignedOut()
                                }
                            }
                        },
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("sign_out_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(11.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.ExitToApp,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Sign Out",
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                isSaving = true
                                errorMessage = null
                                val finalUsername = cleanInputUsername
                                val finalAvatarId = selectedAvatarId
                                val (success, err) = chatRepository.updateProfile(
                                    displayName,
                                    finalUsername,
                                    bio,
                                    finalAvatarId
                                )
                                isSaving = false
                                if (success) {
                                    onDismiss()
                                } else {
                                    errorMessage = err ?: "Could not update profile."
                                }
                            }
                        },
                        enabled = isSaveEnabled,
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("save_profile_button"),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(11.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NexusCyan,
                            contentColor = Color.White
                        )
                    ) {
                        Text(
                            text = if (isSaving) "Saving..." else "Save",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            // Fixed-height Avatar Strip (NEVER changes height or position when tapping text fields)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Choose Avatar (Swipe left/right)",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (userProfile?.username?.isNotBlank() == true) {
                        Text(
                            text = "@${userProfile.username}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = NexusCyan
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(count = 20, key = { it }) { id ->
                        val isSelected = id == selectedAvatarId
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(com.example.ui.theme.SoftTileColor)
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) NexusCyan else Color.White.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(15.dp)
                                )
                                .clickable { selectedAvatarId = id }
                        ) {
                            AvatarDisplay(
                                avatarId = id,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            // Form Fields (Anchored directly below the fixed avatar row — zero scroll jumping)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                if (errorMessage != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = errorMessage ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedTextField(
                    value = displayName,
                    onValueChange = {
                        displayName = it
                        errorMessage = null
                    },
                    label = { Text("Display Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NexusCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_display_name_input")
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = username,
                    onValueChange = { input ->
                        username = input.filter { it.isLetterOrDigit() || it == '@' || it == '_' }.lowercase()
                        errorMessage = null
                    },
                    label = { Text("Unique Username (@handle)") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.AlternateEmail,
                            contentDescription = null,
                            tint = NexusCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (isCheckingUsername) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = NexusCyan
                            )
                        } else if (cleanInputUsername.length >= 3 && cleanInputUsername != initialCleanUsername) {
                            if (isUsernameAvailable == true) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Available",
                                    tint = StatusOnline,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else if (isUsernameAvailable == false) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Taken",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    },
                    isError = isUsernameAvailable == false && cleanInputUsername != initialCleanUsername,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = if (isUsernameAvailable == true) StatusOnline else NexusCyan,
                        errorBorderColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_username_input")
                )

                // Fixed-height 1-line username status row so height never changes on focus or keystroke
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp)
                        .padding(start = 4.dp, top = 2.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    val statusPair = when {
                        cleanInputUsername.isNotBlank() && cleanInputUsername.length < 3 ->
                            "Minimum 3 characters" to MaterialTheme.colorScheme.error
                        isCheckingUsername ->
                            "Checking availability..." to MaterialTheme.colorScheme.onSurfaceVariant
                        cleanInputUsername == initialCleanUsername && cleanInputUsername.isNotBlank() ->
                            "Your current unique username" to NexusCyan
                        isUsernameAvailable == true ->
                            "✓ @$cleanInputUsername is available!" to StatusOnline
                        isUsernameAvailable == false ->
                            "✗ @$cleanInputUsername is already taken" to MaterialTheme.colorScheme.error
                        else ->
                            "Each user must have a unique username" to MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(
                        text = statusPair.first,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusPair.second,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("Status / Bio") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NexusCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_bio_input")
                )
            }
        }
    }
}
