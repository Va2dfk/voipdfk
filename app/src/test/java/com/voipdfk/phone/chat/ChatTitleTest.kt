package com.voipdfk.phone.chat

import com.voipdfk.phone.data.Contact
import com.voipdfk.phone.data.DirectoryEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatTitleTest {
    private val contacts = listOf(
        Contact(DirectoryEntry("1001", "VE2XXX", "Jean"), alias = null, favorite = false, blf = false),
        Contact(DirectoryEntry("1002", "VA2YYY", "Marie"), alias = "Maman", favorite = false, blf = false),
    )

    @Test fun directory_name_and_callsign() = assertEquals(ChatTitle("Jean", "VE2XXX · 1001"), chatTitle("1001", contacts))
    @Test fun local_alias_wins() = assertEquals(ChatTitle("Maman", "VA2YYY · 1002"), chatTitle("1002", contacts))
    @Test fun unknown_extension_alone() = assertEquals(ChatTitle("1003", null), chatTitle("1003", contacts))
}
