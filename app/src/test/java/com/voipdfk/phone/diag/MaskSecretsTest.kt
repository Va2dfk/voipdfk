package com.voipdfk.phone.diag

import org.junit.Assert.assertEquals
import org.junit.Test

class MaskSecretsTest {
    @Test fun masks_sip_authorization_header() = assertEquals(
        "Authorization: ***",
        maskSecrets("Authorization: Digest username=\"1000\", response=\"abc123\""),
    )
    @Test fun masks_password_assignment_case_insensitive() = assertEquals("Password=***", maskSecrets("Password=hunter2"))
    @Test fun keeps_other_lines() {
        val text = "12-01 10:00 W/SipFgService: FGS type refusé : SecurityException\nline2"
        assertEquals(text, maskSecrets(text))
    }
    @Test fun masks_only_the_secret_line() = assertEquals("a\nsecret: ***\nb", maskSecrets("a\nsecret: x y\nb"))
}
