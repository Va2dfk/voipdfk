package com.voipdfk.phone.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class DialableTest {
    @Test fun strips_separators_from_pasted_number() = assertEquals("+15145551234", dialable("+1 (514) 555-1234"))
    @Test fun keeps_star_hash_plus() = assertEquals("*97#+1", dialable("*97# +1"))
    @Test fun caps_at_20() = assertEquals(20, dialable("1".repeat(30)).length)
    @Test fun drops_letters() = assertEquals("1000", dialable("poste 1000"))
}
