package com.aikey.keyboard.ai

sealed interface AiCommandRequest {
    data class Generate(val prompt: String) : AiCommandRequest
    data class Answer(val question: String) : AiCommandRequest
    data class Rewrite(
        val selectedText: String,
        val precedingContext: String,
        val followingContext: String,
        val instruction: String
    ) : AiCommandRequest
}

sealed interface AiCommandResponse {
    data class Success(val text: String, val isVerifiedCurrent: Boolean = false) : AiCommandResponse
    data class NotConfigured(val reason: String) : AiCommandResponse
    data class Error(val message: String) : AiCommandResponse
}

interface AiRequestExecutor {
    suspend fun execute(request: AiCommandRequest): AiCommandResponse
}

/**
 * Phase 3 stub executor: explicitly reports that remote AI is not yet configured.
 * Never fabricates or substitutes fake AI responses.
 */
class UnconfiguredAiRequestExecutor : AiRequestExecutor {
    override suspend fun execute(request: AiCommandRequest): AiCommandResponse {
        return AiCommandResponse.NotConfigured(
            "AI backend is not configured yet (Phase 4). Request was not sent."
        )
    }
}
