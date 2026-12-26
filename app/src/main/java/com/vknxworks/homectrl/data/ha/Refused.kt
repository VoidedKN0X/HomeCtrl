package com.vknxworks.homectrl.data.ha

import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Sign-ins Home Assistant itself has refused, so that nothing sends one again by itself (a network change, a widget, the
 * background connection): some servers block an address after a few tries. Never what a proxy or a page in between
 * answered. It ends when you sign in again, reload the page or HomeCtrl starts anew. It counts for the address it was
 * refused at: at the server's other address the sign-in goes out once too.
 */
class Refused {
    private val signIns: MutableSet<Pair<String, String>> = ConcurrentHashMap.newKeySet()

    fun note(id: String, at: String, t: Tokens) {
        signIns += id to key(at, t)
    }

    fun stands(id: String, at: String, t: Tokens): Boolean = signIns.isNotEmpty() && (id to key(at, t)) in signIns

    fun forget(id: String) {
        signIns.removeAll { it.first == id }
    }

    /** Never the token itself: this stays in memory while HomeCtrl is locked. */
    private fun key(at: String, t: Tokens): String =
        MessageDigest.getInstance("SHA-256").digest("$at ${t.refreshToken.ifEmpty { t.accessToken }}".toByteArray()).joinToString("") { "%02x".format(it) }
}
