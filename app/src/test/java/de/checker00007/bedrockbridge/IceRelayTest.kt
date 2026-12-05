package de.checker00007.bedrockbridge

import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import org.junit.Assert.*
import org.junit.Test

class IceRelayTest {
    @Test fun repeatedJoinsRelayBothDirections() {
        val upstreamIp = InetAddress.getByName("127.0.0.1")
        repeat(5) { attempt ->
            // Model a new Wi-Fi IPv4 address on each service rebind.
            val ip = InetAddress.getByName("127.0.0.${2 + attempt}")
            DatagramSocket(0, upstreamIp).use { server ->
                DatagramSocket(0, ip).use { console ->
                    server.soTimeout = 2000
                    console.soTimeout = 2000
                    val relay = IceRelay(ip, ip, InetSocketAddress(upstreamIp, server.localPort)) {}
                    relay.use {
                        val answer = relay.start("v=0\r\na=fingerprint:sha-256 TEST\r\na=candidate:0 1 UDP 1 127.0.0.1 9 typ host\r\n")
                        assertTrue(answer.contains("a=fingerprint:sha-256 TEST"))
                        val port = answer.lineSequence().first { it.startsWith("a=candidate:") }.split(' ')[5].toInt()
                        val local = InetSocketAddress(ip, port)
                        val binding = ByteArray(20).apply {
                            this[1] = 1
                            java.nio.ByteBuffer.wrap(this, 4, 4).putInt(0x2112a442)
                        }
                        console.sendBytes(binding, local)
                        val (request, source) = server.receiveBytes(ByteArray(256))
                        assertArrayEquals(binding, request)
                        val payload = ByteArray(1200) { i -> i.toByte() }
                        server.sendBytes(payload, source)
                        assertArrayEquals(payload, console.receiveBytes(ByteArray(2048)).first)
                        console.sendBytes(payload, local)
                        assertArrayEquals(payload, server.receiveBytes(ByteArray(2048)).first)
                    }
                    assertTrue(relay.closed)
                }
            }
        }
    }
}
