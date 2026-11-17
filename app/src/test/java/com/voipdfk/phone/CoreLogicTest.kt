package com.voipdfk.phone

import com.voipdfk.phone.blf.BlfLimits
import com.voipdfk.phone.blf.blfDiff
import com.voipdfk.phone.blf.toggleBlf
import com.voipdfk.phone.contacts.DirectoryParsers
import com.voipdfk.phone.data.CallHistoryRecorder
import com.voipdfk.phone.data.DirectoryEntry
import com.voipdfk.phone.data.HistoryType
import com.voipdfk.phone.data.QuickDial
import com.voipdfk.phone.data.QuickDialGroup
import com.voipdfk.phone.data.QuickDials
import com.voipdfk.phone.sip.CallDirection
import com.voipdfk.phone.sip.CallInfo
import com.voipdfk.phone.sip.CallStatus
import com.voipdfk.phone.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Test

class CoreLogicTest {

    @Test fun quickDialsAddEditDeleteAndStorage() {
        val node = QuickDial(QuickDialGroup.ALLSTAR, "572870")
        val radio = QuickDial(QuickDialGroup.RADIO, "1981")
        val added = QuickDials.replace(listOf(node), null, radio)
        assertEquals(listOf(node, radio), added)
        val renamed = node.copy(label = "Node VE2")
        assertEquals(listOf(renamed, radio), QuickDials.replace(added, node, renamed)) // modifié sur place
        assertEquals(listOf(radio), QuickDials.replace(added, node, null))
        assertEquals(added, QuickDials.parseJson(QuickDials.toJson(added)))
        assertEquals(emptyList<QuickDial>(), QuickDials.parseJson(QuickDials.toJson(emptyList()))) // tout effacé ≠ défauts
        assertEquals(null, QuickDials.parseJson("pas du json"))
        assertEquals("*97#123", QuickDials.cleanNumber(" *97-#1 2a3"))
    }

    @Test fun csvExportVoipdfk() {
        // Format réel de services.voipdfk.com/export.php?format=csv (BOM + guillemets).
        val csv = "﻿Extension,Indicatif,Nom,Composer\r\n" +
            "1000,VA2DFK,\"VA2DFK David\",\"1-819-801-1833 puis 1000\"\r\n" +
            "1008,VE2CL,\"VE2CL Cédric, \"\"test\"\"\",\"x\"\r\n" +
            "abc,BAD,\"ligne invalide\",x\r\n" +
            "1000,VA2DFK,\"doublon\",x\r\n"
        assertEquals(
            listOf(
                DirectoryEntry("1000", "VA2DFK", "VA2DFK David"),
                DirectoryEntry("1008", "VE2CL", "VE2CL Cédric, \"test\""),
            ),
            DirectoryParsers.parseCsv(csv),
        )
    }

    @Test fun jsonRoundTripAndContractShape() {
        val entries = listOf(DirectoryEntry("1001", "VE2VB", "VE2VB Benoît"))
        assertEquals(entries, DirectoryParsers.parseJson(DirectoryParsers.toJson(entries)))
        val api = """{"version":1,"entries":[{"extension":"1001","callsign":"VE2VB","name":"VE2VB Benoît"}]}"""
        assertEquals(entries, DirectoryParsers.parseJson(api))
    }

    @Test fun blfSelectionCappedAtTen() {
        var sel = emptyList<String>()
        (1000..1015).forEach { sel = toggleBlf(sel, it.toString()) }
        assertEquals(BlfLimits.MAX, sel.size)
        sel = toggleBlf(sel, "1003")
        assertEquals(9, sel.size)
        sel = toggleBlf(sel, "1050")
        assertEquals("1050", sel.last())
    }

    @Test fun blfDiffOnlyTouchesChanges() {
        val (add, remove) = blfDiff(setOf("1000", "1001"), listOf("1001", "1002"))
        assertEquals(setOf("1002"), add)
        assertEquals(setOf("1000"), remove)
        val (add2, remove2) = blfDiff(setOf("1001"), listOf("1001"))
        assertEquals(emptySet<String>(), add2 + remove2)
        val many = (1000..1020).map { it.toString() }
        assertEquals(BlfLimits.MAX, blfDiff(emptySet(), many).first.size)
    }

    @Test fun updateOnlyWhenNewerAndHttps() {
        val json = """{"versionCode":3,"versionName":"0.2.0","apkUrl":"https://example.org/a.apk","notes":"x"}"""
        assertEquals("0.2.0", UpdateChecker.parse(json, 2)?.versionName)
        assertEquals(null, UpdateChecker.parse(json, 3))
        assertEquals(null, UpdateChecker.parse(json.replace("https://", "http://"), 2))
        val sha = "A".repeat(64)
        assertEquals("a".repeat(64), UpdateChecker.parse(json.replace("\"notes\"", "\"sha256\":\"$sha\",\"notes\""), 2)?.sha256)
        assertEquals(null, UpdateChecker.parse(json, 2)?.sha256)
    }

    @Test fun historyTypes() {
        val base = CallInfo("1", "1001", null, CallDirection.INCOMING, CallStatus.RINGING_IN, startedAtMillis = 0)
        assertEquals(HistoryType.MISSED, CallHistoryRecorder.toEntry(base, 5_000).type)
        val answered = CallHistoryRecorder.toEntry(base.copy(connectedAtMillis = 1_000), 61_000)
        assertEquals(HistoryType.INCOMING, answered.type)
        assertEquals(60L, answered.durationSeconds)
        assertEquals(HistoryType.OUTGOING, CallHistoryRecorder.toEntry(base.copy(direction = CallDirection.OUTGOING), 1).type)
    }
}
