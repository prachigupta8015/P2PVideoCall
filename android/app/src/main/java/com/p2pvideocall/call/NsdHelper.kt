package com.p2pvideocall.call

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import java.net.Inet4Address

/** Android NSD (mDNS/DNS-SD): Host registers the room, Client discovers + resolves it. */
class NsdHelper(context: Context, private val listener: Listener) {

    data class DiscoveredHost(
        val serviceName: String,
        val name: String,
        val roomId: String,
        val ip: String,
        val port: Int,
    )

    interface Listener {
        fun onRegistered(serviceName: String)
        fun onHostFound(host: DiscoveredHost)
        fun onHostLost(serviceName: String)
        fun onNsdError(message: String)
    }

    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    // NsdManager can only resolve one service at a time -> queue them.
    private val lock = Any()
    private val resolveQueue = ArrayDeque<NsdServiceInfo>()
    private var resolving = false

    // ---------- Host ----------

    fun register(roomId: String, deviceName: String, port: Int) {
        unregister()
        val info = NsdServiceInfo().apply {
            serviceName = "P2PCall-$roomId"
            serviceType = SERVICE_TYPE
            setPort(port)
            setAttribute("room", roomId)
            setAttribute("name", deviceName)
        }
        val l = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) = listener.onRegistered(info.serviceName)
            override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) =
                listener.onNsdError("Could not advertise room on the network (NSD $code). Clients can still join by IP.")
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) {}
        }
        registrationListener = l
        nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, l)
    }

    fun unregister() {
        registrationListener?.let { runCatching { nsd.unregisterService(it) } }
        registrationListener = null
    }

    // ---------- Client ----------

    fun startDiscovery() {
        stopDiscovery()
        multicastLock = wifi.createMulticastLock("p2pcall-nsd").apply {
            setReferenceCounted(false)
            acquire()
        }
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, code: Int) =
                listener.onNsdError("Network discovery failed ($code). Enter the host IP manually.")
            override fun onStopDiscoveryFailed(serviceType: String, code: Int) {}
            override fun onServiceFound(info: NsdServiceInfo) {
                if (info.serviceType.contains("_p2pcall")) enqueueResolve(info)
            }
            override fun onServiceLost(info: NsdServiceInfo) = listener.onHostLost(info.serviceName)
        }
        discoveryListener = l
        nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, l)
    }

    fun stopDiscovery() {
        discoveryListener?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        discoveryListener = null
        synchronized(lock) {
            resolveQueue.clear()
            resolving = false
        }
        multicastLock?.let { if (it.isHeld) it.release() }
        multicastLock = null
    }

    fun release() {
        stopDiscovery()
        unregister()
    }

    private fun enqueueResolve(info: NsdServiceInfo) {
        synchronized(lock) {
            resolveQueue.addLast(info)
            if (resolving) return
            resolving = true
        }
        resolveNext()
    }

    @Suppress("DEPRECATION") // resolveService is deprecated on API 34 but still works and covers API 24+
    private fun resolveNext() {
        val next = synchronized(lock) {
            resolveQueue.removeFirstOrNull().also { if (it == null) resolving = false }
        } ?: return
        nsd.resolveService(next, object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, code: Int) {
                Log.w(TAG, "Resolve failed for ${info.serviceName}: $code")
                resolveNext()
            }
            override fun onServiceResolved(info: NsdServiceInfo) {
                toHost(info)?.let(listener::onHostFound)
                resolveNext()
            }
        })
    }

    private fun toHost(info: NsdServiceInfo): DiscoveredHost? {
        val ip = hostAddress(info) ?: return null
        val attrs = info.attributes
        val room = attrs["room"]?.let { String(it) } ?: info.serviceName.removePrefix("P2PCall-")
        val name = attrs["name"]?.let { String(it) } ?: info.serviceName
        return DiscoveredHost(info.serviceName, name, room, ip, info.port)
    }

    @Suppress("DEPRECATION")
    private fun hostAddress(info: NsdServiceInfo): String? {
        val addrs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            info.hostAddresses
        } else {
            listOfNotNull(info.host)
        }
        return (addrs.firstOrNull { it is Inet4Address } ?: addrs.firstOrNull())?.hostAddress
    }

    companion object {
        const val SERVICE_TYPE = "_p2pcall._tcp."
        private const val TAG = "NsdHelper"
    }
}