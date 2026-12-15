package com.p2pvideocall.call

import java.net.Inet4Address
import java.net.NetworkInterface

object NetUtils {
    private val IGNORED_PREFIXES = listOf("rmnet", "ccmni", "tun", "dummy", "lo", "v4-")

    /** Site-local IPv4 addresses, Wi-Fi first, then hotspot interfaces. Cellular is excluded. */
    fun localIpv4Addresses(): List<String> {
        val found = mutableListOf<Pair<Int, String>>()
        val ifaces = try { NetworkInterface.getNetworkInterfaces()?.toList() } catch (e: Exception) { null }
            ?: return emptyList()
        for (nif in ifaces) {
            val up = try { nif.isUp && !nif.isLoopback } catch (e: Exception) { false }
            if (!up || IGNORED_PREFIXES.any { nif.name.startsWith(it) }) continue
            val priority = when {
                nif.name.startsWith("wlan") -> 0
                nif.name.startsWith("swlan") || nif.name.startsWith("ap") || nif.name.startsWith("softap") -> 1
                else -> 2
            }
            for (addr in nif.inetAddresses.toList()) {
                if (addr is Inet4Address && addr.isSiteLocalAddress) {
                    addr.hostAddress?.let { found += priority to it }
                }
            }
        }
        return found.sortedBy { it.first }.map { it.second }.distinct()
    }
}