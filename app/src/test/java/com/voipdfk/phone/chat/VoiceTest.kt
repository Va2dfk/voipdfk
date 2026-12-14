package com.voipdfk.phone.chat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTest {
    private val d = "pbx.voipdfk.com"

    @Test fun ourFileShareLinkIsVoice() = assertTrue(Messages.isVoice("https://pbx.voipdfk.com:5281/file_share/AbC-12/voix.m4a", d))
    @Test fun hostIsCaseInsensitive() = assertTrue(Messages.isVoice("https://PBX.voipdfk.com:5281/file_share/x/y.m4a", d))
    @Test fun plainHttpIsNot() = assertFalse(Messages.isVoice("http://pbx.voipdfk.com:5281/file_share/x/y.m4a", d))
    @Test fun anotherServerIsNot() = assertFalse(Messages.isVoice("https://evil.example/file_share/x/y.m4a", d))
    @Test fun lookalikeHostIsNot() = assertFalse(Messages.isVoice("https://pbx.voipdfk.com.evil.example/file_share/x/y.m4a", d))
    @Test fun otherPathIsNot() = assertFalse(Messages.isVoice("https://pbx.voipdfk.com:5281/autre/y.m4a", d))
    @Test fun notAudioIsNot() = assertFalse(Messages.isVoice("https://pbx.voipdfk.com:5281/file_share/x/y.exe", d))
    @Test fun textAroundALinkIsNot() = assertFalse(Messages.isVoice("écoute https://pbx.voipdfk.com:5281/file_share/x/y.m4a", d))
    @Test fun plainTextIsNot() = assertFalse(Messages.isVoice("salut", d))
}
