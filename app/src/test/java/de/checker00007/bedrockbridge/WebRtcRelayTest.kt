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
                    val input = process.inputStream.bufferedReader()
                    val output = process.outputStream.bufferedWriter()
                    fun readSdp() = Base64.getDecoder().decode(requireNotNull(input.readLine())).decodeToString()
                    fun sendSdp(value: String) {
                        output.write(Base64.getEncoder().encodeToString(value.encodeToByteArray()))
                        output.newLine()
                        output.flush()
                    }
                    val ip = InetAddress.getByName("127.0.0.1")
                    val port = requireNotNull(input.readLine()).toInt()
                    IceRelay(ip, ip, InetSocketAddress(ip, port)) { System.err.println(it) }.use { relay ->
                        sendSdp(relay.upstreamOffer(readSdp()))
                        sendSdp(relay.start(readSdp()))
                        assertTrue(process.waitFor(16, TimeUnit.SECONDS))
                        assertEquals(0, process.exitValue())
                    }
                } finally { process.destroyForcibly() }
            }
        } finally { Files.deleteIfExists(fixture) }
    }
}
