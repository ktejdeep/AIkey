package com.aikey.keyboard.rewrite

enum class RewritePreset(
    val chipLabel: String,
    val instruction: String,
    val isCustom: Boolean = false
) {
    MAKE_FORMAL("Formal", "Make formal"),
    MAKE_CASUAL("Casual", "Make casual"),
    FIX_GRAMMAR("Grammar", "Fix grammar and spelling"),
    SHORTEN("Shorten", "Shorten while keeping core meaning"),
    EXPAND("Expand", "Expand with clear, natural detail"),
    IMPROVE_CLARITY("Clarity", "Improve clarity and readability"),
    TRANSLATE("Translate", "Translate to Spanish"),
    CUSTOM("Custom…", "", isCustom = true)
}
