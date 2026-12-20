package com.aikey.keyboard.typing

import com.aikey.keyboard.ui.keyboard.ShiftState

/** Carries dictionary text and an edit, never a copy of the editor's contents. */
data class WordSuggestion(val word: String, val replaceLength: Int, val spaceBefore: Boolean = false) {
    fun label(shift: ShiftState): String = when (shift) {
        ShiftState.CAPS_LOCK -> word.uppercase()
        ShiftState.ON -> word.replaceFirstChar { it.uppercaseChar() }
        ShiftState.OFF -> word
    }
}

internal object WordPredictor {
    private val sentenceStart = listOf("I", "The", "We")
    private val fallback = listOf("the", "to", "and", "is", "for")
    private const val sentenceEnds = ".!?\n\r"
    private const val opening = "([{“\""

    fun suggest(before: CharSequence, acceptedWord: Boolean = false): List<WordSuggestion> {
        val text = before.takeLast(96).toString().replace('’', '\'')
        val last = text.lastOrNull()
        val start = text.indexOfLast { !it.isLetter() && it != '\'' } + 1
        val prefix = text.substring(start)
        if (prefix.length > 32) return emptyList()
        if (start > 0 && text[start - 1] in "/@#_0123456789") return emptyList()

        val previous = text.substring(0, start).trimEnd(' ', '\t', '"', '“', '(', '[')
        val beginning = previous.isEmpty() || previous.last() in sentenceEnds
        val context = previous.lowercase().substringAfterLast('\n').trimEnd(',', ':', ';')
        val prior = context.substringAfterLast(' ')
        val earlier = context.substringBeforeLast(' ', "").trimEnd()
        val pair = earlier.substringAfterLast(' ') + " " + prior
        val triple = earlier.substringBeforeLast(' ', "").trimEnd().substringAfterLast(' ') + " " + pair
        val following = EnglishWords.next[triple] ?: EnglishWords.next[pair] ?: EnglishWords.next[prior]
        val lower = prefix.lowercase()
        val exactNext = EnglishWords.next["$pair $lower"] ?: EnglishWords.next["$prior $lower"] ?: EnglishWords.next[lower]
        val candidates = ArrayList<WordSuggestion>(3)

        if (prefix.isNotEmpty() && !acceptedWord) {
            val words = EnglishWords.byInitial[lower.first()].orEmpty()
            val allCaps = prefix.length > 1 && prefix.all { it.isUpperCase() || it == '\'' }
            val title = beginning || prefix.first().isUpperCase()
            fun offer(word: String) {
                if (candidates.size >= 3) return
                val label = when {
                    allCaps -> word.uppercase()
                    title -> word.replaceFirstChar { it.uppercaseChar() }
                    else -> word
                }
                if (candidates.none { it.word == label }) candidates.add(WordSuggestion(label, prefix.length))
            }
            fun complete(word: String) {
                if (word.length > prefix.length && word.startsWith(lower, ignoreCase = true)) offer(word)
            }
            EnglishSpelling.correction(prefix)?.let { offer(it) }
            // "I am go" should still offer "going", even though "go" is a word.
            following?.forEach { complete(it) }
            if (exactNext == null || candidates.isNotEmpty() || (prefix.length <= 2 && beginning && lower != "i")) {
                for (word in words) {
                    if (candidates.size == 3) break
                    complete(word)
                }
                if (candidates.isNotEmpty()) return candidates
                if (words.none { it.equals(prefix, ignoreCase = true) }) {
                    EnglishSpelling.alternatives(lower).forEach { offer(it) }
                    return candidates
                }
            }
        }

        val next = when {
            prefix.isNotEmpty() -> exactNext ?: fallback
            beginning -> sentenceStart
            else -> following ?: fallback
        }
        val separator = last != null && !last.isWhitespace() && last !in opening
        for (word in if (next.size >= 3) next else next + fallback) {
            if (candidates.size == 3) break
            if (word != lower && candidates.none { it.word == word }) candidates.add(WordSuggestion(word, 0, separator))
        }
        return candidates
    }
}
