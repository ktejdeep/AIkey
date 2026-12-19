package com.aikey.keyboard.rewrite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionVerifierTest {

    @Test
    fun `all 8 rewrite presets are defined including custom instruction`() {
        assertEquals(8, RewritePreset.entries.size)
        assertTrue(RewritePreset.entries.any { it.isCustom })
    }

    @Test
    fun `verifySelectionForApply succeeds only when session, text, and bounds match`() {
        val snapshot = SelectionSnapshot(
            editorSessionId = 4L,
            selectedText = "i am gonna go",
            precedingContext = "Hey team, ",
            followingContext = " now.",
            selStart = 10,
            selEnd = 23
        )

        assertTrue(
            SelectionContextCapture.verifySelectionForApply(
                snapshot = snapshot,
                currentSessionId = 4L,
                currentSelectedText = "i am gonna go",
                currentSelStart = 10,
                currentSelEnd = 23
            )
        )

        // Different editor session
        assertFalse(
            SelectionContextCapture.verifySelectionForApply(
                snapshot = snapshot,
                currentSessionId = 5L,
                currentSelectedText = "i am gonna go",
                currentSelStart = 10,
                currentSelEnd = 23
            )
        )

        // Selection text changed
        assertFalse(
            SelectionContextCapture.verifySelectionForApply(
                snapshot = snapshot,
                currentSessionId = 4L,
                currentSelectedText = "i am",
                currentSelStart = 10,
                currentSelEnd = 14
            )
        )

        // Selection bounds shifted
        assertFalse(
            SelectionContextCapture.verifySelectionForApply(
                snapshot = snapshot,
                currentSessionId = 4L,
                currentSelectedText = "i am gonna go",
                currentSelStart = 12,
                currentSelEnd = 25
            )
        )
    }

    @Test
    fun `verifyUndoBuffer matches only when applied replacement is intact before cursor`() {
        assertTrue(SelectionContextCapture.verifyUndoBuffer("I will attend", "I will attend"))
        assertFalse(SelectionContextCapture.verifyUndoBuffer("I will attend!", "I will attend"))
        assertFalse(SelectionContextCapture.verifyUndoBuffer(null, "I will attend"))
    }
}
