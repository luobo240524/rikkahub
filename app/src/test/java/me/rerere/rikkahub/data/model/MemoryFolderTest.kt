package me.rerere.rikkahub.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MemoryFolderTest {
    @Test
    fun `folder paths must live under topics`() {
        assertEquals("/topics/coffee", MemoryFolder.normalizePath("/topics/coffee"))
        assertEquals("/topics/work/projects", MemoryFolder.normalizePath("topics/work/projects/"))
        assertNull(MemoryFolder.normalizePath("/people/mom"))
        assertNull(MemoryFolder.normalizePath("/topics"))
        assertNull(MemoryFolder.normalizePath("/topics/coffee.md"))
        assertNull(MemoryFolder.normalizePath("/topics/.hidden"))
        assertNull(MemoryFolder.normalizePath("/topics/ coffee"))
    }

    @Test
    fun `display title falls back to the last segment`() {
        val titled = MemoryFolder(path = "/topics/coffee", title = "咖啡")
        val plain = MemoryFolder(path = "/topics/ice-cream")

        assertEquals("咖啡", titled.displayTitle)
        assertEquals("Ice Cream", plain.displayTitle)
    }
}
