package com.example.firebase

import android.content.Context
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
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val TAG = "Auth"

sealed interface GoogleSignInOutcome {
    data class Success(val user: FirebaseUser) : GoogleSignInOutcome
    data object Cancelled : GoogleSignInOutcome
    data object NoSavedCredential : GoogleSignInOutcome
    data class Failure(val message: String) : GoogleSignInOutcome
}

object GoogleAuthHelper {

    private fun resolveWebClientId(context: Context): String? {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        if (resId == 0) return null
        return runCatching { context.getString(resId) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    /**
     * Silent startup auto sign-in for returning creators with previously authorized Google accounts.
     * Uses a single GetGoogleIdOption per GetCredentialRequest for API 36 compatibility.
     */
    suspend fun attemptAutoSignIn(activityContext: Context): GoogleSignInOutcome {
        val existing = Firebase.auth.currentUser
        if (existing != null) {
            return GoogleSignInOutcome.Success(existing)
        }

        val webClientId = resolveWebClientId(activityContext)
            ?: return GoogleSignInOutcome.NoSavedCredential

        val credentialManager = CredentialManager.create(activityContext)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setServerClientId(webClientId)
            .setFilterByAuthorizedAccounts(true)
            .setAutoSelectEnabled(true)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val response = credentialManager.getCredential(
                request = request,
                context = activityContext
            )
            exchangeGoogleCredential(response.credential)
        } catch (e: CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
            GoogleSignInOutcome.NoSavedCredential
        } catch (_: GetCredentialCancellationException) {
            GoogleSignInOutcome.Cancelled
        } catch (e: GetCredentialException) {
            Log.d(TAG, "Silent auto sign-in unavailable: ${e.message}")
            GoogleSignInOutcome.NoSavedCredential
        } catch (e: Exception) {
            Log.w(TAG, "Silent auto sign-in skipped", e)
            GoogleSignInOutcome.NoSavedCredential
        }
    }

    /**
     * Interactive Google Sign-In flow invoked directly from the Sign in with Google button.
     * Uses a single GetSignInWithGoogleOption per GetCredentialRequest.
     */
    suspend fun signInWithGoogle(activityContext: Context): GoogleSignInOutcome {
        val webClientId = resolveWebClientId(activityContext)
            ?: return GoogleSignInOutcome.Failure(
                "Google Sign-In configuration missing (default_web_client_id not generated from google-services.json)."
            )

        val credentialManager = CredentialManager.create(activityContext)
        val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        return try {
            val response = credentialManager.getCredential(
                request = request,
                context = activityContext
            )
            exchangeGoogleCredential(response.credential)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In cancelled by user", e)
            GoogleSignInOutcome.Cancelled
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google account available on device", e)
            GoogleSignInOutcome.Failure("No Google account found on this device. Add a Google account in Android Settings to sign in.")
        } catch (e: GetCredentialException) {
            Log.e(TAG, "Credential Manager sign-in failed", e)
            GoogleSignInOutcome.Failure(e.localizedMessage ?: "Google Sign-In could not be completed.")
        } catch (e: Exception) {
            Log.e(TAG, "Firebase Google Sign-In failed", e)
            GoogleSignInOutcome.Failure(e.localizedMessage ?: "Firebase authentication failed.")
        }
    }

    private suspend fun exchangeGoogleCredential(credential: androidx.credentials.Credential): GoogleSignInOutcome {
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
            val authResult = Firebase.auth.signInWithCredential(firebaseCredential).await()
            val user = authResult.user
                ?: return GoogleSignInOutcome.Failure("Signed in, but Firebase user session was empty.")
            return GoogleSignInOutcome.Success(user)
        }
        return GoogleSignInOutcome.Failure("Unexpected credential type returned by Google Sign-In.")
    }

    /**
     * Safely tears down active listeners via [onBeforeSignOut] BEFORE revoking Firebase auth,
     * wrapped in NonCancellable so coroutine cancellation cannot interrupt teardown.
     */
    suspend fun signOutFromFirebase(
        context: Context,
        onBeforeSignOut: suspend () -> Unit = {}
    ) = withContext(NonCancellable) {
        runCatching { onBeforeSignOut() }
            .onFailure { Log.w(TAG, "Listener cleanup before sign-out reported warning", it) }

        runCatching {
            val credentialManager = CredentialManager.create(context.applicationContext)
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        }.onFailure {
            Log.w(TAG, "Failed to clear Credential Manager state on sign-out", it)
        }

        Firebase.auth.signOut()
    }
}
