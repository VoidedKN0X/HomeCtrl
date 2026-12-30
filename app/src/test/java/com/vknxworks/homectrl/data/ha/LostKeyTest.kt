package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.crypto.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** The key of a saved sign-in is lost (a phone update can do that): signing in again has to work, now and after a restart. */
class LostKeyTest {
    /** Stands in for the phone's secure hardware; [lost]: the keys made up to now can't be used any more. */
    private class Hardware : KeyWrapper {
        private var made = 0
        private var gone = 0
        fun lose() { gone = ++made }
        override fun wrap(plain: ByteArray): ByteArray = byteArrayOf(made.toByte()) + plain.reversedArray()
        override fun unwrap(wrapped: ByteArray): ByteArray =
            if (wrapped[0] < gone) throw java.security.UnrecoverableKeyException("made up") else wrapped.copyOfRange(1, wrapped.size).reversedArray()
    }

    /** One start of the app. */
    private fun start(dir: File, hw: Hardware): ServerStore {
        val keys = DataKeyStore(dir, hw)
        return ServerStore(dir, object : Sealer {
            override val lockEnabled = false
            override val sealNow = false
            override fun lockSeal(plain: String): String? = null
            override fun lockOpen(sealed: String): String? = null
            override fun isLockSealed(v: String) = false
            override val lockOpened = false
            override fun dataSeal(plain: ByteArray) = keys.sealNew(plain)
            override fun dataOpen(sealed: ByteArray) = keys.openSealed(sealed)
            override val dataBusy get() = keys.state == DataKeyStore.State.BUSY
        })
    }

    private fun signIn(s: ServerStore, token: String): ApiError? =
        try { s.add(Server(id = "a", externalUrl = "https://ha.example.org", notifyPersistent = true), Tokens(token)); null } catch (e: Exception) { ApiError.from(e) }

    @Test
    fun signingInAgainIsSavedAndThereAfterARestart() {
        val dir = Files.createTempDirectory("ha").toFile(); val hw = Hardware()
        assertNull(signIn(start(dir, hw), "one"))
        assertEquals("one", start(dir, hw).tokens("a").accessToken)
        hw.lose()
        // The server is still there, and what is wrong isn't called a network error.
        val s = start(dir, hw)
        assertEquals("https://ha.example.org", s.get("a")?.externalUrl)
        assertEquals(ApiError.SignInLost, ApiError.from(assertThrows(UnreadableException::class.java) { s.tokens("a") }))
        assertNull(signIn(s, "two"))
        assertEquals("two", s.tokens("a").accessToken)
        repeat(3) { assertEquals("two", start(dir, hw).tokens("a").accessToken) }
        // And once more, should it happen again.
        hw.lose()
        assertNull(signIn(start(dir, hw), "three"))
        assertEquals("three", start(dir, hw).tokens("a").accessToken)
        dir.deleteRecursively()
    }

    @Test
    fun onlyAFailureOfTheNetworkIsCalledThat() {
        assertEquals(ApiError.Network, ApiError.from(java.io.IOException("something")))
        assertEquals(ApiError.Network, ApiError.from(RuntimeException(java.io.IOException("something"))))
        assertEquals(ApiError.Unexpected("IllegalStateException"), ApiError.from(IllegalStateException("no key")))
        assertFalse(ApiError.from(IllegalStateException("no key")).unreachable)
    }
}
