package com.example.telemetry

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class UdpPacketTest {
    @Test
    fun prepareForReceiveRestoresCapacityAfterShortDatagram() {
        DatagramSocket(0).use { receiver ->
            DatagramSocket().use { sender ->
                receiver.soTimeout = 2_000
                val packet = DatagramPacket(ByteArray(1_024), 1_024)
                val address = InetAddress.getLoopbackAddress()

                sender.send(DatagramPacket(byteArrayOf(1), 1, address, receiver.localPort))
                receiver.receive(packet)
                assertEquals(1, packet.length)

                val expected = ByteArray(324) { it.toByte() }
                packet.prepareForReceive()
                sender.send(DatagramPacket(expected, expected.size, address, receiver.localPort))
                receiver.receive(packet)

                assertEquals(expected.size, packet.length)
                assertArrayEquals(expected, packet.data.copyOf(packet.length))
            }
        }
    }
}
