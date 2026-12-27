package com.ahmad.esp32alarm.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.Base64

object Esp32Discovery {

    private data class LocalIpv4Address(
        val address: Inet4Address,
        val prefixLength: Int
    )

    private data class LocalNetworkTarget(
        val network: Network,
        val addresses: List<LocalIpv4Address>
    )

    suspend fun find(context: Context): String? = withContext(Dispatchers.IO) {
        val targets = getLocalNetworkTargets(context)
        if (targets.isEmpty()) return@withContext null

        discoverWithUdp(context, targets)?.let { return@withContext it }

        coroutineScope {
            for (target in targets) {
                val candidates = localHostAddresses(target)
                for (batch in candidates.chunked(32)) {
                    val found = batch.map { candidate ->
                        async(Dispatchers.IO) {
                            candidate.takeIf { isEsp32WebSocket(target.network, candidate) }
                        }
                    }.awaitAll().firstOrNull { it != null }
                    if (found != null) return@coroutineScope found
                }
            }
            null
        }
    }

    private fun isValidIpv4(value: String): Boolean {
        val parts = value.split('.')
        return parts.size == 4 && parts.all { part ->
            val octet = part.toIntOrNull()
            octet != null && octet in 0..255
        }
    }

    @Suppress("DEPRECATION")
    private fun getLocalNetworkTargets(context: Context): List<LocalNetworkTarget> {
        val connectivityManager = context.getSystemService(ConnectivityManager::class.java)
            ?: return emptyList()

        return connectivityManager.allNetworks.mapNotNull { network ->
            val capabilities = connectivityManager.getNetworkCapabilities(network)
                ?: return@mapNotNull null
            if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            ) return@mapNotNull null

            val addresses = connectivityManager.getLinkProperties(network)
                ?.linkAddresses
                ?.mapNotNull { linkAddress ->
                    val address = linkAddress.address as? Inet4Address ?: return@mapNotNull null
                    LocalIpv4Address(address, linkAddress.prefixLength)
                }
                .orEmpty()
            if (addresses.isEmpty()) null else LocalNetworkTarget(network, addresses)
        }
    }

    private fun ipv4BroadcastAddress(address: Inet4Address, prefixLength: Int): InetAddress? {
        if (prefixLength !in 1..30) return null
        val mask = -1 shl (32 - prefixLength)
        val ip = ByteBuffer.wrap(address.address).int
        val broadcast = ip or mask.inv()
        return InetAddress.getByAddress(ByteBuffer.allocate(4).putInt(broadcast).array())
    }

    private fun parseDiscoveryReply(message: String, source: InetAddress): String? {
        val prefix = "ESP32_ALARM_DISCOVERY:"
        if (!message.startsWith(prefix)) return null

        val announcedAddress = message.removePrefix(prefix).substringBefore(':').trim()
        val address = if (isValidIpv4(announcedAddress)) announcedAddress else source.hostAddress.orEmpty()
        return address.takeIf(::isValidIpv4)
    }

    private fun discoverWithUdp(
        context: Context,
        targets: List<LocalNetworkTarget>
    ): String? {
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = wifiManager?.createMulticastLock("esp32-discovery")
        multicastLock?.setReferenceCounted(false)

        try {
            if (multicastLock != null && !multicastLock.isHeld) multicastLock.acquire()

            for (target in targets) {
                val udpSocket = DatagramSocket(null)
                try {
                    udpSocket.broadcast = true
                    udpSocket.bind(InetSocketAddress(0))
                    target.network.bindSocket(udpSocket)
                    udpSocket.soTimeout = 900

                    val destinations = (target.addresses.mapNotNull {
                        ipv4BroadcastAddress(it.address, it.prefixLength)
                    } + InetAddress.getByName("255.255.255.255")).distinct()
                    val probe = "DISCOVER_ESP32_ALARM".toByteArray(Charsets.UTF_8)
                    
                    // Send probes twice with a small delay for guaranteed reception
                    repeat(2) {
                        destinations.forEach { destination ->
                            try {
                                udpSocket.send(DatagramPacket(probe, probe.size, destination, 4210))
                            } catch (_: IOException) {}
                        }
                        try { Thread.sleep(150) } catch (_: InterruptedException) {}
                    }

                    val deadline = SystemClock.elapsedRealtime() + 1200
                    val buffer = ByteArray(256)
                    val packet = DatagramPacket(buffer, buffer.size)
                    while (SystemClock.elapsedRealtime() < deadline) {
                        packet.length = buffer.size
                        try {
                            udpSocket.receive(packet)
                        } catch (_: SocketTimeoutException) {
                            continue
                        }
                        val reply = String(packet.data, 0, packet.length, Charsets.UTF_8).trim()
                        parseDiscoveryReply(reply, packet.address)?.let { return it }
                    }
                } catch (e: IOException) {
                    Log.w("EspDiscovery", "UDP discovery failed on ${target.network}", e)
                } finally {
                    udpSocket.close()
                }
            }
        } finally {
            if (multicastLock?.isHeld == true) multicastLock.release()
        }
        return null
    }

    private fun localHostAddresses(target: LocalNetworkTarget): List<String> {
        val result = linkedSetOf<String>()
        for ((address, prefixLength) in target.addresses) {
            val hostBits = 32 - prefixLength
            if (hostBits !in 2..9) continue

            val mask = -1 shl hostBits
            val localIp = ByteBuffer.wrap(address.address).int
            val networkAddress = localIp and mask
            val hostCount = 1 shl hostBits
            for (hostNumber in 1 until hostCount - 1) {
                val candidate = networkAddress or hostNumber
                if (candidate == localIp) continue
                result += InetAddress.getByAddress(
                    ByteBuffer.allocate(4).putInt(candidate).array()
                ).hostAddress.orEmpty()
            }
        }
        return result.toList()
    }

    private fun isEsp32WebSocket(network: Network, host: String): Boolean {
        val socket = network.socketFactory.createSocket()
        return try {
            socket.soTimeout = 500
            socket.connect(InetSocketAddress(host, 81), 300)
            val keyBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val key = Base64.getEncoder().encodeToString(keyBytes)
            val request = (
                "GET / HTTP/1.1\r\n" +
                    "Host: $host:81\r\n" +
                    "Upgrade: websocket\r\n" +
                    "Connection: Upgrade\r\n" +
                    "Sec-WebSocket-Key: $key\r\n" +
                    "Sec-WebSocket-Version: 13\r\n\r\n"
                ).toByteArray(Charsets.US_ASCII)
            socket.getOutputStream().write(request)
            BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.US_ASCII))
                .readLine()
                ?.startsWith("HTTP/1.1 101") == true
        } catch (_: IOException) {
            false
        } finally {
            socket.close()
        }
    }
}
