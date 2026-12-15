package com.vknxworks.homectrl.data.ha

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.HttpUrl
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI

/**
 * Signing in through the browser (Home Assistant's /auth/authorize, IndieAuth style), as HomeCtrl for Linux does
 * it: HomeCtrl listens on 127.0.0.1 for the moment the browser comes back with the code. Home Assistant accepts a
 * loopback client id whose redirect address is on the same host and port, so no website of our own and no
 * internet connection are needed.
 */
class OAuthFlow private constructor(private val socket: ServerSocket, val clientId: String, private val state: String, val authorizeUrl: String) {

    /** Waits (up to 10 minutes) for the browser to come back. Returns the code. */
    suspend fun await(doneTitle: String, doneBody: String, backLabel: String, failed: String): String = withContext(Dispatchers.IO) {
        try {
            withTimeout(600_000) {
                while (true) {
                    val sock = socket.accept()
                    sock.use { s ->
                        if (!s.inetAddress.isLoopbackAddress) return@use
                        s.soTimeout = 10_000
                        val head = StringBuilder()
                        val input = s.getInputStream()
                        while (head.length < 8192) {
                            val c = input.read()
                            if (c < 0 || c == '\n'.code) break
                            head.append(c.toChar())
                        }
                        val target = head.split(' ').getOrNull(1) ?: "/"
                        val u = runCatching { URI("http://127.0.0.1$target") }.getOrNull() ?: return@use
                        val out = s.getOutputStream()
                        if (u.path != "/auth-callback") {
                            out.write(page("HomeCtrl", "Home Assistant for Android", null).toByteArray())
                            return@use
                        }
                        val q = (u.rawQuery ?: "").split('&').mapNotNull { p ->
                            val i = p.indexOf('=')
                            if (i < 0) null else java.net.URLDecoder.decode(p.substring(0, i), "UTF-8") to java.net.URLDecoder.decode(p.substring(i + 1), "UTF-8")
                        }.toMap()
                        if (q["state"] != state) {
                            out.write(page(failed, "", null).toByteArray())
                            return@use
                        }
                        val code = q["code"]
                        if (code.isNullOrEmpty()) {
                            out.write(page(failed, "", null).toByteArray())
                            throw ApiError.Text(failed)
                        }
                        out.write(page(doneTitle, doneBody, backLabel).toByteArray())
                        out.flush()
                        return@withTimeout code
                    }
                }
                @Suppress("UNREACHABLE_CODE")
                error("unreachable")
            }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            throw ApiError.Text(failed)
        } finally {
            runCatching { socket.close() }
        }
    }

    fun cancel() {
        runCatching { socket.close() }
    }

    companion object {
        /** A loopback port tried first, so the client id stays the same between sign-ins. */
        const val PREFERRED_PORT = 47803

        fun start(base: HttpUrl): OAuthFlow {
            val lo = InetAddress.getByName("127.0.0.1")
            val socket = runCatching { ServerSocket(PREFERRED_PORT, 8, lo) }.getOrElse { ServerSocket(0, 8, lo) }
            val port = socket.localPort
            val clientId = "http://127.0.0.1:$port/"
            val redirect = "http://127.0.0.1:$port/auth-callback"
            val state = Rest.randomHex(16)
            val url = base.resolve("auth/authorize")!!.newBuilder()
                .addQueryParameter("response_type", "code")
                .addQueryParameter("client_id", clientId)
                .addQueryParameter("redirect_uri", redirect)
                .addQueryParameter("state", state)
                .build().toString()
            return OAuthFlow(socket, clientId, state, url)
        }

        private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

        /** A small page in HomeCtrl's colours; with [back], a button that takes you back to the app. */
        fun page(title: String, body: String, back: String?): String {
            // With a way back: the button, and an attempt to go back by itself (browsers may ask first).
            val button = if (back != null) "<p><a class=b href=\"homectrl://signed-in\">${esc(back)}</a></p><script>setTimeout(function(){location.href='homectrl://signed-in'},300)</script>" else ""
            val html = "<!doctype html><html><head><meta charset=utf-8><meta name=viewport content=\"width=device-width\"><title>HomeCtrl</title>" +
                "<style>body{font-family:sans-serif;background:#0C1011;color:#EBEDE8;display:flex;min-height:90vh;align-items:center;justify-content:center;text-align:center;padding:24px}" +
                "h1{font-size:28px}p{color:#B9BFB0}b{color:#22D3EE}a.b{display:inline-block;margin-top:16px;padding:14px 26px;border-radius:999px;background:#22D3EE;color:#00363F;text-decoration:none;font-weight:600}</style></head>" +
                "<body><div><p><b>HomeCtrl</b></p><h1>${esc(title)}</h1><p>${esc(body)}</p>$button</div></body></html>"
            val bytes = html.toByteArray()
            return "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\nCache-Control: no-store\r\n\r\n$html"
        }
    }
}
