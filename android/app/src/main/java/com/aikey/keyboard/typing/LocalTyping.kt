package com.aikey.keyboard.typing

import android.view.inputmethod.InputConnection
import com.aikey.keyboard.command.CommandParseResult
import com.aikey.keyboard.command.CommandParser
import com.aikey.keyboard.ime.EditorConfiguration
import com.aikey.keyboard.ui.keyboard.ShiftState

/** One transient correction per editor. No history or learned dictionary. */
internal class LocalTyping {
    private data class Correction(val original: String, val inserted: String)
    private var undo: Correction? = null
    private var keepOriginal: String? = null
    private var accepted: String? = null
    private var acceptedEnd = -1
    private var lastCompositeEmoji: String? = null

    fun reset() {
        undo = null
        keepOriginal = null
        accepted = null
        acceptedEnd = -1
        lastCompositeEmoji = null
    }

    fun selectionChanged(start: Int, end: Int) {
        if (start != end || (acceptedEnd >= 0 && end != acceptedEnd)) reset()
    }

    // Called only after the toolbar has ruled out commands and selections.
    fun suggestions(config: EditorConfiguration, before: CharSequence?): List<WordSuggestion> {
        if (!config.allowWordSuggestions || config.isSensitiveField || before == null) return emptyList()
        return WordPredictor.suggest(before, accepted?.let { before.endsWith(it) } == true)
    }

    fun accept(
        ic: InputConnection,
        config: EditorConfiguration,
        cursor: Int,
        choice: WordSuggestion,
        shift: ShiftState
    ): Boolean {
        if (!config.allowWordSuggestions || config.isSensitiveField) return false
        val before = ic.getTextBeforeCursor(CommandParser.MAX_LOOKBACK_CHARS, 0) ?: return false
        if (CommandParser.parse(before) !is CommandParseResult.None ||
            choice !in suggestions(config, before) || !ic.getSelectedText(0).isNullOrEmpty()
        ) return false
        val after = ic.getTextAfterCursor(1, 0)?.firstOrNull()
        if (after != null && (after.isLetterOrDigit() || after in "'’_")) return false

        val word = choice.label(shift)
        val insertion = if (choice.spaceBefore) " $word" else word
        val count = choice.replaceLength
        val knownCursor = cursor == before.length && before.length < CommandParser.MAX_LOOKBACK_CHARS
        ic.beginBatchEdit()
        try {
            ic.finishComposingText()
            val committed = when {
                count == 0 -> ic.commitText(insertion, 1)
                // Use a composing region only with a verified absolute cursor.
                knownCursor && ic.setComposingRegion(cursor - count, cursor) -> {
                    ic.commitText(insertion, 1).also { if (!it) ic.finishComposingText() }
                }
                else -> {
                    // Older editors and long documents may only support relative edits.
                    val prefix = before.takeLast(count).toString()
                    when {
                        insertion.startsWith(prefix) -> ic.commitText(insertion.drop(count), 1)
                        !ic.deleteSurroundingText(count, 0) -> false
                        ic.commitText(insertion, 1) -> true
                        else -> {
                            ic.commitText(prefix, 1)
                            false
                        }
                    }
                }
            }
            if (committed) {
                reset()
                accepted = word
                acceptedEnd = if (knownCursor) cursor - count + insertion.length else -1
            }
            return committed
        } finally {
            ic.endBatchEdit()
        }
    }

    // Defer a separator until the next letter. Punctuation stays attached,
    // explicit spaces are left alone, and ignored suggestions never edit text.
    fun type(
        ic: InputConnection,
        config: EditorConfiguration,
        text: String,
        autocorrect: Boolean = true,
        cursor: Int = -1,
        beforeSpace: CharSequence? = null
    ) {
        val last = accepted
        val rejected = keepOriginal
        reset()
        if (autocorrect && config.allowWordSuggestions && !config.isSensitiveField && last == null &&
            text.length == 1 && text[0] in " .,!?;:\n"
        ) {
            val before = beforeSpace ?: ic.getTextBeforeCursor(CommandParser.MAX_LOOKBACK_CHARS, 0)
            if (before != null && correct(ic, before, text, cursor, rejected)) return
        }
        val separate = last != null && config.allowWordSuggestions && !config.isSensitiveField &&
            text.firstOrNull()?.isLetterOrDigit() == true &&
            ic.getTextBeforeCursor(last.length, 0)?.toString() == last && ic.getSelectedText(0).isNullOrEmpty()
        ic.commitText(if (separate) " $text" else text, 1)
    }

    private fun correct(
        ic: InputConnection, before: CharSequence, boundary: String, cursor: Int, rejected: String?
    ): Boolean {
        // Require a standalone token. URLs, usernames, identifiers and command
        // arguments must never be rewritten by the ordinary typing path.
        val start = before.indexOfLast { it.isWhitespace() } + 1
        if (before.length - start !in 2..22 || CommandParser.parse(before) !is CommandParseResult.None) return false
        val original = before.subSequence(start, before.length).toString()
        if (original == rejected) return false
        val replacement = EnglishSpelling.correction(original) ?: return false
        if (!ic.getSelectedText(0).isNullOrEmpty()) return false
        val after = ic.getTextAfterCursor(1, 0) ?: return false
        if (after.isNotEmpty() && !after[0].isWhitespace() && after[0] !in ".,!?;:)\"]") return false
        val inserted = replacement + boundary
        if (!replaceSuffix(ic, original, inserted)) return false
        undo = Correction(original, inserted)
        val end = if (before.length < CommandParser.MAX_LOOKBACK_CHARS) before.length else cursor
        acceptedEnd = if (end >= original.length) end - original.length + inserted.length else -1
        return true
    }

    private fun replaceSuffix(ic: InputConnection, previous: String, replacement: String): Boolean {
        ic.beginBatchEdit()
        try {
            ic.finishComposingText()
            if (!ic.deleteSurroundingText(previous.length, 0)) return false
            if (ic.commitText(replacement, 1)) return true
            ic.commitText(previous, 1)
            return false
        } finally {
            ic.endBatchEdit()
        }
    }

    fun insertEmoji(ic: InputConnection, emoji: String) {
        reset()
        ic.finishComposingText()
        if (ic.commitText(emoji, 1) && emoji.endsWith('\uFE0F')) lastCompositeEmoji = emoji
    }

    // A single code-point deletion would leave the base glyph behind for e.g. ❤️.
    fun deletePrevious(ic: InputConnection, config: EditorConfiguration): Boolean {
        val correction = undo
        val end = acceptedEnd
        val emoji = lastCompositeEmoji
        reset()
        if (correction != null && config.allowWordSuggestions && !config.isSensitiveField &&
            ic.getTextBeforeCursor(correction.inserted.length, 0)?.toString() == correction.inserted &&
            ic.getSelectedText(0).isNullOrEmpty()
        ) {
            if (replaceSuffix(ic, correction.inserted, correction.original)) {
                keepOriginal = correction.original
                acceptedEnd = if (end >= 0) end - correction.inserted.length + correction.original.length else -1
            }
            // A failed replacement must not fall through to a second deletion.
            return true
        }
        if (emoji != null && !config.isSensitiveField &&
            ic.getTextBeforeCursor(emoji.length, 0)?.toString() == emoji
        ) return ic.deleteSurroundingText(emoji.length, 0)
        return ic.deleteSurroundingTextInCodePoints(1, 0) || ic.deleteSurroundingText(1, 0)
    }
}
