package com.aikey.keyboard.typing

/** Only high-confidence fixes are automatic. Other close matches stay in the strip. */
internal object EnglishSpelling {
    private val common = mapOf(
        "teh" to "the", "hte" to "the", "thw" to "the", "tge" to "the", "thr" to "the",
        "adn" to "and", "nad" to "and", "anf" to "and", "taht" to "that", "thta" to "that",
        "thsi" to "this", "tihs" to "this", "wiht" to "with", "wih" to "with", "whith" to "with",
        "yuo" to "you", "oyu" to "you", "yoi" to "you", "yuor" to "your", "yoru" to "your",
        "wht" to "what", "waht" to "what", "whta" to "what", "wher" to "where", "whre" to "where",
        "hwo" to "how", "aer" to "are", "hav" to "have", "hve" to "have", "hvae" to "have",
        "haev" to "have", "jsut" to "just", "juts" to "just", "fom" to "from", "frm" to "from",
        "ofr" to "for", "becuase" to "because",
        "becouse" to "because", "becasue" to "because", "becaus" to "because", "beacuse" to "because",
        "helllo" to "hello", "helo" to "hello", "hllo" to "hello", "hellp" to "hello",
        "hlelo" to "hello", "wrold" to "world", "worls" to "world",
        "goign" to "going", "giong" to "going", "goimg" to "going", "goinng" to "going",
        "goood" to "good", "godo" to "good", "mornign" to "morning", "todya" to "today",
        "tommorow" to "tomorrow", "tommorrow" to "tomorrow", "tomorow" to "tomorrow",
        "tommrow" to "tomorrow", "tommoro" to "tomorrow",
        "plese" to "please", "pleasw" to "please", "pleese" to "please",
        "thankyou" to "thank you", "thnks" to "thanks", "thaks" to "thanks", "thansk" to "thanks",
        "freind" to "friend", "frend" to "friend", "frnds" to "friends", "mesage" to "message",
        "sory" to "sorry", "realy" to "really", "realyy" to "really", "agian" to "again",
        "alot" to "a lot", "definately" to "definitely", "definatly" to "definitely",
        "seperate" to "separate", "recieve" to "receive", "untill" to "until", "writting" to "writing",
        "comming" to "coming", "allways" to "always", "neccessary" to "necessary",
        "langauge" to "language", "adress" to "address", "wierd" to "weird", "acheive" to "achieve",
        "im" to "I'm", "ive" to "I've", "dont" to "don't",
        "doesnt" to "doesn't", "didnt" to "didn't", "cant" to "can't", "couldnt" to "couldn't",
        "shouldnt" to "shouldn't", "wouldnt" to "wouldn't", "isnt" to "isn't", "arent" to "aren't",
        "hasnt" to "hasn't", "havent" to "haven't", "wasnt" to "wasn't", "werent" to "weren't",
        "wont" to "won't", "youre" to "you're", "theyre" to "they're", "whats" to "what's"
    )

    // Build once from the bundled vocabulary. No per-keystroke edit-distance matrix.
    private val vocabulary = EnglishWords.byInitial.values.flatten()
    private val known = vocabulary.mapTo(HashSet()) { it.lowercase() }
    private val byLength = vocabulary.groupBy { it.length }

    fun correction(input: String): String? {
        if (input.length !in 2..22 || input.any { it !in 'a'..'z' && it !in 'A'..'Z' }) return null
        val lower = input.lowercase()
        if (lower in known || input.drop(1).any { it.isUpperCase() } && input.any { it.isLowerCase() }) return null
        val title = input.first().isUpperCase()
        val caps = title && input.last().isUpperCase()
        val replacement = common[lower] ?: run {
            // Be conservative with names, acronyms, short tokens and ambiguous swaps.
            if (title || lower.length < 5) return null
            byLength[lower.length]?.singleOrNull { it.first().isLowerCase() && transposed(lower, it) }
                ?: return null
        }
        return when {
            caps -> replacement.uppercase()
            title -> replacement.replaceFirstChar { it.uppercaseChar() }
            else -> replacement
        }
    }

    private fun transposed(a: String, b: String): Boolean {
        var i = 0
        while (i < a.length && a[i] == b[i]) i++
        return i + 1 < a.length && a[i] == b[i + 1] && a[i + 1] == b[i] &&
            a.regionMatches(i + 2, b, i + 2, a.length - i - 2)
    }

    // One substitution, insertion or omission. Ranked by vocabulary order.
    fun alternatives(lower: String): List<String> {
        if (lower.length !in 4..22 || lower in known || lower.any { it !in 'a'..'z' }) return emptyList()
        val matches = ArrayList<String>(3)
        for (length in lower.length - 1..lower.length + 1) {
            for (word in byLength[length].orEmpty()) {
                if (word.first() != lower.first()) continue
                val short = if (word.length < lower.length) word else lower
                val long = if (word.length < lower.length) lower else word
                var i = 1
                while (i < short.length && short[i] == long[i]) i++
                val skip = if (short.length == long.length) 1 else 0
                if (short.regionMatches(i + skip, long, i + 1, short.length - i - skip)) {
                    matches.add(word)
                    if (matches.size == 3) return matches
                }
            }
        }
        return matches
    }
}
