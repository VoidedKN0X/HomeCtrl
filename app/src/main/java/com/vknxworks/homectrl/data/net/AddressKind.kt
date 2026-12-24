package com.vknxworks.homectrl.data.net

import java.net.Inet6Address
import java.net.InetAddress

/**
 * What kind of address a server's name led to, so a failure can say it without naming the address itself: behind a
 * VPN the same name may lead somewhere else than in a browser, which asks its own name service.
 * Shared by the Ctrl apps: keep the copies the same but for the package.
 */
enum class AddressKind {
    THIS_PHONE, HOME, TAILSCALE, PUBLIC;

    companion object {
        fun of(a: InetAddress): AddressKind {
            val b = a.address.map { it.toInt() and 0xFF }
            if (a.isLoopbackAddress || a.isAnyLocalAddress) return THIS_PHONE
            if (a is Inet6Address) return when {
                b.take(6) == listOf(0xfd, 0x7a, 0x11, 0x5c, 0xa1, 0xe0) -> TAILSCALE
                (b[0] and 0xFE) == 0xFC || (b[0] == 0xFE && (b[1] and 0xC0) == 0x80) -> HOME
                else -> PUBLIC
            }
            return when {
                b[0] == 100 && b[1] in 64..127 -> TAILSCALE
                b[0] == 10 || (b[0] == 172 && b[1] in 16..31) || (b[0] == 192 && b[1] == 168) || (b[0] == 169 && b[1] == 254) -> HOME
                else -> PUBLIC
            }
        }

        /** The kinds among [all], each once, with whether they are IPv6 ("home" and "public over IPv6" are two). */
        fun kinds(all: List<InetAddress>): List<Pair<AddressKind, Boolean>> = all.map { of(it) to (it is Inet6Address) }.distinct()
    }
}
