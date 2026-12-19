package com.aikey.keyboard.auth

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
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

    private val appContext = context.applicationContext ?: context
    private var appCheckInstalled = false
    private var lastInitError: String? = null

    private fun ensureInitialized(): Boolean {
        return try {
            if (FirebaseApp.getApps(appContext).isNotEmpty()) {
                lastInitError = null
                return true
            }
            val options = FirebaseOptions.fromResource(appContext)
            if (options == null) {
                lastInitError = "Firebase resources missing from APK (rebuild with google-services plugin)."
                return false
            }
            FirebaseApp.initializeApp(appContext, options)
            lastInitError = null
            true
        } catch (e: Exception) {
            lastInitError = e.message ?: e::class.java.simpleName
            false
        }
    }

    override fun isFirebaseConfigured(): Boolean = ensureInitialized()

    override fun currentUserEmail(): String? {
        if (!ensureInitialized()) return null
        return try {
            val user = FirebaseAuth.getInstance().currentUser ?: return null
            user.email ?: if (user.isAnonymous) "Guest (${user.uid.take(6)})" else user.uid
        } catch (_: Exception) {
            null
        }
    }

    suspend fun signInWithEmail(email: String, password: String): Result<String> {
        if (!ensureInitialized()) {
            return Result.failure(IllegalStateException(lastInitError ?: "Firebase not configured"))
        }
        return try {
            val auth = FirebaseAuth.getInstance()
            val result = auth.signInWithEmailAndPassword(email.trim(), password).awaitTask()
            val label = result.user?.email ?: result.user?.uid ?: "Signed in"
            Result.success(label)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun registerWithEmail(email: String, password: String): Result<String> {
        if (!ensureInitialized()) {
            return Result.failure(IllegalStateException(lastInitError ?: "Firebase not configured"))
        }
        return try {
            val auth = FirebaseAuth.getInstance()
            val result = auth.createUserWithEmailAndPassword(email.trim(), password).awaitTask()
            val label = result.user?.email ?: result.user?.uid ?: "Signed in"
            Result.success(label)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signInAnonymously(): Result<String> {
        if (!ensureInitialized()) {
            return Result.failure(IllegalStateException(lastInitError ?: "Firebase not configured"))
        }
        return try {
            val auth = FirebaseAuth.getInstance()
            val result = auth.signInAnonymously().awaitTask()
            val uid = result.user?.uid?.take(6) ?: "guest"
            Result.success("Guest ($uid)")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun fetchTokens(): AuthTokensResult {
        if (!ensureInitialized()) {
            return AuthTokensResult.NotConfigured(
                lastInitError ?: "Firebase is not configured (missing google-services.json)."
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
        if (ensureInitialized()) {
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
