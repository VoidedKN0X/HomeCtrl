package com.vknxworks.homectrl.ui

import com.vknxworks.homectrl.data.ha.ApiError
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.UnknownHostException

class NetTest {
    @After
    fun reset() {
        Net.resumed.value = false
        Net.blocked.value = false
        Net.online.value = true
        Net.vpn.value = false
        Net.way.value = ""
    }

    @Test
    fun tellsWhenTheNetworkChanged() = runBlocking {
        var changes = 0
        val job = launch { Net.onChange(settleMs = 20) { changes++ } }
        suspend fun after(n: Int) { delay(120); assertEquals(n, changes) }
        // The first network isn't a change; its routes come a moment later.
        Net.available(1)
        after(0)
        // A VPN is turned on: Android tells of it first and of the old one's end after that.
        Net.available(2)
        Net.vpn.value = true
        Net.routes(2, "0.0.0.0/0")
        Net.lost(1)
        after(1)
        assertTrue(Net.vpn.value && Net.online.value)
        // The same routes again: nothing changed. An exit node: other routes on the same network.
        Net.routes(2, "0.0.0.0/0")
        after(1)
        Net.routes(2, "0.0.0.0/0 ::/0")
        after(2)
        // Told of the same network and its routes once more: nothing changed.
        Net.available(2)
        Net.vpn.value = true
        Net.routes(2, "0.0.0.0/0 ::/0")
        after(2)
        // Gone and back on the same network.
        Net.lost(2)
        assertFalse(Net.vpn.value || Net.online.value)
        after(2)
        Net.available(2)
        after(3)
        job.cancel()
    }

    @Test
    fun blockedNetworkIsNotServerNotFound() {
        val e = UnknownHostException("ha.example.org")
        Net.blocked.value = true
        assertTrue(Net.isBlockedFailure(e))
        Net.blocked.value = false
        assertFalse(Net.isBlockedFailure(e))
        // Offline: really can't find it.
        Net.blocked.value = true
        Net.online.value = false
        assertFalse(Net.isBlockedFailure(e))
        // Not a network failure.
        Net.online.value = true
        assertFalse(Net.isBlockedFailure(ApiError.Unauthorized))
    }

    @Test
    fun inFrontWaitsUntilResumed() = runBlocking {
        var calls = 0
        val r = async { Net.inFront { calls++; "tokens" } }
        delay(50)
        assertEquals(0, calls)
        Net.resumed.value = true
        assertEquals("tokens", r.await())
        assertEquals(1, calls)
    }

    @Test
    fun inFrontRetriesOnceAfterNetworkFailure() = runBlocking {
        Net.resumed.value = true
        var calls = 0
        val r = Net.inFront {
            calls++
            if (calls == 1) throw ApiError.UnknownHost
            "ok"
        }
        assertEquals("ok", r)
        assertEquals(2, calls)
        // Other failures aren't retried.
        calls = 0
        val e = runCatching { Net.inFront { calls++; throw ApiError.Unauthorized } }.exceptionOrNull()
        assertEquals(ApiError.Unauthorized, e)
        assertEquals(1, calls)
    }

    @Test
    fun whenAllowedRetriesWhenUnblocked() = runBlocking {
        Net.blocked.value = true
        var calls = 0
        val r = async {
            Net.whenAllowed {
                calls++
                if (calls == 1) throw ApiError.UnknownHost
                "sent"
            }
        }
        delay(50)
        yield()
        assertEquals(1, calls)
        Net.blocked.value = false
        assertEquals("sent", r.await())
        assertEquals(2, calls)
    }
}
