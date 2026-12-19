package com.aikey.keyboard.rewrite

import android.os.Build
import android.view.inputmethod.InputConnection

data class SelectionSnapshot(
    val editorSessionId: Long,
    val selectedText: String,
    val precedingContext: String,
    val followingContext: String,
    val selStart: Int,
    val selEnd: Int
)

object SelectionContextCapture {

    const val MAX_CONTEXT_CHARS = 200
    const val MAX_SELECTED_CHARS = 1800

    fun capture(
        ic: InputConnection,
        editorSessionId: Long,
        selStart: Int,
        selEnd: Int
    ): SelectionSnapshot? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val surrounding = ic.getSurroundingText(MAX_CONTEXT_CHARS, MAX_CONTEXT_CHARS, 0)
            if (surrounding != null) {
                val full = surrounding.text
                val sStart = surrounding.selectionStart.coerceIn(0, full.length)
                val sEnd = surrounding.selectionEnd.coerceIn(0, full.length)
                val low = minOf(sStart, sEnd)
                val high = maxOf(sStart, sEnd)
                if (low < high) {
                    val selected = full.subSequence(low, high).toString()
                        .take(MAX_SELECTED_CHARS)
                    if (selected.isNotBlank()) {
                        val before = full.subSequence(
                            (low - MAX_CONTEXT_CHARS).coerceAtLeast(0),
                            low
                        ).toString()
                        val after = full.subSequence(
                            high,
                            (high + MAX_CONTEXT_CHARS).coerceAtMost(full.length)
                        ).toString()
                        return SelectionSnapshot(
                            editorSessionId = editorSessionId,
                            selectedText = selected,
                            precedingContext = before,
                            followingContext = after,
                            selStart = selStart,
                            selEnd = selEnd
                        )
                    }
                }
            }
        }

        // Safe fallback for API 26-30 or when getSurroundingText returns null
        val selected = ic.getSelectedText(0)?.toString()?.take(MAX_SELECTED_CHARS)
        if (selected.isNullOrBlank()) return null

        val before = ic.getTextBeforeCursor(MAX_CONTEXT_CHARS, 0)?.toString().orEmpty()
        val after = ic.getTextAfterCursor(MAX_CONTEXT_CHARS, 0)?.toString().orEmpty()
        return SelectionSnapshot(
            editorSessionId = editorSessionId,
            selectedText = selected,
            precedingContext = before,
            followingContext = after,
            selStart = selStart,
            selEnd = selEnd
        )
    }

    fun verifySelectionForApply(
        snapshot: SelectionSnapshot,
        currentSessionId: Long,
        currentSelectedText: String?,
        currentSelStart: Int,
        currentSelEnd: Int
    ): Boolean {
        if (currentSessionId != snapshot.editorSessionId) return false
        if (currentSelectedText != snapshot.selectedText) return false
        if (snapshot.selStart >= 0 && currentSelStart >= 0) {
            if (currentSelStart != snapshot.selStart || currentSelEnd != snapshot.selEnd) {
                return false
            }
        }
        return true
    }

    fun verifyUndoBuffer(
        textBeforeCursor: String?,
        appliedReplacement: String
    ): Boolean = textBeforeCursor == appliedReplacement
}
