package com.vknxworks.homectrl.data.net

import okhttp3.Call
import okhttp3.Connection
import okhttp3.Dns
import okhttp3.EventListener
import okhttp3.Protocol
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Trying a server's addresses side by side stops at the first one that accepts the connection. One that accepts and
 * then never answers (a VPN or a proxy on the way can do that) would be taken again every time. Such an address goes
 * to the back until the network changes; it is never left out, and nothing extra is asked of anyone.
 * Shared by the Ctrl apps: keep the copies the same but for the package.
 */
class SilentLast(private val names: () -> Dns) : Dns {
    private val silent = LinkedHashSet<InetAddress>()

    override fun lookup(hostname: String): List<InetAddress> {
        val all = names().lookup(hostname)
        return synchronized(silent) { if (silent.isEmpty()) all else all.filter { it !in silent } + silent.filter { it in all } }
    }

    /** [a] was reached and didn't answer in time. */
    fun wasSilent(a: InetAddress) = synchronized(silent) {
        silent.remove(a)
        silent.add(a)
    }

    /** The network changed: what was silent there may answer here. */
    fun forget() = synchronized(silent) { silent.clear() }
}

/** How far a call got: a time-out after the server was reached is an answer that never came, not a wrong address. */
class Reached : EventListener() {
    private val trying = CopyOnWriteArrayList<InetAddress>()
    @Volatile var yes = false
        private set

    /** Every address the server's name led to (none when it is an address itself: then [tried] has it). */
    @Volatile var found: List<InetAddress> = emptyList()
        private set
    val tried = CopyOnWriteArrayList<InetAddress>()

    override fun dnsEnd(call: Call, domainName: String, inetAddressList: List<@JvmSuppressWildcards InetAddress>) {
        found = inetAddressList
    }

    /**
     * The address the call was waiting for once it was reached. During the encryption's start OkHttp doesn't say which
     * one it is; when several were still being tried they are all here.
     */
    @Volatile var addresses: List<InetAddress> = emptyList()
        private set

    override fun connectStart(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) {
        if (proxy.type() == Proxy.Type.DIRECT) inetSocketAddress.address?.let { trying.add(it); tried.addIfAbsent(it) }
    }

    override fun connectFailed(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy, protocol: Protocol?, ioe: IOException) {
        trying.remove(inetSocketAddress.address)
    }

    override fun secureConnectStart(call: Call) {
        yes = true
        addresses = trying.toList()
    }

    override fun connectionAcquired(call: Call, connection: Connection) {
        yes = true
        addresses = listOfNotNull(connection.route().takeIf { it.proxy.type() == Proxy.Type.DIRECT }?.socketAddress?.address)
    }
}
