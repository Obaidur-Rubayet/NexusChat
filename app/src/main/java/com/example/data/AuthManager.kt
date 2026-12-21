package com.example.data

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class AuthManager(private val context: Context) {
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val credentialManager = CredentialManager.create(context)
    private val scope = CoroutineScope(Dispatchers.Main)

    private val _currentUser = MutableStateFlow<FirebaseUser?>(auth.currentUser)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()
    private var silentSignInJob: kotlinx.coroutines.Job? = null

    init {
        auth.addAuthStateListener { firebaseAuth ->
            _currentUser.value = firebaseAuth.currentUser
        }
    }

    fun attemptSilentSignIn(onSuccess: (FirebaseUser) -> Unit, onUnauthenticated: () -> Unit) {
        val user = auth.currentUser
        if (user != null) {
            _currentUser.value = user
            onSuccess(user)
            return
        }

        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (e: Exception) {
            Log.w(TAG, "Web client ID not found: ${e.message}")
            onUnauthenticated()
            return
        }

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        silentSignInJob?.cancel()
        silentSignInJob = scope.launch(Dispatchers.IO) {
            try {
                val result = credentialManager.getCredential(context, request)
                val credential = result.credential
                if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                    val authResult = auth.signInWithCredential(authCredential).await()
                    val signedInUser = authResult.user
                    if (signedInUser != null) {
                        _currentUser.value = signedInUser
                    }
                    withContext(Dispatchers.Main) {
                        if (signedInUser != null) {
                            onSuccess(signedInUser)
                        } else {
                            onUnauthenticated()
                        }
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        onUnauthenticated()
                    }
                }
            } catch (e: NoCredentialException) {
                Log.d(TAG, "No existing credentials for silent sign-in")
                withContext(Dispatchers.Main) {
                    onUnauthenticated()
                }
            } catch (e: Exception) {
                Log.d(TAG, "Silent sign in skipped: ${e.message}")
                withContext(Dispatchers.Main) {
                    onUnauthenticated()
                }
            }
        }
    }

    fun signInWithGoogle(
        activity: Activity,
        onSuccess: (FirebaseUser) -> Unit,
        onError: (String) -> Unit,
        onCancelled: () -> Unit
    ) {
        // Cancel any ongoing silent sign-in request so CredentialManager doesn't queue or delay the interactive picker
        silentSignInJob?.cancel()

        val existingUser = auth.currentUser
        if (existingUser != null) {
            _currentUser.value = existingUser
            onSuccess(existingUser)
            return
        }

        val clientId = try {
            activity.getString(R.string.default_web_client_id)
        } catch (e: Exception) {
            onError("Google Sign-In configuration missing: default_web_client_id not found")
            return
        }

        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        scope.launch {
            try {
                val result = credentialManager.getCredential(activity, request)
                val credential = result.credential
                if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                    val authResult = withContext(Dispatchers.IO) {
                        auth.signInWithCredential(authCredential).await()
                    }
                    val user = authResult.user
                    if (user != null) {
                        // Immediately publish the authenticated user so the UI navigates without waiting for AuthStateListener
                        _currentUser.value = user
                        onSuccess(user)
                    } else {
                        onError("User was null after Google authentication")
                    }
                } else {
                    onError("Unexpected credential type returned from Google")
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
                onCancelled()
            } catch (e: Exception) {
                Log.e(TAG, "Google Sign-In failed", e)
                onError(e.localizedMessage ?: "Google Sign-In failed")
            }
        }
    }

    fun signOut(onComplete: () -> Unit) {
        // Clear the Credential Manager state BEFORE signing out, otherwise the SignInScreen
        // that appears immediately can silently auto-select the previous Google account.
        silentSignInJob?.cancel()
        scope.launch {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.e(TAG, "Failed to clear credential state", e)
            } finally {
                auth.signOut()
                onComplete()
            }
        }
    }

    companion object {
        private const val TAG = "AuthManager"
    }
}
