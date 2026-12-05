package de.checker00007.bedrockbridge

import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.Base64
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class WebRtcRelayTest {
    @Test(timeout = 45000) fun encryptedDataChannelSurvivesFreshSession() {
        assumeTrue(System.getenv("BRIDGE_WEBRTC_TEST") == "1")
        val fixture = Files.createTempFile("bridge-peer", ".py")
        try {
            javaClass.getResourceAsStream("/webrtc_roundtrip.py")!!.use {
                Files.write(fixture, it.readBytes())
            }
            repeat(2) {
                val process = ProcessBuilder("python3", fixture.toString())
                    .redirectError(ProcessBuilder.Redirect.INHERIT).start()
                try {
                    val encoded = requireNotNull(process.inputStream.bufferedReader().readLine())
                    val answer = Base64.getDecoder().decode(encoded).decodeToString()
                    val candidates = answer.lineSequence().filter { it.startsWith("a=candidate:") }.toList()
                    val address = candidates.map { it.trim().split(Regex("\\s+")) }.firstOrNull {
                        it.size >= 8 && it[2].equals("udp", true) && ':' !in it[4]
                    } ?: error("No IPv4 UDP candidate in test peer answer: $candidates")
                    val ip = InetAddress.getByName(address[4])
                    IceRelay(ip, ip, InetSocketAddress(ip, address[5].toInt())) {}.use { relay ->
                        val response = relay.start(answer)
                        process.outputStream.bufferedWriter().use {
                            it.write(Base64.getEncoder().encodeToString(response.encodeToByteArray()))
                            it.newLine()
                        }
                        assertTrue(process.waitFor(16, TimeUnit.SECONDS))
                        assertEquals(0, process.exitValue())
                    }
                } finally { process.destroyForcibly() }
            }
        } finally { Files.deleteIfExists(fixture) }
    }
}
