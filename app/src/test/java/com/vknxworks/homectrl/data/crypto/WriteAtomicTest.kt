package com.vknxworks.homectrl.data.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class WriteAtomicTest {
    private val dir = Files.createTempDirectory("homectrl-test").toFile()
    private val target = File(dir, "saved")

    @Test
    fun aSaveThatCantTakeTheFilesPlaceLeavesItAsItWas() {
        target.writeText("the last good one")
        val stuck = object : File(dir, "saved.tmp") {
            override fun renameTo(dest: File) = false
        }
        assertThrows(IOException::class.java) { SealedFile.writeAtomic(target, stuck, "newer".toByteArray()) }
        assertTrue(target.exists())
        assertEquals("the last good one", target.readText())
    }

    @Test
    fun aSaveTakesTheFilesPlace() {
        target.writeText("the last good one")
        val tmp = File(dir, "saved.tmp")
        SealedFile.writeAtomic(target, tmp, "newer".toByteArray())
        assertEquals("newer", target.readText())
        assertTrue(!tmp.exists())
    }
}
