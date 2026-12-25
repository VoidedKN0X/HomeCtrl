package com.vknxworks.homectrl.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A settings file is only made from the user's own settings. */
class OwnSettingsTest {
    private val dir: File = Files.createTempDirectory("own").toFile()
    private val file = File(dir, "app.preferences_pb")
    private val theme = stringPreferencesKey("theme")
    private val hide = booleanPreferencesKey("hide_screenshots")

    @After fun clean() { dir.deleteRecursively() }

    /** One start of the app; the first read is the one for the file, as after a restart behind Android's file page. */
    private fun start(block: suspend (SafePrefs) -> Unit) = runBlocking {
        val job = Job()
        val scope = CoroutineScope(Dispatchers.IO + job)
        try {
            withTimeout(20_000) { block(SafePrefs(PreferenceDataStoreFactory.create(scope = scope) { file }, file) { it[hide] = true }) }
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test fun nothingIsHandedOutWhileTheSettingsCannotBeRead() {
        start { it.edit { p -> p[theme] = "MINE" } }
        val whole = file.readBytes()
        for (bad in listOf(whole.copyOf(whole.size - 3), ByteArray(0))) {
            file.writeBytes(bad)
            start { s ->
                assertNull(s.own())
                file.writeBytes(whole)
                assertTrue(s.tryAgain())
                assertEquals("MINE", s.own()!![theme])
            }
        }
        start { assertEquals("MINE", it.own()!![theme]) }
    }

    @Test fun aFirstStartHasSettingsOfItsOwn() = start { assertEquals(null, it.own()!![theme]) }
}
