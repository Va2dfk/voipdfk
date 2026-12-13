package com.voipdfk.phone.ui.screens

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Test

class EmojiInsertTest {
    @Test fun insertsAtCursorAndMovesCursorAfter() {
        val r = insertAtCursor(TextFieldValue("Salut toi", TextRange(5)), "👍🏽", 4000)
        assertEquals("Salut👍🏽 toi", r.text)
        assertEquals(TextRange(5 + "👍🏽".length), r.selection)
    }

    @Test fun replacesSelection() {
        val r = insertAtCursor(TextFieldValue("abc", TextRange(0, 3)), "🇨🇦", 4000)
        assertEquals("🇨🇦", r.text)
    }

    @Test fun refusesWhenOverTheLimit() {
        val v = TextFieldValue("abcd", TextRange(4))
        assertEquals(v, insertAtCursor(v, "👨‍👩‍👧", 5))
    }
}
