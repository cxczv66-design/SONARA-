package com.example.auth

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.model.UserProfile
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

sealed interface GoogleSignInResult {
    data class Success(val profile: UserProfile) : GoogleSignInResult
    data object Cancelled : GoogleSignInResult
    data class Unavailable(val message: String) : GoogleSignInResult
    data class Error(val message: String) : GoogleSignInResult
}

object SonaraAuthManager {

    suspend fun signInWithGoogle(activityContext: Context): GoogleSignInResult {
        val webClientId = activityContext.getString(R.string.google_web_client_id).trim()
        if (webClientId.isEmpty()) {
            return GoogleSignInResult.Unavailable(
                activityContext.getString(R.string.google_signin_config_missing)
            )
        }

        val credentialManager = CredentialManager.create(activityContext)
        val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInWithGoogleOption)
            .build()

        return try {
            val result = credentialManager.getCredential(
                context = activityContext,
                request = request
            )
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleId = GoogleIdTokenCredential.createFrom(credential.data)
                val profile = UserProfile(
                    displayName = googleId.displayName?.takeIf { it.isNotBlank() }
                        ?: googleId.id.substringBefore("@"),
                    email = googleId.id,
                    avatarUrl = googleId.profilePictureUri?.toString(),
                    isGuest = false,
                    isSignedInWithGoogle = true
                )
                GoogleSignInResult.Success(profile)
            } else {
                GoogleSignInResult.Error(
                    activityContext.getString(R.string.google_signin_unexpected_credential)
                )
            }
        } catch (_: GetCredentialCancellationException) {
            GoogleSignInResult.Cancelled
        } catch (_: NoCredentialException) {
            GoogleSignInResult.Unavailable(
                activityContext.getString(R.string.google_signin_no_account)
            )
        } catch (e: GoogleIdTokenParsingException) {
            Log.e("SonaraAuthManager", "Invalid Google ID token", e)
            GoogleSignInResult.Error(
                e.localizedMessage ?: activityContext.getString(R.string.google_signin_failed)
            )
        } catch (e: Exception) {
            Log.e("SonaraAuthManager", "Credential Manager error", e)
            GoogleSignInResult.Error(
                e.localizedMessage ?: activityContext.getString(R.string.google_signin_failed)
            )
        }
    }

    suspend fun signOut(context: Context) {
        runCatching {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        }.onFailure { err ->
            Log.w("SonaraAuthManager", "clearCredentialState skipped: ${err.message}")
        }
    }
}
