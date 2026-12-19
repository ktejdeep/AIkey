package com.aikey.keyboard.command

enum class CommandType(
    val primarySlash: String,
    val aliases: List<String>,
    val description: String
) {
    CALC("/calc", emptyList(), "Local calculator"),
    AI("/ai", emptyList(), "Generate text with AI"),
    COMMENT("/comment", listOf("/ask"), "Ask a question");

    val allTriggers: List<String> = listOf(primarySlash) + aliases
}

data class CommandSuggestion(
    val trigger: String,
    val commandType: CommandType,
    val description: String
)

sealed interface CommandParseResult {
    data object None : CommandParseResult

    data class Autocomplete(
        val prefix: String,
        val replaceLength: Int,
        val suggestions: List<CommandSuggestion>
    ) : CommandParseResult

    data class ActiveCommand(
        val type: CommandType,
        val triggerUsed: String,
        val argument: String,
        val replaceLength: Int,
        val rawText: String
    ) : CommandParseResult
}

/**
 * Parses only the bounded text segment immediately before the cursor.
 * Never requests or scans full editor history.
 */
object CommandParser {

    const val MAX_LOOKBACK_CHARS = 512

    private val allSuggestions: List<CommandSuggestion> = listOf(
        CommandSuggestion("/calc", CommandType.CALC, CommandType.CALC.description),
        CommandSuggestion("/ai", CommandType.AI, CommandType.AI.description),
        CommandSuggestion("/comment", CommandType.COMMENT, CommandType.COMMENT.description),
        CommandSuggestion("/ask", CommandType.COMMENT, "Alias for /comment")
    )

    fun parse(textBeforeCursor: CharSequence?): CommandParseResult {
        if (textBeforeCursor.isNullOrEmpty()) return CommandParseResult.None

        val window = if (textBeforeCursor.length > MAX_LOOKBACK_CHARS) {
            textBeforeCursor.subSequence(
                textBeforeCursor.length - MAX_LOOKBACK_CHARS,
                textBeforeCursor.length
            )
        } else {
            textBeforeCursor
        }

        val lineStart = findLastNewline(window) + 1
        val slashIndex = findLastCommandSlash(window, lineStart)
        if (slashIndex < 0) return CommandParseResult.None

        val segment = window.subSequence(slashIndex, window.length).toString()
        val firstSpaceIdx = segment.indexOfFirst { it == ' ' || it == '\t' }

        if (firstSpaceIdx < 0) {
            // Still typing the command name itself (e.g., "/", "/c", "/ca", "/calc")
            val matches = allSuggestions.filter {
                it.trigger.startsWith(segment, ignoreCase = true)
            }
            return if (matches.isEmpty()) {
                CommandParseResult.None
            } else {
                CommandParseResult.Autocomplete(
                    prefix = segment,
                    replaceLength = segment.length,
                    suggestions = matches
                )
            }
        }

        val trigger = segment.substring(0, firstSpaceIdx).lowercase()
        val matchedType = CommandType.entries.firstOrNull { type ->
            type.allTriggers.any { it == trigger }
        } ?: return CommandParseResult.None

        val argument = segment.substring(firstSpaceIdx + 1)
        return CommandParseResult.ActiveCommand(
            type = matchedType,
            triggerUsed = trigger,
            argument = argument,
            replaceLength = segment.length,
            rawText = segment
        )
    }

    private fun findLastNewline(text: CharSequence): Int {
        for (i in text.length - 1 downTo 0) {
            val ch = text[i]
            if (ch == '\n' || ch == '\r') return i
        }
        return -1
    }

    private fun findLastCommandSlash(text: CharSequence, minIndex: Int): Int {
        for (i in text.length - 1 downTo minIndex) {
            if (text[i] == '/') {
                val precededByBoundary = (i == 0) || text[i - 1].isWhitespace()
                if (precededByBoundary) return i
            }
        }
        return -1
    }
}
