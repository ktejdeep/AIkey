package com.aikey.keyboard.ai

import com.aikey.keyboard.auth.AuthTokenProvider
import com.aikey.keyboard.auth.AuthTokensResult
import com.aikey.keyboard.network.AikeyApiClient
import com.aikey.keyboard.network.ApiCallResult

class RemoteAiRequestExecutor(
    private val authTokenProvider: AuthTokenProvider,
    private val apiClient: AikeyApiClient,
    private val backendUrlProvider: () -> String
) : AiRequestExecutor {

    override suspend fun execute(request: AiCommandRequest): AiCommandResponse {
        val backendUrl = backendUrlProvider().trim()
        if (backendUrl.isEmpty()) {
            return AiCommandResponse.NotConfigured(
                "Backend URL is not set. Configure it in AIKEY Settings."
            )
        }

        val readyTokens = when (val authResult = authTokenProvider.fetchTokens()) {
            is AuthTokensResult.Ready -> authResult
            else -> null
        }

        val idToken = readyTokens?.idToken
        val appCheckToken = readyTokens?.appCheckToken

        val apiResult = when (request) {
            is AiCommandRequest.Generate -> apiClient.generate(
                baseUrl = backendUrl,
                idToken = idToken,
                appCheckToken = appCheckToken,
                prompt = request.prompt
            )
            is AiCommandRequest.Answer -> apiClient.answer(
                baseUrl = backendUrl,
                idToken = idToken,
                appCheckToken = appCheckToken,
                question = request.question
            )
            is AiCommandRequest.Rewrite -> apiClient.rewrite(
                baseUrl = backendUrl,
                idToken = idToken,
                appCheckToken = appCheckToken,
                selectedText = request.selectedText,
                precedingContext = request.precedingContext,
                followingContext = request.followingContext,
                instruction = request.instruction
            )
        }

        return when (apiResult) {
            is ApiCallResult.Success -> AiCommandResponse.Success(
                text = apiResult.text,
                isVerifiedCurrent = apiResult.usedLiveSearch
            )
            is ApiCallResult.Error -> when (apiResult.code) {
                "BACKEND_NOT_CONFIGURED",
                "FIREBASE_NOT_CONFIGURED",
                "PROVIDER_NOT_CONFIGURED" -> AiCommandResponse.NotConfigured(apiResult.message)
                else -> AiCommandResponse.Error(apiResult.message)
            }
        }
    }
}
