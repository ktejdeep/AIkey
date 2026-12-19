package com.aikey.keyboard.ai

import com.aikey.keyboard.auth.AuthTokenProvider
import com.aikey.keyboard.auth.AuthTokensResult
import com.aikey.keyboard.network.AikeyApiClient
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteAiRequestExecutorTest {

    private class FakeAuthProvider(
        private val result: AuthTokensResult
    ) : AuthTokenProvider {
        override fun isFirebaseConfigured(): Boolean = result !is AuthTokensResult.NotConfigured
        override fun currentUserEmail(): String? = null
        override suspend fun fetchTokens(): AuthTokensResult = result
        override fun signOut() {}
    }

    @Test
    fun `returns NotConfigured when backend URL is empty`() = runBlocking {
        val executor = RemoteAiRequestExecutor(
            authTokenProvider = FakeAuthProvider(AuthTokensResult.Ready("id", "app")),
            apiClient = AikeyApiClient(),
            backendUrlProvider = { "" }
        )

        val response = executor.execute(AiCommandRequest.Generate("Hello"))
        assertTrue(response is AiCommandResponse.NotConfigured)
    }

    @Test
    fun `rejects non-HTTPS backend URLs`() = runBlocking {
        val executor = RemoteAiRequestExecutor(
            authTokenProvider = FakeAuthProvider(AuthTokensResult.Ready("id", "app")),
            apiClient = AikeyApiClient(),
            backendUrlProvider = { "http://insecure.example.com" }
        )

        val response = executor.execute(AiCommandRequest.Answer("What is 2+2?"))
        assertTrue(response is AiCommandResponse.Error)
        assertEquals("Backend URL must use HTTPS.", (response as AiCommandResponse.Error).message)
    }

    @Test
    fun `still enforces HTTPS backend URL when Firebase is missing or unauthenticated`() = runBlocking {
        val unconfigured = RemoteAiRequestExecutor(
            authTokenProvider = FakeAuthProvider(AuthTokensResult.NotConfigured("Missing google-services.json")),
            apiClient = AikeyApiClient(),
            backendUrlProvider = { "http://insecure.example.com" }
        )
        val unconfiguredResp = unconfigured.execute(AiCommandRequest.Generate("Hi"))
        assertTrue(unconfiguredResp is AiCommandResponse.Error)
        assertEquals("Backend URL must use HTTPS.", (unconfiguredResp as AiCommandResponse.Error).message)

        val signedOut = RemoteAiRequestExecutor(
            authTokenProvider = FakeAuthProvider(AuthTokensResult.NotAuthenticated("Sign in required")),
            apiClient = AikeyApiClient(),
            backendUrlProvider = { "http://insecure.example.com" }
        )
        val signedOutResp = signedOut.execute(AiCommandRequest.Generate("Hi"))
        assertTrue(signedOutResp is AiCommandResponse.Error)
        assertEquals("Backend URL must use HTTPS.", (signedOutResp as AiCommandResponse.Error).message)
    }
}
