package com.example.roll.cloud

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Unwraps nested ContextWrappers to locate the hosting Activity required by Credential Manager.
 */
tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Sanitizes a Firebase display name for public leaderboard storage (1..40 chars, no email).
 */
fun sanitizePublicDisplayName(raw: String?): String {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed.contains("@")) return "Roller"
    val collapsed = trimmed.replace(Regex("\\s+"), " ")
    return collapsed.take(40).ifBlank { "Roller" }
}

sealed interface AuthResult {
    data class Success(val user: FirebaseUser) : AuthResult
    data object Cancelled : AuthResult
    data object NoCredential : AuthResult
    data class Error(val message: String) : AuthResult
}

/**
 * Google Sign-In helper using Jetpack Credential Manager and Firebase Auth.
 * Strictly separates silent GetGoogleIdOption auto sign-in from interactive
 * GetSignInWithGoogleOption prompts (one option per GetCredentialRequest).
 */
object GoogleAuthHelper {
    private const val TAG = "Auth"

    suspend fun attemptAutoSignIn(context: Context): AuthResult {
        val current = Firebase.auth.currentUser
        if (current != null) return AuthResult.Success(current)

        val activity = context.findActivity() ?: return AuthResult.NoCredential
        val serverClientId = context.getString(R.string.default_web_client_id)
        if (serverClientId.isBlank()) {
            return AuthResult.Error("Missing Google sign-in configuration.")
        }

        val credentialManager = CredentialManager.create(activity)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setServerClientId(serverClientId)
            .setFilterByAuthorizedAccounts(true)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return executeCredentialRequest(credentialManager, activity, request, silent = true)
    }

    suspend fun onGoogleSignInClicked(context: Context): AuthResult {
        val activity = context.findActivity()
            ?: return AuthResult.Error("Unable to open sign-in screen.")
        val serverClientId = context.getString(R.string.default_web_client_id)
        if (serverClientId.isBlank()) {
            return AuthResult.Error("Missing Google sign-in configuration.")
        }

        val credentialManager = CredentialManager.create(activity)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        return executeCredentialRequest(credentialManager, activity, request, silent = false)
    }

    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            try {
                Firebase.auth.signOut()
            } catch (e: Exception) {
                Log.w(TAG, "Firebase signOut warning", e)
            }
            try {
                CredentialManager.create(context.applicationContext)
                    .clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Credential Manager clearCredentialState warning", e)
            }
        }
    }

    private suspend fun executeCredentialRequest(
        credentialManager: CredentialManager,
        activity: Activity,
        request: GetCredentialRequest,
        silent: Boolean,
    ): AuthResult {
        return try {
            val response = credentialManager.getCredential(activity, request)
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleIdToken.idToken, null)
                val authResult = Firebase.auth.signInWithCredential(firebaseCred).await()
                val user = authResult.user
                    ?: return AuthResult.Error("Sign-in succeeded without a user profile.")
                AuthResult.Success(user)
            } else {
                AuthResult.Error("Unsupported sign-in credential type.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google sign-in cancelled by user", e)
            AuthResult.Cancelled
        } catch (e: NoCredentialException) {
            if (!silent) {
                Log.w(TAG, "No Google account available for sign-in", e)
            }
            AuthResult.NoCredential
        } catch (e: GoogleIdTokenParsingException) {
            Log.e(TAG, "Invalid Google ID token received", e)
            AuthResult.Error("Could not verify Google account token.")
        } catch (e: GetCredentialException) {
            Log.w(TAG, "Credential Manager sign-in failed", e)
            if (silent) {
                AuthResult.NoCredential
            } else {
                AuthResult.Error(e.errorMessage?.toString() ?: "Google sign-in failed.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase Google sign-in error", e)
            AuthResult.Error(e.localizedMessage ?: "Sign-in failed. Please try again.")
        }
    }
}
