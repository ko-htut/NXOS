package dev.nx1.files

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** File operations on a temporary folder (run: ./gradlew testReleaseUnitTest). */
class FsTest {
    private fun tmp() = Files.createTempDirectory("nxfiles").toFile()

    @Test fun freeNames() {
        val d = tmp()
        File(d, "a.jpg").writeText("x")
        assertEquals("a (1).jpg", Fs.freeName(d, "a.jpg").name)
        File(d, "a (1).jpg").writeText("x")
        assertEquals("a (2).jpg", Fs.freeName(d, "a.jpg").name)
        File(d, "dir").mkdir()
        assertEquals("dir (1)", Fs.freeName(d, "dir").name)
        assertEquals(".nomedia (1)", Fs.freeName(d.also { File(it, ".nomedia").writeText("") }, ".nomedia").name)
    }

    @Test fun copyAndMove() {
        val d = tmp()
        val src = File(d, "src").apply { mkdirs() }
        File(src, "one.txt").writeText("1")
        File(src, "sub").mkdirs(); File(src, "sub/two.txt").writeText("22")
        val dest = File(d, "dest").apply { mkdirs() }
        var last = 0L to 0L
        val copied = Fs.transfer(listOf(src), dest, false) { a, b -> last = a to b }
        assertEquals(listOf("src"), copied.map { it.name })
        assertEquals("22", File(dest, "src/sub/two.txt").readText())
        assertEquals(3L to 3L, last)
        assertTrue(File(src, "one.txt").exists())
        // Copy again: renamed, not overwritten
        assertEquals("src (1)", Fs.transfer(listOf(src), dest, false) { _, _ -> }.single().name)
        // Into itself: skipped
        assertTrue(Fs.transfer(listOf(src), File(src, "sub"), false) { _, _ -> }.isEmpty())
        // Move
        val moved = Fs.transfer(listOf(File(src, "one.txt")), dest, true) { _, _ -> }
        assertEquals("1", moved.single().readText())
        assertFalse(File(src, "one.txt").exists())
    }

    @Test fun renameAndMkdir() {
        val d = tmp()
        val f = File(d, "a.txt").apply { writeText("a") }
        File(d, "b.txt").writeText("b")
        assertNull(Fs.rename(f, "b.txt"))
        assertNull(Fs.rename(f, "x/y"))
        assertEquals("c.txt", Fs.rename(f, " c.txt ")?.name)
        assertEquals("New", Fs.mkdir(d, "New")?.name)
        assertNull(Fs.mkdir(d, "New"))
        assertTrue(Fs.inside(File(d, "New/x"), File(d, "New")))
        assertFalse(Fs.inside(File(d, "Newer"), File(d, "New")))
    }

    @Test fun sorting() {
        val d = tmp()
        val items = listOf(Item(File(d, "b"), false, 10, 1), Item(File(d, "A"), false, 30, 3), Item(File(d, "z"), true, 0, 2))
        assertEquals(listOf("z", "A", "b"), Fs.sorted(items, Sort.NAME).map { it.name })
        assertEquals(listOf("z", "A", "b"), Fs.sorted(items, Sort.DATE).map { it.name })
        assertEquals(listOf("z", "A", "b"), Fs.sorted(items, Sort.SIZE).map { it.name })
        assertEquals(listOf("z", "b", "A"), Fs.sorted(items.map { if (it.name == "b") it.copy(modified = 9) else it }, Sort.DATE).map { it.name })
    }
}
