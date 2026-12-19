package com.aikey.keyboard.auth

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface AuthTokensResult {
    data class Ready(val idToken: String, val appCheckToken: String?) : AuthTokensResult
    data class NotConfigured(val reason: String) : AuthTokensResult
    data class NotAuthenticated(val reason: String) : AuthTokensResult
    data class Failed(val reason: String) : AuthTokensResult
}

interface AuthTokenProvider {
    fun isFirebaseConfigured(): Boolean
    fun currentUserEmail(): String?
    suspend fun fetchTokens(): AuthTokensResult
    fun signOut()
}

class AikeyAuthManager(private val context: Context) : AuthTokenProvider {

    private var appCheckInstalled = false

    override fun isFirebaseConfigured(): Boolean {
        return try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context) != null
            } else {
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    override fun currentUserEmail(): String? {
        if (!isFirebaseConfigured()) return null
        return try {
            FirebaseAuth.getInstance().currentUser?.email ?: FirebaseAuth.getInstance().currentUser?.uid
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun fetchTokens(): AuthTokensResult {
        if (!isFirebaseConfigured()) {
            return AuthTokensResult.NotConfigured(
                "Firebase is not configured (missing google-services.json)."
            )
        }

        val auth = FirebaseAuth.getInstance()
        val user = auth.currentUser
            ?: return AuthTokensResult.NotAuthenticated(
                "Sign in inside AIKEY Settings to use AI commands."
            )

        return try {
            if (!appCheckInstalled) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    PlayIntegrityAppCheckProviderFactory.getInstance()
                )
                appCheckInstalled = true
            }

            val idTokenResult = user.getIdToken(false).awaitTask()
            val idToken = idTokenResult.token
                ?: return AuthTokensResult.Failed("Unable to retrieve Firebase ID token.")

            val appCheckToken = try {
                FirebaseAppCheck.getInstance().getAppCheckToken(false).awaitTask().token
            } catch (_: Exception) {
                null
            }

            AuthTokensResult.Ready(idToken = idToken, appCheckToken = appCheckToken)
        } catch (e: Exception) {
            AuthTokensResult.Failed(e.message ?: "Authentication failed.")
        }
    }

    override fun signOut() {
        if (isFirebaseConfigured()) {
            FirebaseAuth.getInstance().signOut()
        }
    }
}

private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { exc ->
        if (cont.isActive) cont.resumeWithException(exc)
    }
    addOnCanceledListener {
        cont.cancel()
    }
}
