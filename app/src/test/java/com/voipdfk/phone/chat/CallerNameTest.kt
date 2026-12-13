package com.voipdfk.phone.chat

import com.voipdfk.phone.data.Contact
import com.voipdfk.phone.data.DirectoryEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class CallerNameTest {
    private val contacts = listOf(
        Contact(DirectoryEntry("1000", "VA2DFK", "David"), alias = null, favorite = false, blf = false),
        Contact(DirectoryEntry("1002", "VA2YYY", "Marie"), alias = "Maman", favorite = false, blf = false),
    )

    @Test fun directoryNameReplacesTheBareNumber() = assertEquals("David", callerName("1000", "1000", contacts))
    @Test fun localAliasWins() = assertEquals("Maman", callerName("1002", null, contacts))
    @Test fun unknownNumberKeepsTheServerName() = assertEquals("Jean", callerName("1003", "Jean", contacts))
    @Test fun unknownNumberWithoutNameStaysNull() = assertEquals(null, callerName("1003", null, contacts))
}
