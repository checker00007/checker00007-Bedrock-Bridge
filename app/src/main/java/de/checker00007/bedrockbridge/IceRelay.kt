package de.checker00007.bedrockbridge

import java.io.Closeable
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** One console per join. Only the configured upstream may receive forwarded datagrams. */
internal class IceRelay(
    private val local: InetAddress,
    private val console: InetAddress,
    private val target: InetSocketAddress,
    private val report: (String) -> Unit
) : Closeable {
    private val downstream = DatagramSocket(InetSocketAddress(local, 0))
    private val upstream = try {
        DatagramSocket().also { socket ->
            try { socket.connect(target) } catch (e: Exception) { socket.close(); throw e }
        }
    } catch (e: Exception) { downstream.close(); throw e }
    @Volatile private var peer: InetSocketAddress? = null
    private val activity = AtomicLong(System.nanoTime())
    private val directions = java.util.concurrent.atomic.AtomicInteger()

    val upstreamEndpoint: InetSocketAddress get() = upstream.localSocketAddress as InetSocketAddress

    fun upstreamOffer(offer: String): String = replaceCandidates(offer, upstreamEndpoint)

    fun start(answer: String): String {
        val rewritten = replaceCandidates(answer, downstream.localSocketAddress as InetSocketAddress)
        pump(downstream, true)
        pump(upstream, false)
        return rewritten
    }

    private fun replaceCandidates(sdp: String, advertised: InetSocketAddress): String {
        val lines = sdp.lineSequence().filter { it.isNotBlank() }.toList()
        require(lines.any { it.startsWith("a=candidate:") && it.split(' ').getOrNull(2).equals("udp", true) }) {
            "Geyser meldet keinen UDP-Kandidaten."
        }
        val rewritten = mutableListOf<String>()
        var inserted = false
        for (line in lines) {
            if (line.startsWith("a=candidate:")) {
                if (!inserted) {
                    rewritten += "a=candidate:bridge 1 UDP 2130706431 ${advertised.address.hostAddress} ${advertised.port} typ host"
                    inserted = true
                }
            } else rewritten += line
        }
        return rewritten.joinToString("\r\n", postfix = "\r\n")
    }

    private fun pump(input: DatagramSocket, fromConsole: Boolean) {
        input.soTimeout = 1000
        kotlin.concurrent.thread(name = if (fromConsole) "ice-console" else "ice-geyser", isDaemon = true) {
            val bytes = ByteArray(65507)
            val packet = DatagramPacket(bytes, bytes.size)
            var sawHandshake = false
            var sawApplicationData = false
            try {
                while (!input.isClosed && System.nanoTime() - activity.get() < TimeUnit.SECONDS.toNanos(60)) {
                    packet.length = bytes.size
                    try { input.receive(packet) } catch (_: SocketTimeoutException) { continue }
                    val from = packet.socketAddress as InetSocketAddress
                    if (fromConsole) {
                        if (from.address != console || (peer != null && peer != from)) continue
                        if (peer == null) {
                            if (packet.length < 20 || bytes[0].toInt() != 0 || bytes[1].toInt() != 1 ||
                                java.nio.ByteBuffer.wrap(bytes, 4, 4).int != 0x2112a442) continue
                            peer = from
                        }
                        packet.socketAddress = target
                        upstream.send(packet)
                    } else {
                        packet.socketAddress = peer ?: continue
                        downstream.send(packet)
                    }
                    val bit = if (fromConsole) 1 else 2
                    if (directions.getAndUpdate { it or bit } and bit == 0) {
                        report(if (fromConsole) "ICE-Relay: Erstes Paket von der Konsole." else "ICE-Relay: Erstes Paket vom Server.")
                    }
                    if (packet.length >= 13) {
                        val sender = if (fromConsole) "Konsole" else "Server"
                        when (bytes[0].toInt()) {
                            22 -> if (!sawHandshake) {
                                sawHandshake = true
                                report("DTLS: Erstes Handshake-Paket vom Endpunkt $sender weitergeleitet.")
                            }
                            23 -> if (!sawApplicationData) {
                                sawApplicationData = true
                                report("DTLS: Erste verschlüsselte Anwendungsdaten vom Endpunkt $sender weitergeleitet.")
                            }
                        }
                    }
                    activity.set(System.nanoTime())
                }
            } catch (e: java.io.IOException) {
                if (!input.isClosed) report("ICE-Relay: ${networkError(e)}")
            } finally { close() }
        }
    }

    val closed get() = downstream.isClosed
    override fun close() { downstream.close(); upstream.close() }
}
