package com.example.food_donation_app

import android.content.Context
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.credentials.CustomCredential
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class GoogleSignInHelper(private val context: Context) {

    private val credentialManager = CredentialManager.create(context)

    // Your Web Client ID from Firebase Console (confirmed from your screenshot)
    private val webClientId = "298389319645-02b31cge6d16bi6rkpn8lbfbodgem04s.apps.googleusercontent.com"

    suspend fun signIn(): Result<String> = withContext(Dispatchers.Main) {
        try {
            Log.d("GoogleSignInHelper", "=== Starting Google Sign-In Process ===")
            Log.d("GoogleSignInHelper", "Web Client ID: $webClientId")
            Log.d("GoogleSignInHelper", "Package Name: ${context.packageName}")

            // Check if Google Play Services is available
            if (!isGooglePlayServicesAvailable()) {
                Log.e("GoogleSignInHelper", "Google Play Services not available")
                return@withContext Result.failure(Exception("Google Play Services is not available on this device"))
            }

            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false) // Allow any Google account
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(false) // Force account picker
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            Log.d("GoogleSignInHelper", "Making credential request...")

            val result = credentialManager.getCredential(
                request = request,
                context = context,
            )

            val credential = result.credential
            Log.d("GoogleSignInHelper", "Credential received: ${credential::class.java.simpleName}")

            // Handle both direct GoogleIdTokenCredential and CustomCredential
            when (credential) {
                is GoogleIdTokenCredential -> {
                    Log.d("GoogleSignInHelper", "✅ SUCCESS - Direct GoogleIdTokenCredential")
                    Log.d("GoogleSignInHelper", "User: ${credential.displayName} (${credential.id})")
                    Result.success(credential.idToken)
                }
                is CustomCredential -> {
                    // Check if it's a Google ID Token wrapped in CustomCredential
                    if (credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                        try {
                            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                            Log.d("GoogleSignInHelper", "✅ SUCCESS - CustomCredential with Google ID token")
                            Log.d("GoogleSignInHelper", "User: ${googleIdTokenCredential.displayName} (${googleIdTokenCredential.id})")
                            Result.success(googleIdTokenCredential.idToken)
                        } catch (e: Exception) {
                            Log.e("GoogleSignInHelper", "❌ Failed to extract Google ID token from CustomCredential", e)
                            Result.failure(Exception("Failed to extract Google ID token: ${e.message}"))
                        }
                    } else {
                        Log.e("GoogleSignInHelper", "❌ Unknown CustomCredential type: ${credential.type}")
                        Result.failure(Exception("Unknown credential type: ${credential.type}"))
                    }
                }
                else -> {
                    Log.e("GoogleSignInHelper", "❌ Invalid credential type: ${credential::class.java}")
                    Result.failure(Exception("Invalid credential type: ${credential::class.java.simpleName}"))
                }
            }
        } catch (e: NoCredentialException) {
            Log.e("GoogleSignInHelper", "❌ NoCredentialException: ${e.message}", e)
            Result.failure(Exception("No Google account found on this device. Please add a Google account in Settings → Accounts → Add Account → Google"))
        } catch (e: GetCredentialException) {
            Log.e("GoogleSignInHelper", "❌ GetCredentialException: ${e.message}", e)
            Log.e("GoogleSignInHelper", "Exception type: ${e.type}")
            Log.e("GoogleSignInHelper", "Exception stacktrace:", e)

            // Handle specific error types by checking the exception type string
            val errorMessage = when (e.type) {
                "android.credentials.GetCredentialException.TYPE_USER_CANCELED" -> {
                    "Google Sign-In was canceled"
                }
                "android.credentials.GetCredentialException.TYPE_NO_CREDENTIAL" -> {
                    "No Google credentials available. Please ensure you have a Google account signed in on this device."
                }
                "android.credentials.GetCredentialException.TYPE_INTERRUPTED" -> {
                    "Google Sign-In was interrupted. Please try again."
                }
                "android.credentials.GetCredentialException.TYPE_UNKNOWN" -> {
                    "Unknown error occurred during Google Sign-In. Please try again."
                }
                else -> {
                    when {
                        e.message?.contains("canceled", ignoreCase = true) == true -> {
                            "Google Sign-In was canceled"
                        }
                        e.message?.contains("no credential", ignoreCase = true) == true -> {
                            "No Google credentials available. Please ensure you have a Google account signed in on this device."
                        }
                        e.message?.contains("interrupted", ignoreCase = true) == true -> {
                            "Google Sign-In was interrupted. Please try again."
                        }
                        else -> {
                            "Google Sign-In failed: ${e.message}"
                        }
                    }
                }
            }

            Result.failure(Exception(errorMessage))
        } catch (e: Exception) {
            Log.e("GoogleSignInHelper", "❌ Unexpected error: ${e.message}", e)
            Log.e("GoogleSignInHelper", "Exception type: ${e::class.java.simpleName}")
            Result.failure(Exception("Google Sign-In failed: ${e.message}"))
        }
    }

    /**
     * Check if Google Play Services is available and up to date
     */
    private fun isGooglePlayServicesAvailable(): Boolean {
        return try {
            val gms = com.google.android.gms.common.GoogleApiAvailability.getInstance()
            val result = gms.isGooglePlayServicesAvailable(context)
            val isAvailable = result == com.google.android.gms.common.ConnectionResult.SUCCESS
            Log.d("GoogleSignInHelper", "Google Play Services available: $isAvailable (code: $result)")
            isAvailable
        } catch (e: Exception) {
            Log.e("GoogleSignInHelper", "Error checking Google Play Services", e)
            false
        }
    }

    /**
     * Check if there are Google accounts on the device
     */
    fun checkGoogleAccounts(): Boolean {
        return try {
            val accountManager = android.accounts.AccountManager.get(context)
            val accounts = accountManager.getAccountsByType("com.google")
            val hasAccounts = accounts.isNotEmpty()
            Log.d("GoogleSignInHelper", "Google accounts found: ${accounts.size}")
            accounts.forEach { account ->
                Log.d("GoogleSignInHelper", "Account: ${account.name}")
            }
            hasAccounts
        } catch (e: Exception) {
            Log.e("GoogleSignInHelper", "Error checking Google accounts", e)
            false
        }
    }
}

// Usage in Composable
@Composable
fun GoogleSignInButton(
    onSignInClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false
) {
    Button(
        onClick = onSignInClick,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.White,
            contentColor = Color.Black
        ),
        border = BorderStroke(1.dp, Color.Gray),
        enabled = !isLoading
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Google icon would go here
            Text(
                text = if (isLoading) "Signing in..." else "Sign in with Google"
            )
        }
    }
}