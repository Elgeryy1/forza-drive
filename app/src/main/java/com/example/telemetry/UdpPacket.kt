package com.example.telemetry

import java.net.DatagramPacket

internal fun DatagramPacket.prepareForReceive() {
    length = data.size - offset
}
