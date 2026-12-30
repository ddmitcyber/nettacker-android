package com.nettacker.android.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandValidatorTest {

    private val known: Set<String> = setOf(
        "port_scan", "clickjacking_vuln", "content_security_policy_vuln",
        "ssh_brute", "ftp_brute", "icmp_scan"
    )

    @Test
    fun wildcardInModulesIsRejectedWithClearMessage() {
        val r = CommandValidator.validate("nettacker -i example.com -m *_vuln -t 10", known)
        assertTrue(r is CommandValidator.Result.Invalid)
        val msg = (r as CommandValidator.Result.Invalid).reason
        assertTrue(msg, msg.contains("wildcard") && msg.contains("satu per satu"))
    }

    @Test
    fun wildcardInExcludeIsRejected() {
        val r = CommandValidator.validate("nettacker -i example.com -m port_scan -x *_brute", known)
        assertTrue(r is CommandValidator.Result.Invalid)
        assertTrue((r as CommandValidator.Result.Invalid).reason.contains("wildcard"))
    }

    @Test
    fun explicitModuleListIsAccepted() {
        val cmd = "nettacker -i example.com -m clickjacking_vuln,content_security_policy_vuln,port_scan -x ssh_brute,ftp_brute -t 10"
        val r = CommandValidator.validate(cmd, known)
        assertTrue(r.toString(), r is CommandValidator.Result.Valid)
        val v = r as CommandValidator.Result.Valid
        assertEquals(listOf("clickjacking_vuln", "content_security_policy_vuln", "port_scan"), v.parsed.modules)
        assertTrue(v.normalizedCommand.contains("-x ssh_brute,ftp_brute"))
        assertTrue(v.normalizedCommand.endsWith("-t 10"))
    }

    @Test
    fun unknownModuleStillRejected() {
        val r = CommandValidator.validate("nettacker -i example.com -m nope_vuln", known)
        assertTrue(r is CommandValidator.Result.Invalid)
        assertTrue((r as CommandValidator.Result.Invalid).reason.contains("tidak ditemukan"))
    }

    @Test
    fun sanitizeAiCommandDropsPingFlagButKeepsRest() {
        val s = CommandValidator.sanitizeAiCommand("nettacker -i example.com --ping-before-scan -m port_scan -t 10")
        assertEquals(listOf("--ping-before-scan"), s.removed)
        assertEquals("nettacker -i example.com -m port_scan -t 10", s.command)
        assertTrue(CommandValidator.validate(s.command, known) is CommandValidator.Result.Valid)
    }

    @Test
    fun sanitizeLeavesCommandWithoutPingUntouched() {
        val cmd = "nettacker -i example.com -m clickjacking_vuln -x ssh_brute -t 10"
        val s = CommandValidator.sanitizeAiCommand(cmd)
        assertTrue(s.removed.isEmpty())
        assertEquals(cmd, s.command)
    }
}

class FullVulnCommandTest {
    @Test
    fun allVulnModulesExplicitListPassesValidation() {
        val manual = java.io.File("src/main/assets/nettacker_manual.txt").readText()
        val names = com.nettacker.android.net.AiPrompts.moduleNamesFromManual(manual)
        val vuln = names.filter { it.endsWith("_vuln") }.sorted()
        val cmd = "nettacker -i example.com -m " + vuln.joinToString(",") + " -t 10"
        val r = CommandValidator.validate(cmd, names.toSet())
        assertTrue(r.toString().take(300), r is CommandValidator.Result.Valid)
        val v = r as CommandValidator.Result.Valid
        assertEquals(vuln, v.parsed.modules)
        assertEquals(cmd, v.normalizedCommand)
    }
}
