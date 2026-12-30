package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.JsonFormat
import com.vknxworks.homectrl.data.crypto.SealedFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.nio.file.Files

class ServersTest {
    @Test
    fun addresses() {
        assertEquals("http://homeassistant.local:8123", normaliseAddress("homeassistant.local"))
        assertEquals("http://homeassistant:8123", normaliseAddress("homeassistant"))
        assertEquals("http://10.0.0.5:8123", normaliseAddress("10.0.0.5:8123"))
        // With a port and no scheme: plain HTTP only on your own network, HTTPS for an address on the internet.
        assertEquals("http://homeassistant.local:8123", normaliseAddress("homeassistant.local:8123"))
        assertEquals("http://ha.lan:8123", normaliseAddress("ha.lan:8123"))
        assertEquals("https://ha.example.com:8123", normaliseAddress("ha.example.com:8123"))
        assertEquals("https://203.0.113.7:8123", normaliseAddress("203.0.113.7:8123"))
        assertEquals("https://ha.example.com", normaliseAddress("ha.example.com"))
        assertEquals("https://abc.ui.nabu.casa", normaliseAddress("abc.ui.nabu.casa"))
        assertEquals("https://ha.example.com:8443", normaliseAddress("https://ha.example.com:8443/"))
        assertNull(normaliseAddress(""))
        assertNull(normaliseAddress("ftp://x.y"))
    }

    @Test
    fun urlsAndTitle() {
        val s = Server(id = "a", internalUrl = "http://ha.local:8123/", externalUrl = "http://ha.local:8123")
        assertEquals(listOf("http://ha.local:8123"), s.urls())
        assertEquals("ha.local", s.title())
        assertFalse(s.background)
        assertTrue(s.copy(notifyEvents = listOf("x")).background)
    }

    /** The same JSON as HomeCtrl for Linux's servers.json. */
    @Test
    fun linuxFormat() {
        val json = """[{"id":"x","name":"Home","internal_url":"http://h:8123","external_url":"","pins":{"h:443":"ab"},"auth":"oauth","client_id":"http://127.0.0.1:47803/","notify_persistent":true,"notify_events":["a"],"sensor_interval_min":5,"favourites":["light.a"],"unknown":1}]"""
        val list = JsonFormat.decodeFromString(kotlinx.serialization.builtins.ListSerializer(Server.serializer()), json)
        assertEquals("http://h:8123", list[0].internalUrl)
        assertEquals(mapOf("h:443" to "ab"), list[0].pins)
        assertEquals(5, list[0].sensorIntervalMin)
        assertTrue(JsonFormat.encodeToString(Server.serializer(), list[0]).contains("\"notify_persistent\":true"))
    }

    private class FakeSealer(var lock: Boolean, var open: Boolean) : Sealer {
        val key = ByteArray(32) { it.toByte() }
        override val lockEnabled get() = lock
        var leaving = false
        var whenAsked = {}
        override val sealNow: Boolean get() { whenAsked(); return lock && !leaving }
        override fun lockSeal(plain: String) = if (open) lockNo + plain.reversed() else null
        override fun lockOpen(sealed: String) = if (open && sealed.startsWith(lockNo)) sealed.removePrefix(lockNo).reversed() else null
        override fun isLockSealed(v: String) = v.startsWith("VAULT:")
        var busy = false
        var lost = false
        /** Changes with a lock made anew: what the old one sealed doesn't open. */
        var lockNo = "VAULT:"
        override val lockOpened get() = open
        override val dataBusy get() = busy
        override fun dataSeal(plain: ByteArray) = if (busy) null else SealedFile.seal(key, plain)
        override fun dataOpen(sealed: ByteArray) = if (busy || lost) null else runCatching { SealedFile.open(key, sealed) }.getOrNull()
    }

    @Test
    fun sealing() {
        val dir = Files.createTempDirectory("servers").toFile()
        val sealer = FakeSealer(lock = false, open = true)
        val store = ServerStore(dir, sealer)
        store.add(Server(id = "a", internalUrl = "http://h:8123"), Tokens("access", "refresh", 0))
        val raw = store.get("a")!!.secret
        assertFalse(raw.contains("access"))
        assertEquals("access", store.tokens("a").accessToken)
        // The app lock on: secrets of servers without background work are sealed with it.
        sealer.lock = true
        store.resealAll()
        assertTrue(store.get("a")!!.secret.startsWith("VAULT:"))
        sealer.open = false
        try {
            store.tokens("a")
            fail("locked")
        } catch (_: LockedException) {
        }
        // Background work keeps the data key, so it runs while locked.
        sealer.open = true
        store.update("a") { it.copy(reportSensors = true) }
        store.resealAll()
        assertFalse(store.get("a")!!.secret.startsWith("VAULT:"))
        sealer.open = false
        assertEquals("refresh", store.tokens("a").refreshToken)
        // Saved and read back by a new store.
        assertEquals("refresh", ServerStore(dir, sealer).tokens("a").refreshToken)
        assertFalse(SealedFile.isSealed(java.io.File(dir, "servers.json")))
        dir.deleteRecursively()
    }

    private fun why(f: () -> Unit): Exception = try { f(); error("opened") } catch (e: LockedException) { e } catch (e: UnreadableException) { e } catch (e: ListNotSavedException) { e }

    /** Sealed with the lock in the moment it goes off, they would be lost with its key. */
    @Test
    fun tokensRenewedWhileTheLockGoesOffStayReadable() {
        val sealer = FakeSealer(lock = true, open = true)
        val store = ServerStore(Files.createTempDirectory("servers").toFile(), sealer)
        // Decided outside the store's own lock, the answer could be out of date when they are written.
        var asked = 0
        sealer.whenAsked = { asked++; assertTrue(Thread.holdsLock(store)) }
        store.add(Server(id = "a", internalUrl = "http://h:8123"), Tokens("one", "refresh", 0))
        assertTrue(sealer.isLockSealed(store.get("a")!!.secret))
        sealer.leaving = true
        store.unsealAll()
        store.renewTokens("a", Tokens("two", "refresh", 0))
        assertTrue(store.setRegistration("a", Registration(webhookId = "w")))
        store.resealAll()
        for (v in listOf(store.get("a")!!.secret, store.get("a")!!.registration)) assertFalse(sealer.isLockSealed(v))
        assertEquals("two", store.tokens("a").accessToken)
        // It stays on after all.
        sealer.leaving = false
        assertTrue(store.resealAll())
        for (v in listOf(store.get("a")!!.secret, store.get("a")!!.registration)) assertTrue(sealer.isLockSealed(v))
        assertTrue(asked >= 5)
    }

    /** Its key went with the lock: "locked" would leave you in front of an app without a lock where nothing works. */
    @Test
    fun sealedWithALockThatIsOffAsksToSignInAgain() {
        val sealer = FakeSealer(lock = true, open = true)
        val store = ServerStore(Files.createTempDirectory("servers").toFile(), sealer)
        store.add(Server(id = "a", internalUrl = "http://h:8123"), Tokens("one", "refresh", 0))
        assertTrue(store.setRegistration("a", Registration(webhookId = "w")))
        val sealed = store.get("a")!!
        sealer.open = false
        assertTrue(why { store.tokens("a") } is LockedException)
        sealer.lock = false
        for (read in listOf({ store.tokens("a") }, { store.registration("a") })) {
            val e = why { read() } as UnreadableException
            assertFalse(e.busy)
            assertEquals(ApiError.SignInLost, ApiError.from(e))
        }
        // As saved until the new sign-in takes its place.
        assertEquals(sealed, store.get("a"))
        store.setTokens("a", Tokens("two", "refresh2", 0))
        assertEquals("two", store.tokens("a").accessToken)
    }

    @Test
    fun aKeyThatDoesntAnswerOrIsLostChangesNothing() {
        val dir = Files.createTempDirectory("servers").toFile()
        val sealer = FakeSealer(lock = false, open = true)
        val store = ServerStore(dir, sealer)
        store.add(Server(id = "a", internalUrl = "http://h:8123"), Tokens("access", "refresh", 0))
        store.setRegistration("a", Registration("hook"))
        val before = store.get("a")
        sealer.busy = true
        assertTrue((why { store.tokens("a") } as UnreadableException).busy)
        assertTrue((why { store.registration("a") } as UnreadableException).busy)
        assertEquals(ApiError.StorageBusy, ApiError.from(why { store.tokens("a") }))
        sealer.lock = true
        assertFalse(store.resealAll())
        assertEquals(before, store.get("a"))
        sealer.busy = false
        sealer.lost = true
        assertEquals(ApiError.SignInLost, ApiError.from(why { store.tokens("a") }))
        assertTrue(store.resealAll())
        assertEquals(before, store.get("a"))
        // The key is back: nothing was lost.
        sealer.lost = false
        assertEquals("refresh", store.tokens("a").refreshToken)
        assertEquals("hook", store.registration("a")!!.webhookId)
        dir.deleteRecursively()
    }

    @Test
    fun theLockStaysOnWhenItsSignInsCantGoBack() {
        val dir = Files.createTempDirectory("servers").toFile()
        val sealer = FakeSealer(lock = true, open = true)
        val store = ServerStore(dir, sealer)
        store.add(Server(id = "a", internalUrl = "http://h:8123"), Tokens("access", "refresh", 0))
        val before = store.get("a")
        sealer.busy = true
        assertTrue((why { store.unsealAll() } as UnreadableException).busy)
        assertEquals(before, store.get("a"))
        sealer.busy = false
        store.unsealAll()
        sealer.lock = false
        sealer.open = false
        assertEquals("refresh", store.tokens("a").refreshToken)
        dir.deleteRecursively()
    }

    @Test
    fun afterAResetOnlyWhatTheOldLockSealedIsAskedAgain() {
        val dir = Files.createTempDirectory("servers").toFile()
        val sealer = FakeSealer(lock = true, open = true)
        val store = ServerStore(dir, sealer)
        store.add(Server(id = "a", internalUrl = "http://h:8123"), Tokens("access", "refresh", 0))
        store.add(Server(id = "b", internalUrl = "http://i:8123", reportSensors = true), Tokens("access", "other", 0))
        sealer.lockNo = "VAULT:2:"
        assertEquals(ApiError.SignInLost, ApiError.from(why { store.tokens("a") }))
        assertEquals("other", store.tokens("b").refreshToken)
        assertTrue(store.resealAll())
        store.setTokens("a", Tokens("new", "newer", 0))
        assertEquals("newer", store.tokens("a").refreshToken)
        // Closed is still "locked", not "lost".
        sealer.open = false
        assertEquals(ApiError.Locked, ApiError.from(why { store.tokens("a") }))
        dir.deleteRecursively()
    }

    @Test
    fun aDamagedFileIsKept() {
        val dir = Files.createTempDirectory("servers").toFile()
        java.io.File(dir, "servers.json").writeText("[{\"id\":")
        val store = ServerStore(dir, FakeSealer(lock = false, open = true))
        assertTrue(store.list().isEmpty())
        store.add(Server(id = "a"), Tokens("access", "refresh", 0))
        assertEquals("[{\"id\":", dir.listFiles()!!.single { it.name.startsWith("servers.json.unreadable") }.readText())
        dir.deleteRecursively()
    }

    /** A connection that was still renewing its tokens while you signed out. */
    @Test
    fun lateTokensDoNotBringASignInBack() {
        val store = ServerStore(Files.createTempDirectory("servers").toFile(), FakeSealer(lock = false, open = true))
        store.add(Server(id = "a", internalUrl = "http://h:8123"), Tokens("access", "refresh", 0))
        store.renewTokens("a", Tokens("new", "refresh", 0))
        assertEquals("new", store.tokens("a").accessToken)
        assertTrue(store.signOut("a"))
        store.renewTokens("a", Tokens("late", "refresh", 0))
        assertEquals("", store.get("a")!!.secret)
        assertTrue(store.remove("a"))
        store.renewTokens("a", Tokens("late", "refresh", 0))
        assertTrue(store.list().isEmpty())
    }

    /** With a full storage: "Forgot PIN?" may not take the lock off a sign-in that is still there. */
    @Test
    fun aSignInThatCannotBeDeletedIsNotCalledGone() {
        val dir = Files.createTempDirectory("servers").toFile()
        val store = ServerStore(dir, FakeSealer(lock = false, open = true))
        store.add(Server(id = "a", internalUrl = "http://h:8123", favourites = listOf("light.a")), Tokens("access", "refresh", 0))
        val before = store.list()
        dir.setWritable(false)
        try {
            // As root, or on a disk that doesn't care, this test would say nothing.
            assertTrue("the folder can still be written to", runCatching { java.io.File(dir, "probe").createNewFile() }.isFailure)
            assertFalse(store.removeAll())
            assertFalse(store.remove("a"))
            assertFalse(store.signOut("a"))
            assertEquals(before, store.list())
            assertEquals(before, ServerStore(dir, FakeSealer(lock = false, open = true)).list())
        } finally {
            dir.setWritable(true)
        }
        assertTrue(store.signOut("a"))
        assertEquals("", store.get("a")!!.secret)
        assertTrue(store.get("a")!!.favourites.isEmpty())
        assertTrue(store.removeAll())
        assertTrue(ServerStore(dir, FakeSealer(lock = false, open = true)).list().isEmpty())
    }

    /** A read that fails for a moment: the servers are there, and nothing was put aside. */
    @Test
    fun aReadThatFailsOnceIsTriedAgain() = inFolderWithAServer { dir, before ->
        var fails = 1
        val store = ServerStore(dir, FakeSealer(lock = false, open = true)) { if (fails-- > 0) throw IOException("later") else it.readBytes() }
        assertEquals(before, store.list())
        assertEquals(ServerStore.Trouble.NONE, store.trouble.value)
        assertTrue(aside(dir).isEmpty())
    }

    /** While it can't be read, no change may take the place of the servers that are in it. */
    @Test
    fun aListThatCannotBeReadIsNeverWrittenOver() = inFolderWithAServer { dir, before ->
        val file = java.io.File(dir, "servers.json")
        val saved = file.readText()
        var broken = true
        val store = ServerStore(dir, FakeSealer(lock = false, open = true)) { if (broken) throw IOException("no") else it.readBytes() }
        assertEquals(ServerStore.Trouble.UNREAD, store.trouble.value)
        assertTrue(store.list().isEmpty())
        assertEquals(ApiError.NotSaved, ApiError.from(why { store.add(Server(id = "b"), Tokens("x", "y", 0)) }))
        assertEquals(null, store.update("a") { it.copy(name = "z") })
        assertFalse(store.updateOrKeep("a") { it.copy(name = "z") })
        assertFalse(store.remove("a"))
        assertFalse(store.signOut("a"))
        // The lock has to stay on: what it sealed isn't known.
        assertFalse(store.resealAll())
        assertTrue(why { store.unsealAll() } is ListNotSavedException)
        assertFalse(store.tryAgain())
        assertEquals(saved, file.readText())
        assertTrue(aside(dir).isEmpty())

        broken = false
        assertTrue(store.tryAgain())
        assertEquals(before, store.list())
        assertEquals(ServerStore.Trouble.NONE, store.trouble.value)
        store.add(Server(id = "b"), Tokens("x", "y", 0))
        assertEquals(listOf("a", "b"), ServerStore(dir, FakeSealer(lock = false, open = true)).list().map { it.id })
    }

    @Test
    fun startingOverKeepsTheFileUntilTheLastSignInGoes() = inFolderWithAServer { dir, _ ->
        val saved = java.io.File(dir, "servers.json").readText()
        val store = ServerStore(dir, FakeSealer(lock = false, open = true)) { throw IOException("no") }
        assertTrue(store.startOver())
        assertEquals(ServerStore.Trouble.NONE, store.trouble.value)
        assertEquals(saved, aside(dir).single().readText())
        val next = ServerStore(dir, FakeSealer(lock = false, open = true))
        assertEquals(ServerStore.Trouble.NONE, next.trouble.value)
        next.add(Server(id = "b"), Tokens("x", "y", 0))
        next.add(Server(id = "c"), Tokens("x", "y", 0))
        assertTrue(next.signOut("b"))
        assertEquals(1, aside(dir).size)
        assertTrue(next.remove("c"))
        assertTrue(aside(dir).isEmpty())
    }

    /** "Forgot PIN?" also works on a list that can't be read, and leaves no sign-in behind. */
    @Test
    fun everythingCanBeRemovedWithoutReadingIt() = inFolderWithAServer { dir, _ ->
        java.io.File(dir, "servers.json.unreadable-1").writeText("old")
        val store = ServerStore(dir, FakeSealer(lock = true, open = false)) { throw IOException("no") }
        assertTrue(store.removeAll())
        assertEquals(ServerStore.Trouble.NONE, store.trouble.value)
        assertTrue(aside(dir).isEmpty())
        assertEquals("[]", java.io.File(dir, "servers.json").readText())
    }

    /** Said again at each start until a server is added: the first one may have been in the background. */
    @Test
    fun aDamagedListIsSaidUntilAServerIsAdded() {
        val dir = Files.createTempDirectory("servers").toFile()
        java.io.File(dir, "servers.json").writeText("[{")
        fun start() = ServerStore(dir, FakeSealer(lock = false, open = true))
        assertEquals(ServerStore.Trouble.DAMAGED, start().trouble.value)
        val store = start()
        assertEquals(ServerStore.Trouble.DAMAGED, store.trouble.value)
        store.dismissDamaged()
        assertEquals(ServerStore.Trouble.NONE, store.trouble.value)
        store.add(Server(id = "a"), Tokens("x", "y", 0))
        assertEquals(ServerStore.Trouble.NONE, start().trouble.value)
        dir.deleteRecursively()
    }

    /** With a full storage the lock can't go off, or its sign-ins would be lost with it. */
    @Test
    fun theLockStaysWhenItsSignInsCannotBeSaved() {
        val dir = Files.createTempDirectory("servers").toFile()
        val store = ServerStore(dir, FakeSealer(lock = true, open = true))
        store.add(Server(id = "a", internalUrl = "http://h:8123"), Tokens("access", "refresh", 0))
        val before = store.list()
        dir.setWritable(false)
        try {
            assertTrue("the folder can still be written to", runCatching { java.io.File(dir, "probe").createNewFile() }.isFailure)
            assertTrue(why { store.unsealAll() } is ListNotSavedException)
            assertEquals(ApiError.NotSaved, ApiError.from(why { store.add(Server(id = "b"), Tokens("x", "y", 0)) }))
            assertEquals(before, store.list())
        } finally {
            dir.setWritable(true)
        }
        store.unsealAll()
        assertTrue(before != store.list())
        dir.deleteRecursively()
    }

    @Test
    fun anUnexpectedErrorHasANameThatAReleaseKeeps() {
        class Mine : IllegalStateException()
        assertEquals("IllegalStateException", ApiError.kindOf(Mine()))
        assertEquals("NullPointerException", ApiError.kindOf(NullPointerException()))
    }

    /** You signed out and in again while the old connection was still renewing its tokens or registering this phone. */
    @Test
    fun whatComesLateDoesNotReplaceANewerSignIn() {
        val store = ServerStore(Files.createTempDirectory("servers").toFile(), FakeSealer(lock = false, open = true))
        store.add(Server(id = "a", internalUrl = "http://h:8123"), Tokens("access", "refresh", 0))
        assertTrue(store.setRegistration("a", Registration("old"), "My phone"))
        assertEquals("My phone", store.get("a")!!.deviceName)
        assertTrue(store.signOut("a"))
        assertFalse(store.setRegistration("a", Registration("late")))
        store.registrationChanged("a", Registration("old", sensors = listOf("battery")))
        assertEquals("", store.get("a")!!.registration)
        store.setTokens("a", Tokens("second", "other", 0))
        store.renewTokens("a", Tokens("late", "refresh", 0))
        assertEquals("second", store.tokens("a").accessToken)
        store.setRegistration("a", Registration("new"))
        store.registrationChanged("a", Registration("old"), gone = true)
        assertEquals("new", store.registration("a")!!.webhookId)
        store.registrationChanged("a", Registration("new", sensors = listOf("battery")))
        assertEquals(listOf("battery"), store.registration("a")!!.sensors)
        store.registrationChanged("a", Registration("new"), gone = true)
        assertEquals("", store.get("a")!!.registration)
    }

    @Test
    fun aRegistrationThatIsNotSavedIsSaidAndUsedAgain() {
        val dir = Files.createTempDirectory("servers").toFile()
        val store = ServerStore(dir, FakeSealer(lock = false, open = true))
        store.add(Server(id = "a", internalUrl = "http://h:8123"), Tokens("access", "refresh", 0))
        dir.setWritable(false)
        try {
            assertTrue(why { store.setRegistration("a", Registration("hook")) } is ListNotSavedException)
        } finally {
            dir.setWritable(true)
        }
        assertEquals("hook", store.registration("a")!!.webhookId)
        assertTrue(store.updateOrKeep("a") { it.copy(notifyTarget = true) })
        assertEquals("hook", ServerStore(dir, FakeSealer(lock = false, open = true)).registration("a")!!.webhookId)
    }

    /** What was put aside can't be deleted: nothing changes, so signing out can be tried again. */
    @Test
    fun aFailedSignOutCanBeTriedAgain() = inFolderWithAServer { dir, before ->
        val old = java.io.File(dir, "servers.json.unreadable-1").apply { mkdir() }
        val inside = java.io.File(old, "x").apply { writeText("x") }
        val store = ServerStore(dir, FakeSealer(lock = false, open = true))
        assertFalse(store.signOut("a"))
        assertFalse(store.remove("a"))
        assertEquals(before, store.list())
        inside.delete()
        assertTrue(store.remove("a"))
        assertTrue(store.list().isEmpty())
        assertTrue(aside(dir).isEmpty())
    }

    private fun aside(dir: java.io.File) = dir.listFiles()!!.filter { ".unreadable-" in it.name }

    private fun inFolderWithAServer(test: (java.io.File, List<Server>) -> Unit) {
        val dir = Files.createTempDirectory("servers").toFile()
        val first = ServerStore(dir, FakeSealer(lock = false, open = true))
        first.add(Server(id = "a", internalUrl = "http://h:8123"), Tokens("access", "refresh", 0))
        test(dir, first.list())
        dir.deleteRecursively()
    }
}
