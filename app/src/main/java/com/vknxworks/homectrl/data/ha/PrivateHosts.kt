package com.vknxworks.homectrl.data.ha

import java.net.Inet6Address
import java.net.InetAddress

/**
 * Which addresses may be reached over plain HTTP: only ones on your own network, where nobody on the internet
 * can read along. The same rule as the other Ctrl apps: this phone itself (localhost, 127.0.0.0/8, ::1), private
 * and link-local IPv4 (10/8, 172.16/12, 192.168/16, 169.254/16), Tailscale's 100.64/10, unique-local and link-local
 * IPv6 (fc00::/7, fe80::/10), single-label names ("nas") and names ending in .lan, .local, .home.arpa, .internal,
 * .localhost or Tailscale's .ts.net. Everything else needs https://.
 */
object PrivateHosts {
    private val LOCAL_SUFFIXES = listOf(".lan", ".local", ".home.arpa", ".internal", ".localhost", ".ts.net")
    private val IPV4 = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")

    /** The host of an address ("http://[fd00::1]:8080/v1" → "fd00::1"), or null when it has none. */
    fun hostOf(url: String): String? = runCatching { java.net.URI(url.trim()).host?.trim('[', ']')?.takeIf { it.isNotEmpty() } }.getOrNull()

    /** [url] is plain HTTP to somewhere that isn't on your own network: what you send can be read on the way. */
    fun isPublicPlainHttp(url: String): Boolean {
        val u = url.trim()
        if (!u.startsWith("http://", ignoreCase = true)) return false
        // An address without a readable host is treated as public: it is refused rather than guessed at.
        val host = hostOf(u) ?: return true
        return !isPrivateHost(host)
    }

    fun isPrivateHost(host: String): Boolean {
        val h = host.lowercase().trim('[', ']').trimEnd('.')
        if (h == "localhost") return true
        ipLiteral(h)?.let { return isPrivateAddress(it) }
        if (!h.contains('.')) return h.isNotEmpty()
        return LOCAL_SUFFIXES.any { h.endsWith(it) }
    }

    fun isPrivateAddress(addr: InetAddress): Boolean {
        if (addr.isLoopbackAddress) return true
        val b = addr.address
        if (addr is Inet6Address) {
            val first = b[0].toInt() and 0xFF
            val second = b[1].toInt() and 0xFF
            return (first and 0xFE) == 0xFC || (first == 0xFE && (second and 0xC0) == 0x80)
        }
        if (b.size != 4) return false
        val a0 = b[0].toInt() and 0xFF
        val a1 = b[1].toInt() and 0xFF
        return a0 == 10 || (a0 == 172 && a1 in 16..31) || (a0 == 192 && a1 == 168) || (a0 == 169 && a1 == 254) || (a0 == 100 && a1 in 64..127)
    }

    /** An IP literal parsed without any DNS lookup, or null for a host name. */
    private fun ipLiteral(h: String): InetAddress? = when {
        IPV4.matches(h) -> runCatching { InetAddress.getByAddress(h.split('.').map { it.toInt().also { n -> require(n in 0..255) }.toByte() }.toByteArray()) }.getOrNull()
        h.contains(':') -> runCatching { InetAddress.getByName(h) }.getOrNull()
        else -> null
    }
}
