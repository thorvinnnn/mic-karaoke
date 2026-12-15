package com.karaoke

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.net.Inet4Address

data class Device(val name: String, val host: String)

private const val SERVICE_TYPE = "_karaokemic._udp."

/** Dipakai HP Player agar HP Mic bisa menemukannya otomatis di WiFi yang sama. */
class Registrar(ctx: Context) {
    private val nsd = ctx.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private var listener: NsdManager.RegistrationListener? = null

    fun register() {
        val info = NsdServiceInfo().apply {
            serviceName = "Karaoke-${Build.MODEL}"
            serviceType = SERVICE_TYPE
            port = Engine.PORT
        }
        val l = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(i: NsdServiceInfo) {}
            override fun onRegistrationFailed(i: NsdServiceInfo, e: Int) {}
            override fun onServiceUnregistered(i: NsdServiceInfo) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo, e: Int) {}
        }
        listener = l
        try { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, l) } catch (_: Exception) {}
    }

    fun unregister() {
        listener?.let { try { nsd.unregisterService(it) } catch (_: Exception) {} }
        listener = null
    }
}

/** Dipakai HP Mic untuk mencari HP Player. Hasil dikirim ke thread utama. */
class Finder(ctx: Context, private val onChange: (List<Device>) -> Unit) {
    private val nsd = ctx.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()
    private val found = LinkedHashMap<String, Device>()
    private val pending = ArrayDeque<NsdServiceInfo>()
    private var resolving = false
    private var listener: NsdManager.DiscoveryListener? = null

    private fun publish() {
        val list = synchronized(lock) { found.values.toList() }
        main.post { onChange(list) }
    }

    private fun next() {
        val info = synchronized(lock) {
            if (resolving) null else pending.removeFirstOrNull()?.also { resolving = true }
        } ?: return
        fun done() { synchronized(lock) { resolving = false }; next() }
        try {
            @Suppress("DEPRECATION")
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(s: NsdServiceInfo, e: Int) { done() }
                override fun onServiceResolved(s: NsdServiceInfo) {
                    @Suppress("DEPRECATION")
                    val h = s.host
                    if (h is Inet4Address) {
                        h.hostAddress?.let { addr ->
                            synchronized(lock) { found[s.serviceName] = Device(s.serviceName, addr) }
                            publish()
                        }
                    }
                    done()
                }
            })
        } catch (_: Exception) {
            synchronized(lock) { resolving = false }
        }
    }

    fun start() {
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, e: Int) {}
            override fun onStopDiscoveryFailed(t: String, e: Int) {}
            override fun onServiceFound(s: NsdServiceInfo) {
                synchronized(lock) { pending.addLast(s) }
                next()
            }
            override fun onServiceLost(s: NsdServiceInfo) {
                synchronized(lock) { found.remove(s.serviceName) }
                publish()
            }
        }
        listener = l
        try { nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, l) } catch (_: Exception) {}
    }

    fun stop() {
        listener?.let { try { nsd.stopServiceDiscovery(it) } catch (_: Exception) {} }
        listener = null
    }
}
