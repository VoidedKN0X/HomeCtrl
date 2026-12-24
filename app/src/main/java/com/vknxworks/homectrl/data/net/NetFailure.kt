package com.vknxworks.homectrl.data.net

import okhttp3.Call
import okhttp3.Connection
import okhttp3.EventListener
import java.io.EOFException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale

/**
 * What kind of network failure an exception is, so the app can say it in plain words, and the short technical line
 * that goes with it. Shared by the Ctrl apps: keep the copies the same but for the package.
 */
object NetFailure {
    /** In the order that says most when a server's addresses failed in different ways. */
    enum class Kind {
        /** Something answered at the address and said no. */
        REFUSED,
        /** No answer in time (connecting, waiting for the answer, or the whole request). */
        TIMEOUT,
        /** The phone's network, or a VPN, knows no way to the address. */
        NO_ROUTE,
        UNKNOWN_HOST,
        /** Connected, then closed or cut off without a whole answer. */
        CLOSED,
        /** The network changed meanwhile. */
        INTERRUPTED,
    }

    /** Null: not one of these (a certificate, an answer that makes no sense, a fault of the app). */
    fun kind(e: Throwable): Kind? {
        val all = chain(e)
        // A server with several addresses: the others' failures come along as suppressed ones.
        if (all.any { it is ConnectException || it is NoRouteToHostException })
            return (all + all.flatMap { it.suppressed.toList() }.flatMap(::chain)).mapNotNull(::one).minOrNull() ?: Kind.REFUSED
        return all.firstNotNullOfOrNull(::one)
    }

    private fun one(e: Throwable): Kind? {
        val m = e.message.orEmpty()
        fun has(vararg w: String) = w.any { m.contains(it, ignoreCase = true) }
        return when {
            e is UnknownHostException -> Kind.UNKNOWN_HOST
            e is SocketTimeoutException -> Kind.TIMEOUT
            // The time for the whole request ran out (OkHttp's callTimeout), whatever it was waiting for.
            e is InterruptedIOException -> Kind.TIMEOUT.takeIf { m == "timeout" }
            e is EOFException -> Kind.CLOSED
            e !is IOException && e.javaClass.name != "android.system.ErrnoException" -> null
            has("ECONNREFUSED", "connection refused") -> Kind.REFUSED
            has("ETIMEDOUT", "timed out") -> Kind.TIMEOUT
            has("ENETUNREACH", "EHOSTUNREACH", "network is unreachable", "host is unreachable", "no route to host") || e is NoRouteToHostException -> Kind.NO_ROUTE
            has("ECONNABORTED", "connection abort") -> Kind.INTERRUPTED
            has("ECONNRESET", "connection reset", "EPIPE", "broken pipe", "unexpected end of stream", "connection closed", "closed by peer", "terminated the handshake", "stream was reset") -> Kind.CLOSED
            else -> null
        }
    }

    /**
     * "SocketTimeoutException · ETIMEDOUT · 10.0 s": only the kinds of failure, the system's code and the time it
     * took, never an address or a message (those can name the server).
     */
    fun detail(e: Throwable, ms: Long): String {
        val all = chain(e)
        val names = all.mapNotNull { x -> generateSequence<Class<*>>(x.javaClass) { it.superclass }.firstOrNull { c -> SYSTEM.any(c.name::startsWith) } }
            .filter { it != RuntimeException::class.java && it != Exception::class.java && it != Throwable::class.java }.map { it.simpleName }.distinct()
        val codes = all.mapNotNull { CODE.find(it.message.orEmpty())?.value }.distinct()
        return (names + codes + seconds(ms)).joinToString(" · ")
    }

    fun seconds(ms: Long): String = String.format(Locale.ROOT, "%.1f s", ms / 1000.0)

    private fun chain(e: Throwable): List<Throwable> = generateSequence(e) { x -> x.cause.takeIf { it !== x } }.take(10).toList()

    private val SYSTEM = listOf("java.", "javax.", "android.")
    private val CODE = Regex("\\bE(?:CONN(?:REFUSED|RESET|ABORTED)|TIMEDOUT|NETUNREACH|HOSTUNREACH|PIPE|ACCES|PERM|MSGSIZE|NETDOWN|ADDRNOTAVAIL|AI_[A-Z]+)\\b")
}

/** Whether a call got as far as the server: a time-out after that is an answer that never came, not a wrong address. */
class Reached : EventListener() {
    @Volatile var yes = false
        private set

    override fun secureConnectStart(call: Call) { yes = true }
    override fun connectionAcquired(call: Call, connection: Connection) { yes = true }
}
