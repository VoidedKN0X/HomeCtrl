package com.vknxworks.homectrl.data.ha

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivateHostsTest {
    @Test fun ownNetworkMayUsePlainHttp() {
        for (u in listOf("http://127.0.0.1:11434/v1", "http://localhost:8080", "http://${listOf(192, 168, 0, 20).joinToString(".")}/v1", "http://10.1.2.3", "http://172.16.0.1", "http://172.31.255.1",
            "http://100.100.1.2:4000", "http://[fd7a:115c:a1e0::1]/v1", "http://[::1]:11434", "http://nas:11434/v1", "http://ollama.lan/v1", "http://box.local", "http://pc.tail1234.ts.net/v1", "http://server.home.arpa"))
            assertFalse(u, PrivateHosts.isPublicPlainHttp(u))
    }

    @Test fun theInternetNeedsHttps() {
        for (u in listOf("http://api.example.com/v1", "http://8.8.8.8/v1", "http://172.32.0.1", "http://100.128.0.1", "http://192.169.1.1", "http://openrouter.ai/api/v1",
            "http://[2001:db8::1]/v1", "http://evil.lan.example.com", "http://", "http:///v1", "HTTP://API.EXAMPLE.COM"))
            assertTrue(u, PrivateHosts.isPublicPlainHttp(u))
    }

    @Test fun httpsIsAlwaysFine() {
        assertFalse(PrivateHosts.isPublicPlainHttp("https://api.example.com/v1"))
        assertFalse(PrivateHosts.isPublicPlainHttp("https://api.anthropic.com"))
    }
}
