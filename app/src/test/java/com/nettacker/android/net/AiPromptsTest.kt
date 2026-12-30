package com.nettacker.android.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AiPromptsTest {

    private val manual: String by lazy { File("src/main/assets/nettacker_manual.txt").readText() }

    @Test
    fun manualModuleListIsRealAndComplete() {
        val names = AiPrompts.moduleNamesFromManual(manual)
        assertEquals(134, names.size)
        assertTrue(names.contains("port_scan"))
        assertTrue(names.contains("clickjacking_vuln"))
        assertTrue(names.contains("ssh_brute"))
    }

    @Test
    fun groupModulesSplitsByCategoryAndDropsRawSocket() {
        val g = AiPrompts.groupModules(AiPrompts.moduleNamesFromManual(manual))
        assertEquals(89, g.vuln.size)
        assertEquals(35, g.scan.size) // 36 scan - icmp_scan
        assertEquals(9, g.brute.size)
        assertFalse(g.scan.contains("icmp_scan"))
        assertTrue(g.vuln.all { it.endsWith("_vuln") })
        assertTrue(g.scan.all { it.endsWith("_scan") })
        assertTrue(g.brute.all { it.endsWith("_brute") })
    }

    @Test
    fun systemPromptContainsModuleListsAndNoWildcardExamples() {
        val prompt = AiPrompts.buildSystemPrompt(manual, "id", AiPrompts.moduleNamesFromManual(manual))
        val g = AiPrompts.groupModules(AiPrompts.moduleNamesFromManual(manual))
        assertTrue(prompt.contains("DAFTAR MODUL VULN (89)"))
        assertTrue(prompt.contains("DAFTAR MODUL SCAN (35)"))
        assertTrue(prompt.contains("DAFTAR MODUL BRUTE (9)"))
        for (m in g.vuln + g.scan + g.brute) assertTrue("missing $m", prompt.contains(m))
        assertFalse(prompt.contains("*_vuln"))
        assertFalse(prompt.contains("*_scan"))
        assertFalse(prompt.contains("*_brute"))
        assertTrue(prompt.contains("Jangan pernah memakai opsi ping-before-scan."))
        assertTrue(prompt.contains("pola wildcard"))
    }

    @Test
    fun truncatedJsonIsRejectedAndFullJsonKeptIntact() {
        val cut = "{\"command\": \"nettacker -i example.com -m clickjacking_vuln -x ssh_b"
        assertNull(AiPrompts.parseTranslation(cut))

        val cmd = "nettacker -i example.com -m clickjacking_vuln,port_scan -x ssh_brute -t 10"
        val full = "{\"command\": \"$cmd\", \"explanation\": \"x\", \"target\": \"example.com\"}"
        val parsed = AiPrompts.parseTranslation(full)
        assertNotNull(parsed)
        assertEquals(cmd, parsed!!.command)
    }

    @Test
    fun explainSystemPromptHasConclusionRule() {
        val prompt = AiPrompts.explainSystemPrompt("id")
        assertTrue(
            prompt.contains(
                "Kalau tidak ada event dari modul yang diminta, jangan menyimpulkan target aman. " +
                    "Katakan modul itu tidak menghasilkan hasil, pemeriksaannya kemungkinan tidak berjalan, " +
                    "dan hasilnya tidak diketahui. Sebutkan buktinya kalau ada, misalnya respons 400 atau " +
                    "ssl_flag false. Hanya simpulkan aman kalau ada event dari modul itu yang menyatakan tidak rentan."
            )
        )
    }

    @Test
    fun summarizeEventsKeepsOnlyModulePortAndLogs() {
        val json = """
        [
          {
            "module_name": "port_scan",
            "port": 443,
            "target": "example.com",
            "event": "ASCII banner noise",
            "json_event": {
              "response": {
                "conditions_results": {
                  "log": "{'running_service': 'http', 'ssl_flag': False}"
                }
              }
            }
          }
        ]
        """.trimIndent()
        val summary = AiPrompts.summarizeEvents(json)
        assertTrue(summary, summary.contains("1. modul=port_scan port=443 target=example.com"))
        assertTrue(summary, summary.contains("log:") && summary.contains("ssl_flag"))
        assertFalse(summary.contains("ASCII banner noise"))
    }

    @Test
    fun summarizeEventsHandlesEmptyAndTruncatedJson() {
        assertEquals("0 event (tidak ada temuan).", AiPrompts.summarizeEvents("[]"))
        val truncated = "[" + "{\"module_name\": \"clickjacking_vuln\", \"port\": 443, \"target\": \"example.com\"" 
        val summary = AiPrompts.summarizeEvents(truncated)
        assertTrue(summary, summary.contains("modul=clickjacking_vuln") && summary.contains("port=443"))
    }
}
